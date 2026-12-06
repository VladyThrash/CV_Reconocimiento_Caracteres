import gc
import os
from pathlib import Path

# Evita fragmentación de memoria en glibc y CUDA antes de inicializar PyTorch
os.environ.setdefault("MALLOC_ARENA_MAX", "2")
os.environ.setdefault("PYTORCH_CUDA_ALLOC_CONF", "expandable_segments:True")

import cv2
import torch
from ultralytics import YOLO

BASE_TRAIN_DIR = Path(__file__).resolve().parent
DATASET_CLS_DIR = BASE_TRAIN_DIR.parent / "data" / "dataset_cls"        # Path al dataset de entrenamiento.
RUNS_PROJECT_DIR = BASE_TRAIN_DIR / "runs" / "classify"                 # Outputs del entrenamiento (metricas y pesos).


def limpiar_memoria_entre_fases(trainer) -> None:
    gc.collect()
    if torch.cuda.is_available():
        torch.cuda.empty_cache()


def main() -> None:
    assert torch.cuda.is_available(), "CUDA no está disponible. Verifica los drivers NVIDIA."
    if not DATASET_CLS_DIR.exists():
        raise FileNotFoundError(f"No se encontró el dataset en: {DATASET_CLS_DIR}")

    cv2.setNumThreads(0)  # Evita contención de hilos de OpenCV dentro de los 4 workers
    gc.collect()
    torch.cuda.empty_cache()

    model = YOLO("yolov8s-cls.pt")
    model.add_callback("on_train_epoch_end", limpiar_memoria_entre_fases)

    model.train(
        data=str(DATASET_CLS_DIR),
        project=str(RUNS_PROJECT_DIR),
        name="train",
        device=0,
        amp=True,
        epochs=15,
        patience=4,
        imgsz=96,
        batch=128,
        workers=4,
        cache=False,
        plots=False,
        # --- Aumentaciones seguras para caracteres chinos y alfanuméricos ---
        fliplr=0.0,
        flipud=0.0,
        erasing=0.0,
        hsv_h=0.0,
        hsv_s=0.0,
        hsv_v=0.1,
        degrees=6.0,
        translate=0.05,
        scale=0.12,
        seed=42,
    )


if __name__ == "__main__":
    main()