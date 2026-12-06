from collections import defaultdict
from pathlib import Path
import struct
import zipfile
import cv2
import numpy as np
import yaml

# Paths
BASE_DATA_DIR = Path(__file__).resolve().parents            # Path a directorio actual.
RAW_ZIPS_DIR = BASE_DATA_DIR / "raw_zips"                   # Dirección del dataset .zip
EXTRACTED_GNT_DIR = BASE_DATA_DIR / "raw_gnt"               # Dirección al dataset extraido.
YOLO_OUT_DIR = BASE_DATA_DIR / "dataset_yolo_completo"      # Dirección al dataset con descriptores YOLO txt.

CANONICAL_SIZE = 64
MARGIN_RATIO = 0.18
VAL_EVERY_N = 10  # 1 de cada 10 muestras por clase va a val (split 90/10 estratificado sin gastar RAM)


def descomprimir_zips(zips_dir: Path, dest_dir: Path) -> list[Path]:
    dest_dir.mkdir(parents=True, exist_ok=True)
    for zip_path in sorted(zips_dir.glob("*.zip")):
        marker = dest_dir / f".done_{zip_path.stem}"
        if not marker.exists():
            print(f"Descomprimiendo {zip_path.name}...")
            with zipfile.ZipFile(zip_path, "r") as zf:
                zf.extractall(dest_dir)
            marker.touch()
    return sorted(dest_dir.rglob("*.gnt"))


def decodificar_etiqueta_gnt(raw_tag: bytes) -> str | None:
    # Los caracteres ASCII en .gnt suelen venir rellenos con byte nulo (ej. b'A\x00')
    clean_bytes = raw_tag.replace(b"\x00", b"")
    if not clean_bytes:
        return None
    try:
        char = clean_bytes.decode("gb18030").strip()
    except UnicodeDecodeError:
        return None
    if not char or ord(char[0]) < 32:
        return None
    return char


def iterar_registros_gnt(gnt_path: Path):
    header_struct = struct.Struct("<I2sHH")
    with open(gnt_path, "rb") as f:
        while True:
            header = f.read(header_struct.size)
            if len(header) < header_struct.size:
                break
            sample_size, raw_tag, width, height = header_struct.unpack(header)
            bitmap_len = sample_size - header_struct.size
            bitmap_bytes = f.read(bitmap_len)
            if len(bitmap_bytes) != width * height or width == 0 or height == 0:
                break

            label = decodificar_etiqueta_gnt(raw_tag)
            if label is None:
                continue

            img = np.frombuffer(bitmap_bytes, dtype=np.uint8).reshape((height, width))
            yield label, img


def normalizar_y_obtener_descriptor(
    bitmap: np.ndarray,
    canonical_size: int = CANONICAL_SIZE,
    margin_ratio: float = MARGIN_RATIO,
) -> tuple[np.ndarray, tuple[float, float, float, float]] | None:
    # Recortar bordes blancos sobrantes del bitmap crudo
    coords = cv2.findNonZero((bitmap < 245).astype(np.uint8))
    if coords is None:
        return None

    x, y, w, h = cv2.boundingRect(coords)
    roi = bitmap[y : y + h, x : x + w]

    # Centrar en lienzo cuadrado blanco con margen proporcional
    max_dim = max(w, h)
    pad = int(round(max_dim * margin_ratio))
    canvas_size = max_dim + 2 * pad
    canvas = np.full((canvas_size, canvas_size), 255, dtype=np.uint8)

    ox = (canvas_size - w) // 2
    oy = (canvas_size - h) // 2
    canvas[oy : oy + h, ox : ox + w] = roi

    canonical = cv2.resize(canvas, (canonical_size, canonical_size), interpolation=cv2.INTER_AREA)

    # Descriptor YOLO normalizado [x_center, y_center, width, height]
    ink_coords = cv2.findNonZero((canonical < 245).astype(np.uint8))
    if ink_coords is None:
        return None
    bx, by, bw, bh = cv2.boundingRect(ink_coords)
    xc = (bx + bw / 2.0) / canonical_size
    yc = (by + bh / 2.0) / canonical_size
    wn = bw / canonical_size
    hn = bh / canonical_size
    return canonical, (xc, yc, wn, hn)


def construir_dataset_yolo() -> None:
    gnt_files = descomprimir_zips(RAW_ZIPS_DIR, EXTRACTED_GNT_DIR)
    if not gnt_files:
        raise FileNotFoundError(f"No se encontraron archivos .gnt en {RAW_ZIPS_DIR} ni en {EXTRACTED_GNT_DIR}")

    for split in ("train", "val"):
        (YOLO_OUT_DIR / "images" / split).mkdir(parents=True, exist_ok=True)
        (YOLO_OUT_DIR / "labels" / split).mkdir(parents=True, exist_ok=True)

    char_to_id: dict[str, int] = {}
    conteo_por_clase: dict[str, int] = defaultdict(int)
    totales = {"train": 0, "val": 0}

    for gnt_path in gnt_files:
        nombre_lower = gnt_path.name.lower()
        split_forzado = "val" if ("tst" in nombre_lower or "test" in nombre_lower) else (
            "train" if ("trn" in nombre_lower or "train" in nombre_lower) else None
        )

        for label, bitmap in iterar_registros_gnt(gnt_path):
            resultado = normalizar_y_obtener_descriptor(bitmap)
            if resultado is None:
                continue

            canonical_img, (xc, yc, wn, hn) = resultado

            if label not in char_to_id:
                char_to_id[label] = len(char_to_id)
            cls_id = char_to_id[label]

            idx_clase = conteo_por_clase[label]
            conteo_por_clase[label] += 1

            if split_forzado is not None:
                split = split_forzado
            else:
                split = "val" if (idx_clase % VAL_EVERY_N == 0) else "train"

            stem = f"c{cls_id:04d}_{idx_clase:06d}"
            img_out = YOLO_OUT_DIR / "images" / split / f"{stem}.png"
            lbl_out = YOLO_OUT_DIR / "labels" / split / f"{stem}.txt"

            cv2.imwrite(str(img_out), canonical_img)
            lbl_out.write_text(f"{cls_id} {xc:.6f} {yc:.6f} {wn:.6f} {hn:.6f}\n", encoding="utf-8")
            totales[split] += 1

        print(f"Procesado {gnt_path.name} | Clases acumuladas: {len(char_to_id)} | Train: {totales['train']} | Val: {totales['val']}")

    id_to_char = {idx: ch for ch, idx in sorted(char_to_id.items(), key=lambda item: item[1])}
    data_yaml = {
        "path": str(YOLO_OUT_DIR.resolve()),
        "train": "images/train",
        "val": "images/val",
        "nc": len(id_to_char),
        "names": id_to_char,
    }
    with open(YOLO_OUT_DIR / "data.yaml", "w", encoding="utf-8") as f:
        yaml.safe_dump(data_yaml, f, allow_unicode=True, sort_keys=False)

    print(f"\nDataset YOLO listo en {YOLO_OUT_DIR} ({len(id_to_char)} clases).")


if __name__ == "__main__":
    construir_dataset_yolo()