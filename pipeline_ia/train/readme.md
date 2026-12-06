# Módulo de Entrenamiento (`train/`)

Pipeline encargado de entrenar el clasificador **`YOLOv8s-cls`** sobre el dataset generado en `data/dataset_cls/`, calibrado específicamente para aprovechar una GPU con **6 GB de VRAM (RTX 4050)** y **16 GB de RAM** bajo **Python 3.14** en Ubuntu sin saturar la memoria ni fragmentar la VRAM.

## Estructura de Directorios

```text
train/
├── runs/classify/              # (Generado) Carpetas train*/ con weights/best.pt y results.csv
├── train_cls.py                # Script principal de entrenamiento YOLOv8s-cls
├── metricas.py                 # Lector de métricas por época desde results.csv
└── readme.md
```

## Optimizaciones Implementadas

* **Capacidad vs. VRAM (`yolov8s-cls`, `imgsz=96`, `batch=128`, `amp=True`):** Al prescindir de los anclajes espaciales de detección, el modelo *Small* (512 canales en la capa final) entrena con precisión mixta FP16 en ~6 minutos por época sobre ~880,000 imágenes, superando el **91.7% de precisión Top-1** y **98.6% en Top-5**.
* **Control de RAM y Concurrencia (`workers=4`, `cv2.setNumThreads(0)`):** A diferencia del índice de detección (~1.5 GB), el índice de carpetas de clasificación ocupa ~220 MB, permitiendo usar 4 procesos trabajadores en paralelo sin disparar el consumo de RAM al clonar procesos en `forkserver` ni generar contención de hilos en OpenCV.
* **Prevención de Fragmentación de Memoria:** Exporta `MALLOC_ARENA_MAX=2` y `PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True`, desactiva `cache` y `plots`, y ejecuta un *callback* (`gc.collect()` + `torch.cuda.empty_cache()`) al cierre de cada época antes de validar.
* **Higiene Topológica en Aumentaciones:** Desactiva por completo el volteo horizontal (`fliplr`), vertical (`flipud`), borrado aleatorio (`erasing`) y alteraciones de tono/saturación para no invertir ni amputar radicales chinos, conservando únicamente rotaciones suaves ($\pm 6^\circ$), traslación (`0.05`), escala (`0.12`) y brillo (`0.1`).

## Descripción de los Scripts

1. **`train_cls.py`**
   - Verifica la disponibilidad de CUDA y la existencia de `../data/dataset_cls/`.
   - Ejecuta 15 épocas con parada temprana (`patience=4`) y semilla fija (`seed=42`), guardando automáticamente el punto óptimo de validación en `runs/classify/train*/weights/best.pt`.

2. **`metricas.py`**
   - Localiza la carpeta de entrenamiento más reciente dentro de `runs/classify/`.
   - Lee `results.csv` e imprime en consola la tabla limpia de `train/loss`, `val/loss`, `metrics/accuracy_top1` y `metrics/accuracy_top5`.

## Orden de Ejecución

1. Haber completado previamente el módulo `data/` (`data/dataset_cls/`).
2. Lanzar el entrenamiento y consulta la tabla de métricas desde el directorio `train/`:

```bash
cd train
MALLOC_ARENA_MAX=2 PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True python train_cls.py
python ver_metricas.py
```

Al finalizar, el archivo `train/runs/classify/train*/weights/best.pt` quedará listo para ser consumido por el módulo `test/`.