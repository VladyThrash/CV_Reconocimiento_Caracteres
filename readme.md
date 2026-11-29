# Reconocimiento de Caracteres Manuscritos (CASIA-HWDB + YOLOv8s-cls)

Pipeline integral de extracción de datos, entrenamiento y despliegue en producción para el reconocimiento de caracteres manuscritos chinos (**Hanzi**) y alfanuméricos (**~7,356 clases**), diseñado para ejecutarse en hardware de consumo (**6 GB VRAM / 16 GB RAM**) y procesar fotografías reales capturadas desde dispositivos móviles.

## Arquitectura del Proyecto

```text
Proyecto/
├── data/                       # Extracción de CASIA-HWDB y estructuración sin duplicar disco
│   ├── extraer_generar_dataset.py
│   ├── crear_dataset_cls.py
│   └── readme.md
├── train/                      # Entrenamiento YOLOv8s-cls y reporte de métricas
│   ├── train_cls.py
│   ├── metricas.py
│   └── readme.md
├── test/                       # Preprocesamiento de cámara, blind tests e inferencia unitaria
│   ├── pipeline_produccion.py
│   ├── ejecutar_blind_test.py
│   ├── inferencia_produccion.py
│   └── readme.md
└── readme.md
```

## Características Técnicas

* **Almacenamiento Eficiente (`data/`):** Lectura en *streaming* de archivos `.gnt` con decodificación directa en `gb18030`, normalización geométrica a `64×64` px y conversión al formato de clasificación mediante enlaces duros (`os.link`, **0 bytes adicionales** en SSD).
* **Optimización de Memoria y GPU (`train/`):** Migración de detección a clasificación pura (`YOLOv8s-cls` a `96×96` px, `batch=128`, `amp=True`), control de arenas de memoria (`MALLOC_ARENA_MAX=2`), segmentos expandibles en CUDA y `workers=4` sin contención de hilos en OpenCV. Alcanza **91.75% de precisión Top-1** y **98.67% en Top-5** en ~6 minutos por época (RTX 4050).
* **Preprocesamiento Robusto para Cámara Móvil (`test/`):**
  * Eliminación de sombras e iluminación irregular mediante canal mínimo RGB, estimación de fondo de baja frecuencia y umbralización adaptativa por desviación absoluta mediana ($\text{MAD}$).
  * Recorte con crecimiento iterativo de caja envolvente para conservar radicales laterales separados en caracteres compuestos.
  * Perfiles morfológicos calibrados según instrumento de escritura (`pen` para pluma/lápiz y `marker` para plumón grueso).
  * Reparación automática de etiquetas UTF-8 y filtrado opcional por dominio (`mixed`, `hanzi`, `alnum`) para eliminar colisiones entre homógrafos aislados.
* **Inferencia Limpia en Producción:** La clase `MotorInferenciaHanzi` mantiene el modelo cargado en VRAM, acepta rutas de archivo o flujos de bytes en memoria y elimina automáticamente las imágenes temporales procesadas tras cada predicción.

## Requisitos e Instalación

* **Sistema Operativo:** Linux (Ubuntu recomendado)
* **Hardware de Referencia:** GPU NVIDIA con $\ge 6\text{ GB}$ VRAM (CUDA) y $\ge 16\text{ GB}$ RAM
* **Python:** 3.10 – 3.14

```bash
python3 -m venv .venv
source .venv/bin/activate
pip install --upgrade pip
pip install torch torchvision --index-url https://download.pytorch.org/whl/cu124
pip install ultralytics opencv-python pyyaml pandas
```

## Flujo de Ejecución

### 1. Preparación del Dataset
Coloca los archivos `.zip` originales de CASIA-HWDB dentro de `data/raw_zips/` y ejecuta:

```bash
cd data
python extraer_generar_dataset.py
python crear_dataset_cls.py
```

### 2. Entrenamiento del Modelo
Lanza el entrenamiento optimizado y revisa la tabla de pérdida y precisión por época:

```bash
cd ../train
MALLOC_ARENA_MAX=2 PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True python train_cls.py
python ver_metricas.py
```

### 3. Evaluación y Producción
* **Auditoría visual por lotes (Blind Test):** Coloca fotografías en `test/blind_tests/entrada/` y ejecuta:
  ```bash
  cd ../test
  python ejecutar_blind_test.py
  ```
* **Inferencia unitaria (CLI / Backend):**
  ```bash
  python inferencia_produccion.py blind_tests/entrada/ejemplo.jpg --mode pen --charset hanzi --top-k 5
  ```

Consulta el `README.md` interno dentro de `data/`, `train/` y `test/` para ver el detalle de parámetros y ejemplos de integración.