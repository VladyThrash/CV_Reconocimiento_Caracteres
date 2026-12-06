import os
from pathlib import Path
import yaml

BASE_DATA_DIR = Path(__file__).resolve().parent
BASE_DET = BASE_DATA_DIR / "dataset_yolo_completo"      # Dirección al dataset con descriptores YOLO txt.
BASE_CLS = BASE_DATA_DIR / "dataset_cls"                # Dirección del dataset procesado para modelo de clasificación.

NOMBRES_SEGUROS: dict[str, str] = {
    "/": "SLASH",
    "\\": "BACKSLASH",
    ".": "DOT",
    "..": "DOUBLE_DOT",
}

# Define un set de caracteres si se desea filtrar un subconjunto de clases
CLASES_PERMITIDAS: set[str] | None = None


def generar_dataset_clasificacion() -> None:
    with open(BASE_DET / "data.yaml", "r", encoding="utf-8") as f:
        names = yaml.safe_load(f)["names"]
        if isinstance(names, list):
            names = dict(enumerate(names))

    for split in ("train", "val"):
        img_dir = BASE_DET / "images" / split
        lbl_dir = BASE_DET / "labels" / split
        enlazadas = 0

        for lbl_path in lbl_dir.glob("*.txt"):
            linea = lbl_path.read_text(encoding="utf-8").strip().splitlines()
            if not linea:
                continue

            cls_id = int(linea[0].split()[0])
            raw_name = str(names[cls_id])

            if CLASES_PERMITIDAS is not None and raw_name not in CLASES_PERMITIDAS:
                continue

            dir_name = NOMBRES_SEGUROS.get(raw_name, raw_name)
            img_src = img_dir / f"{lbl_path.stem}.png"
            if not img_src.exists():
                continue

            dst_dir = BASE_CLS / split / dir_name
            dst_dir.mkdir(parents=True, exist_ok=True)
            dst_file = dst_dir / img_src.name
            if not dst_file.exists():
                os.link(img_src, dst_file)
                enlazadas += 1

        print(f"[{split.upper()}] Enlaces creados en {BASE_CLS / split}: {enlazadas}")


if __name__ == "__main__":
    generar_dataset_clasificacion()