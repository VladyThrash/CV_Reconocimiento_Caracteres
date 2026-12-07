"""Compara las predicciones del modelo contra blind_tests/esperado.csv."""
from collections import defaultdict
import csv
import sys

import cv2
import numpy as np
from ultralytics import YOLO

from ejecutar_blind_test import BASE_TEST_DIR, INPUT_DIR, obtener_mejores_pesos
from pipeline_produccion import _extraer_topk_de_probs, construir_tabla_clases, preprocess_for_yolo

ESPERADO_CSV = BASE_TEST_DIR / "blind_tests" / "esperado.csv"       # Columnas: archivo, esperado
RESULTADOS_CSV = BASE_TEST_DIR / "blind_tests" / "resultados.csv"   # Detalle por imagen

# Mismos parámetros que en ejecutar_blind_test.py
MODE = "pen"        # "pen" o "marker"
CHARSET = "hanzi"   # "mixed", "hanzi" o "alnum"
IMGSZ = 96
BATCH_SIZE = 32


def cargar_esperados() -> list[tuple[str, str]]:
    if not ESPERADO_CSV.exists():
        raise FileNotFoundError(f"No se encontró: {ESPERADO_CSV}")
    with open(ESPERADO_CSV, encoding="utf-8-sig", newline="") as f:
        return [(fila["archivo"], fila["esperado"]) for fila in csv.DictReader(f)]


def main() -> None:
    sys.stdout.reconfigure(encoding="utf-8")
    esperados = cargar_esperados()
    model_path = obtener_mejores_pesos()
    print(f"Cargando modelo: {model_path}\n")
    model = YOLO(str(model_path))

    casos: list[tuple[str, str]] = []
    imagenes: list[np.ndarray] = []
    no_leidas: list[str] = []
    for archivo, esperado in esperados:
        ruta = INPUT_DIR / archivo
        img = cv2.imdecode(np.fromfile(ruta, np.uint8), cv2.IMREAD_COLOR) if ruta.is_file() else None
        if img is None:
            no_leidas.append(archivo)
            continue
        casos.append((archivo, esperado))
        imagenes.append(preprocess_for_yolo(img, mode=MODE, yolo_imgsz=IMGSZ))

    if not casos:
        print(f"No hay imágenes de esperado.csv en: {INPUT_DIR}")
        return

    # [evaluadas, aciertos top-1, aciertos top-5] por grupo (prefijo antes del primer "_")
    conteo: dict[str, list[int]] = defaultdict(lambda: [0, 0, 0])
    filas: list[list[str]] = []
    errores: list[str] = []
    fuera: list[str] = []
    nombres = mascara = None

    for inicio in range(0, len(casos), BATCH_SIZE):
        resultados = model.predict(source=imagenes[inicio : inicio + BATCH_SIZE], imgsz=IMGSZ, verbose=False)
        for (archivo, esperado), res in zip(casos[inicio : inicio + BATCH_SIZE], resultados):
            if nombres is None:
                nombres, mascara = construir_tabla_clases(res.names, CHARSET)
                # Caracteres que el modelo puede responder con este charset
                vocabulario = {c for i, c in nombres.items() if mascara is None or mascara[i]}

            candidatos = _extraer_topk_de_probs(res.probs.data, nombres, mascara, 5)
            top = [c for c, _ in candidatos]
            prediccion, confianza = candidatos[0] if candidatos else ("", 0.0)
            texto_top5 = " ".join(top)

            if esperado not in vocabulario:
                fuera.append(esperado)
                filas.append([archivo, esperado, prediccion, f"{confianza:.4f}", texto_top5, "fuera del vocabulario"])
                continue

            acierto1 = top[:1] == [esperado]
            acierto5 = esperado in top
            for grupo in (archivo.split("_")[0], "TOTAL"):
                conteo[grupo][0] += 1
                conteo[grupo][1] += acierto1
                conteo[grupo][2] += acierto5

            estado = "acierto" if acierto1 else ("en top-5" if acierto5 else "fallo")
            filas.append([archivo, esperado, prediccion, f"{confianza:.4f}", texto_top5, estado])
            if not acierto1:
                errores.append(f"{archivo}: esperado {esperado} | predijo {prediccion} ({confianza:.3f}) | {estado}")

    with open(RESULTADOS_CSV, "w", encoding="utf-8-sig", newline="") as f:
        escritor = csv.writer(f)
        escritor.writerow(["archivo", "esperado", "prediccion", "confianza", "top5", "estado"])
        escritor.writerows(filas)

    if errores:
        print(f"Errores de top-1 ({len(errores)}):")
        print("\n".join(errores))

    print(f"\nResumen (mode={MODE}, charset={CHARSET})")
    print(f"{'grupo':<10}{'evaluadas':>10}{'top-1':>9}{'top-5':>9}")
    for grupo in sorted(conteo, key=lambda g: (g == "TOTAL", g)):
        n, top1, top5 = conteo[grupo]
        print(f"{grupo:<10}{n:>10}{top1 / n:>9.1%}{top5 / n:>9.1%}")

    if fuera:
        print(f"\nFuera del vocabulario (no cuentan): {len(fuera)} imágenes: {''.join(sorted(set(fuera)))}")
    if no_leidas:
        print(f"\nNo se pudieron leer {len(no_leidas)} archivos, por ejemplo: {', '.join(no_leidas[:5])}")
    print(f"\nDetalle guardado en: {RESULTADOS_CSV}")


if __name__ == "__main__":
    main()
