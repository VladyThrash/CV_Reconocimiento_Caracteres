# Módulo de Inferencia y Pruebas (`test/`)

Pipeline encargado de transformar fotografías reales tomadas con cámara móvil al estándar canónico (`96×96`) y ejecutar la inferencia sobre el modelo **`YOLOv8s-cls`** entrenado en `train/`, cubriendo tanto la auditoría visual por lotes (**Blind Test**) como el despliegue unitario en producción con limpieza automática de archivos temporales.

## Estructura de Directorios

```text
test/
├── blind_tests/
│   ├── entrada/                # (Entrada) Fotografías crudas para evaluación por lotes
│   └── salida_procesada/       # (Generado) Recortes normalizados proc_*.jpg
├── pipeline_produccion.py      # Motor compartido de limpieza, recorte, morfología y filtrado
├── ejecutar_blind_test.py      # Evaluador por micro-lotes sobre carpetas completas
├── inferencia_produccion.py    # Inferencia unitaria para servidor/CLI con borrado temporal
└── readme.md
```

## Descripción de los Scripts

1. **`pipeline_produccion.py`**
   - **Normalización geométrica y de tinta:** Reduce el lado mayor a `1200 px`, extrae la tinta mediante canal mínimo RGB y estimación de fondo ($\sigma = 58.0$, umbral $\text{MAD} \times 1.4826 \times 5.3$), recorta el glifo mediante expansión iterativa de caja envolvente (sin amputar radicales laterales) y lo centra en un lienzo cuadrado con `18%` de margen.
   - **Perfiles morfológicos (`PROFILES`):** Ajusta el grosor del trazo a resolución intermedia `256×256` antes de escalar a `64×64` / `96×96`:
     - `pen`: engrosa trazos extremadamente finos (`ink_ratio < 0.022`).
     - `marker`: adelgaza trazos gruesos de plumón (`ink_ratio > 0.16`).
   - **Post-procesamiento de etiquetas:** Revierte identificadores seguros (`SLASH`, `BACKSLASH`, `DOT`, `DOUBLE_DOT`), repara codificación `cp437 -> utf-8` y aplica filtrado opcional por dominio (`mixed`, `hanzi`, `alnum`).

2. **`ejecutar_blind_test.py`**
   - Localiza automáticamente el archivo `best.pt` más reciente dentro de `../train/runs/classify/train*/weights/best.pt`.
   - Procesa las imágenes de `blind_tests/entrada/` en micro-lotes (`batch_size=32`), guarda los recortes transformados (`proc_*`) en `blind_tests/salida_procesada/` para auditoría visual e imprime el Top-5 de predicciones en consola.

3. **`inferencia_produccion.py`**
   - Define la clase **`MotorInferenciaHanzi`**, que mantiene el modelo cargado en VRAM y almacena en caché las tablas de clases y máscaras de alfabeto para minimizar la latencia por petición.
   - Expone los métodos `predecir_archivo()` y `predecir_bytes()`, ejecutando la inferencia sobre un archivo temporal que se elimina automáticamente al finalizar mediante un bloque `finally`.

## Parámetros Principales

| Parámetro | Valores | Descripción |
| :--- | :--- | :--- |
| `mode` | `"pen"`, `"marker"` | Selecciona el perfil morfológico según el instrumento de escritura. |
| `charset` | `"mixed"`, `"hanzi"`, `"alnum"` | Enmascara y renormaliza probabilidades para evitar colisiones entre alfabetos. |
| `top_k` | `int` (por defecto `5`) | Número de candidatos principales ordenados por confianza descendente. |

## Orden de Ejecución

### 1. Prueba ciega por lotes (Auditoría visual)
Coloca las fotografías de prueba en `test/blind_tests/entrada/` y ejecuta:

```bash
cd test
python ejecutar_blind_test.py
```

### 2. Inferencia unitaria en producción
* **Desde línea de comandos:**
  ```bash
  cd test
  python inferencia_produccion.py blind_tests/entrada/ejemplo.jpg --mode pen --charset hanzi --top-k 5
  ```
  *(Incluye `--eliminar-entrada` para borrar también la imagen original tras obtener el resultado en JSON).*

* **Integración en backend (Python):**
  ```python
  from inferencia_produccion import MotorInferenciaHanzi

  # Instanciar una sola vez al arrancar el servidor
  motor = MotorInferenciaHanzi()

  # En cada petición entrante
  top_candidatos = motor.predecir_bytes(
      imagen_bytes=payload_recibido,
      mode="pen",
      top_k=5,
      charset="hanzi",
  )
  ```