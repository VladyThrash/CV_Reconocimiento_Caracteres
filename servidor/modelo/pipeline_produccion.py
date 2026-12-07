from dataclasses import dataclass
from pathlib import Path
import re
from typing import Literal
import cv2
import numpy as np
import torch
from ultralytics import YOLO


@dataclass(frozen=True)
class StrokeProfile:
    bg_sigma: float
    mad_multiplier: float
    min_component_area: int
    morph_op: Literal["erode", "dilate"]
    morph_kernel_size: int
    ink_ratio_threshold: float


PROFILES: dict[str, StrokeProfile] = {
    "pen": StrokeProfile(
        bg_sigma=58.0,
        mad_multiplier=5.3,
        min_component_area=15,
        morph_op="erode",
        morph_kernel_size=3,
        ink_ratio_threshold=0.022,  # Solo engrosa trazos extremadamente finos (< 2.2% de tinta)
    ),
    "marker": StrokeProfile(
        bg_sigma=58.0,
        mad_multiplier=5.3,
        min_component_area=25,
        morph_op="dilate",
        morph_kernel_size=3,
        ink_ratio_threshold=0.16,   # Adelgaza trazos de plumón grueso (> 16% de tinta)
    ),
}

NOMBRES_A_CARACTER: dict[str, str] = {
    "SLASH": "/",
    "BACKSLASH": "\\",
    "DOT": ".",
    "DOUBLE_DOT": "..",
    # Carpetas de CASIA-HWDB (Kaggle) que escriben el símbolo con palabras
    "asterisk": "*",
    "backslash": "\\",
    "colon": ":",
    "double_quote": '"',
    "forward_slash": "/",
    "full_stop": ".",
    "greater_than": ">",
    "less_than": "<",
    "question_mark": "?",
    "vertical_bar": "|",
}

VALID_EXTS = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}
_RE_HANZI = re.compile(r"[\u4e00-\u9fff\u3400-\u4dbf\uf900-\ufaff]")


def reparar_etiqueta(raw_label: str) -> str:
    label = NOMBRES_A_CARACTER.get(raw_label, raw_label)
    try:
        return label.encode("cp437").decode("utf-8")
    except (UnicodeEncodeError, UnicodeDecodeError):
        return label


def construir_tabla_clases(
    names: dict[int, str],
    charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
) -> tuple[dict[int, str], torch.Tensor | None]:
    decoded_names = {int(idx): reparar_etiqueta(str(raw)) for idx, raw in names.items()}
    if charset == "mixed":
        return decoded_names, None

    num_classes = max(decoded_names.keys()) + 1
    mask = torch.zeros(num_classes, dtype=torch.bool)
    for idx, ch in decoded_names.items():
        if charset == "hanzi" and _RE_HANZI.search(ch):
            mask[idx] = True
        elif charset == "alnum" and ch.isascii() and ch.isalnum():
            mask[idx] = True

    return decoded_names, (mask if torch.any(mask) else None)


def downscale_max_side(img_bgr: np.ndarray, max_side: int = 1200) -> np.ndarray:
    h, w = img_bgr.shape[:2]
    scale = max_side / max(h, w)
    if scale >= 1.0:
        return img_bgr
    new_w, new_h = int(round(w * scale)), int(round(h * scale))
    return cv2.resize(img_bgr, (new_w, new_h), interpolation=cv2.INTER_AREA)


def extract_clean_ink(img_bgr: np.ndarray, profile: StrokeProfile) -> np.ndarray:
    min_channel = np.min(img_bgr, axis=2)
    smooth = cv2.GaussianBlur(min_channel, (3, 3), 0)

    # Estimación rápida de fondo de baja frecuencia (equivalente a sigmaX=58 a 1/4 de escala)
    h, w = smooth.shape
    small_w, small_h = max(1, w // 4), max(1, h // 4)
    small = cv2.resize(smooth, (small_w, small_h), interpolation=cv2.INTER_AREA)
    bg_small = cv2.GaussianBlur(small, (0, 0), sigmaX=profile.bg_sigma / 4.0)
    background = cv2.resize(bg_small, (w, h), interpolation=cv2.INTER_LINEAR)

    diff = np.maximum(background.astype(np.float32) - smooth.astype(np.float32), 0.0)

    med = float(np.median(diff))
    mad = float(np.median(np.abs(diff - med)))
    noise_sigma = 1.4826 * mad

    low_thresh = max(profile.mad_multiplier * noise_sigma, 8.5)
    ink_mask = diff > low_thresh

    if not np.any(ink_mask):
        return np.full_like(min_channel, 255, dtype=np.uint8)

    high_thresh = max(float(np.percentile(diff[ink_mask], 75)), low_thresh + 8.0)
    alpha = np.clip((diff - low_thresh) / (high_thresh - low_thresh), 0.0, 1.0)
    return (255.0 * (1.0 - alpha)).astype(np.uint8)


def crop_and_center_character(
    clean_gray: np.ndarray,
    profile: StrokeProfile,
    margin_ratio: float = 0.18,
) -> np.ndarray:
    h_img, w_img = clean_gray.shape[:2]
    border_x = int(w_img * 0.015)
    border_y = int(h_img * 0.015)

    ink_mask = (clean_gray < 235).astype(np.uint8) * 255
    num_labels, labels, stats, _ = cv2.connectedComponentsWithStats(ink_mask, connectivity=8)

    valid_components = []
    for label_id in range(1, num_labels):
        x, y, w, h, area = stats[label_id]
        if area < profile.min_component_area:
            continue
        touches_border = (
            x <= border_x or y <= border_y or
            (x + w) >= (w_img - border_x) or (y + h) >= (h_img - border_y)
        )
        if not touches_border:
            valid_components.append((label_id, x, y, w, h, area))

    if not valid_components:
        side = max(h_img, w_img)
        return np.full((side, side), 255, dtype=np.uint8)

    # Expansión iterativa desde el trazo principal para no amputar radicales laterales
    main_comp = max(valid_components, key=lambda c: c[5])
    _, mx, my, mw, mh, _ = main_comp
    bx1, by1, bx2, by2 = mx, my, mx + mw, my + mh
    max_span = max(h_img, w_img) * 0.85

    selected_ids = {main_comp[0]}
    changed = True
    while changed:
        changed = False
        cur_w, cur_h = bx2 - bx1, by2 - by1
        gap_tol = max(cur_w, cur_h) * 0.42

        for label_id, x, y, w, h, _ in valid_components:
            if label_id in selected_ids:
                continue
            cx1, cy1, cx2, cy2 = x, y, x + w, y + h

            dx = max(0, bx1 - cx2, cx1 - bx2)
            dy = max(0, by1 - cy2, cy1 - by2)

            if dx <= gap_tol and dy <= gap_tol:
                nbx1, nby1 = min(bx1, cx1), min(by1, cy1)
                nbx2, nby2 = max(bx2, cx2), max(by2, cy2)
                if (nbx2 - nbx1) <= max_span and (nby2 - nby1) <= max_span:
                    bx1, by1, bx2, by2 = nbx1, nby1, nbx2, nby2
                    selected_ids.add(label_id)
                    changed = True

    filtered_mask = np.isin(labels, list(selected_ids)).astype(np.uint8) * 255
    coords = cv2.findNonZero(filtered_mask)
    if coords is None:
        side = max(h_img, w_img)
        return np.full((side, side), 255, dtype=np.uint8)

    x, y, w, h = cv2.boundingRect(coords)
    roi = np.where(filtered_mask[y : y + h, x : x + w] > 0, clean_gray[y : y + h, x : x + w], 255)

    max_dim = max(w, h)
    pad = int(round(max_dim * margin_ratio))
    canvas_size = max_dim + 2 * pad
    canvas = np.full((canvas_size, canvas_size), 255, dtype=np.uint8)

    offset_x = (canvas_size - w) // 2
    offset_y = (canvas_size - h) // 2
    canvas[offset_y : offset_y + h, offset_x : offset_x + w] = roi
    return canvas


def normalize_stroke_by_profile(
    square_gray: np.ndarray,
    profile: StrokeProfile,
    work_size: int = 256,
    canonical_size: int = 64,
) -> np.ndarray:
    interp_up = cv2.INTER_AREA if square_gray.shape[0] > work_size else cv2.INTER_LINEAR
    work = cv2.resize(square_gray, (work_size, work_size), interpolation=interp_up)

    ink_ratio = float(np.mean(work < 200))
    kernel = cv2.getStructuringElement(
        cv2.MORPH_ELLIPSE, (profile.morph_kernel_size, profile.morph_kernel_size)
    )

    if profile.morph_op == "erode" and ink_ratio < profile.ink_ratio_threshold:
        work = cv2.erode(work, kernel, iterations=1)
    elif profile.morph_op == "dilate" and ink_ratio > profile.ink_ratio_threshold:
        work = cv2.dilate(work, kernel, iterations=1)

    return cv2.resize(work, (canonical_size, canonical_size), interpolation=cv2.INTER_AREA)


def preprocess_for_yolo(
    img_bgr: np.ndarray,
    mode: Literal["pen", "marker"] = "pen",
    yolo_imgsz: int = 96,
    canonical_size: int = 64,
) -> np.ndarray:
    if mode not in PROFILES:
        raise ValueError(f"Modo inválido '{mode}'. Usa 'pen' o 'marker'.")

    profile = PROFILES[mode]
    resized = downscale_max_side(img_bgr, max_side=1200)
    clean_gray = extract_clean_ink(resized, profile)
    centered_square = crop_and_center_character(clean_gray, profile, margin_ratio=0.18)
    canonical_64 = normalize_stroke_by_profile(
        centered_square, profile, work_size=256, canonical_size=canonical_size
    )

    yolo_ready = cv2.resize(
        canonical_64, (yolo_imgsz, yolo_imgsz), interpolation=cv2.INTER_LINEAR
    )
    return cv2.cvtColor(yolo_ready, cv2.COLOR_GRAY2BGR)


def _extraer_topk_de_probs(
    probs: torch.Tensor,
    decoded_names: dict[int, str],
    charset_mask: torch.Tensor | None,
    top_k: int,
) -> list[tuple[str, float]]:
    scores = probs.detach().cpu()
    if charset_mask is not None:
        filtered = torch.where(charset_mask, scores, torch.tensor(-1.0))
        valid_sum = torch.clamp(filtered, min=0.0).sum()
        scores = (torch.clamp(filtered, min=0.0) / valid_sum) if valid_sum > 0 else scores

    k = min(top_k, len(decoded_names))
    top_scores, top_ids = torch.topk(scores, k=k)
    return [
        (decoded_names[int(cid)], round(float(sc), 4))
        for cid, sc in zip(top_ids.tolist(), top_scores.tolist())
        if sc > 0.0
    ]


def predecir_imagen(
    img_bgr: np.ndarray,
    model: YOLO,
    mode: Literal["pen", "marker"] = "pen",
    imgsz: int = 96,
    top_k: int = 5,
    charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
) -> tuple[list[tuple[str, float]], np.ndarray]:
    clean_bgr = preprocess_for_yolo(img_bgr, mode=mode, yolo_imgsz=imgsz)
    results = model.predict(source=clean_bgr, imgsz=imgsz, verbose=False)
    res = results[0]
    if res.probs is None:
        return [], clean_bgr

    decoded_names, charset_mask = construir_tabla_clases(res.names, charset)
    candidatos = _extraer_topk_de_probs(res.probs.data, decoded_names, charset_mask, top_k)
    return candidatos, clean_bgr


def run_blind_test_directory(
    input_dir: str | Path,
    output_dir: str | Path,
    model_path: str | Path,
    mode: Literal["pen", "marker"] = "pen",
    imgsz: int = 96,
    top_k: int = 5,
    batch_size: int = 32,
    charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
) -> dict[str, list[tuple[str, float]]]:
    in_path = Path(input_dir)
    out_path = Path(output_dir)
    out_path.mkdir(parents=True, exist_ok=True)

    model = YOLO(str(model_path))

    image_paths = sorted(
        p for p in in_path.iterdir() if p.is_file() and p.suffix.lower() in VALID_EXTS
    )

    if not image_paths:
        print(f"No se encontraron imágenes válidas en: {in_path}")
        return {}

    predictions_by_file: dict[str, list[tuple[str, float]]] = {}
    decoded_names: dict[int, str] | None = None
    charset_mask: torch.Tensor | None = None

    for start in range(0, len(image_paths), batch_size):
        chunk_paths = image_paths[start : start + batch_size]
        batch_imgs = []
        batch_names = []

        for img_file in chunk_paths:
            raw_bgr = cv2.imread(str(img_file))
            if raw_bgr is None:
                continue
            clean_bgr = preprocess_for_yolo(raw_bgr, mode=mode, yolo_imgsz=imgsz)
            cv2.imwrite(str(out_path / f"proc_{img_file.name}"), clean_bgr)
            batch_imgs.append(clean_bgr)
            batch_names.append(img_file.name)

        if not batch_imgs:
            continue

        results = model.predict(
            source=batch_imgs,
            imgsz=imgsz,
            verbose=False,
        )

        for name, res in zip(batch_names, results):
            if res.probs is None:
                predictions_by_file[name] = []
                print(f"[{name}] -> Sin probabilidades")
                continue

            if decoded_names is None:
                decoded_names, charset_mask = construir_tabla_clases(res.names, charset)

            candidatos = _extraer_topk_de_probs(
                res.probs.data, decoded_names, charset_mask, top_k
            )
            predictions_by_file[name] = candidatos
            top_str = " | ".join(f"{cls} ({sc:.3f})" for cls, sc in candidatos)
            print(f"[{name}] -> {top_str}")

    return predictions_by_file