"""Caja delimitadora del carácter dentro de la imagen recibida.

El modelo de `modelo/` es un clasificador: no devuelve cajas. Su preprocesamiento sí localiza el trazo para
recortarlo, pero solo entrega el recorte. Esta función repite la misma selección de componentes que
`crop_and_center_character` para obtener las coordenadas y poder dibujarlas en la app.
"""

import cv2
import numpy as np

from pipeline_produccion import PROFILES, downscale_max_side, extract_clean_ink

# Un trazo cuyo lado mayor mida menos que esta fracción de la imagen se considera ruido.
LADO_MINIMO = 0.08


def caja_de_componentes(clean_gray: np.ndarray, min_area: int) -> tuple[int, int, int, int] | None:
    """Devuelve (x, y, ancho, alto) en pixeles del carácter, o None si no hay trazo utilizable."""
    h_img, w_img = clean_gray.shape[:2]
    border_x = int(w_img * 0.015)
    border_y = int(h_img * 0.015)

    ink_mask = (clean_gray < 235).astype(np.uint8) * 255
    num_labels, labels, stats, _ = cv2.connectedComponentsWithStats(ink_mask, connectivity=8)

    validos = []
    for label_id in range(1, num_labels):
        x, y, w, h, area = (int(v) for v in stats[label_id])
        if area < min_area:
            continue
        if x <= border_x or y <= border_y or (x + w) >= (w_img - border_x) or (y + h) >= (h_img - border_y):
            continue
        validos.append((label_id, x, y, w, h, area))

    if not validos:
        return None

    principal = max(validos, key=lambda c: c[5])
    _, mx, my, mw, mh, _ = principal
    bx1, by1, bx2, by2 = mx, my, mx + mw, my + mh
    max_span = max(h_img, w_img) * 0.85

    elegidos = {principal[0]}
    cambio = True
    while cambio:
        cambio = False
        gap_tol = max(bx2 - bx1, by2 - by1) * 0.42
        for label_id, x, y, w, h, _ in validos:
            if label_id in elegidos:
                continue
            cx2, cy2 = x + w, y + h
            dx = max(0, bx1 - cx2, x - bx2)
            dy = max(0, by1 - cy2, y - by2)
            if dx <= gap_tol and dy <= gap_tol:
                nx1, ny1 = min(bx1, x), min(by1, y)
                nx2, ny2 = max(bx2, cx2), max(by2, cy2)
                if (nx2 - nx1) <= max_span and (ny2 - ny1) <= max_span:
                    bx1, by1, bx2, by2 = nx1, ny1, nx2, ny2
                    elegidos.add(label_id)
                    cambio = True

    coords = cv2.findNonZero(np.isin(labels, list(elegidos)).astype(np.uint8))
    if coords is None:
        return None
    return tuple(int(v) for v in cv2.boundingRect(coords))


def localizar_trazo(img_bgr: np.ndarray, modo: str) -> dict[str, float] | None:
    """Caja normalizada (0 a 1) respecto a la imagen recibida."""
    perfil = PROFILES[modo]
    reducida = downscale_max_side(img_bgr, max_side=1200)
    limpia = extract_clean_ink(reducida, perfil)
    caja = caja_de_componentes(limpia, perfil.min_component_area)
    if caja is None:
        return None

    x, y, w, h = caja
    alto, ancho = limpia.shape[:2]
    if max(w, h) < LADO_MINIMO * max(alto, ancho):
        return None
    return {"x": x / ancho, "y": y / alto, "w": w / ancho, "h": h / alto}
