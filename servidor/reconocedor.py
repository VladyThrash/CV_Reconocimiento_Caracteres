"""Envoltura del motor de inferencia de `modelo/` para atender peticiones del cliente móvil."""

import base64
import sys
import threading
import time
from pathlib import Path

import cv2
import numpy as np

BASE_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(BASE_DIR / "modelo"))

from pipeline_produccion import preprocess_for_yolo  # noqa: E402
from trazo import localizar_trazo  # noqa: E402


class ImagenInvalida(ValueError):
    """Los bytes recibidos no son una imagen decodificable."""


class Reconocedor:
    def __init__(self, ruta_pesos: Path) -> None:
        self.ruta_pesos = Path(ruta_pesos)
        self.error: str | None = None
        self._motor = None
        self._fecha_fallida: float | None = None
        self._candado = threading.Lock()  # YOLO no es seguro entre hilos
        self.cargar_si_hace_falta()

    @property
    def listo(self) -> bool:
        return self._motor is not None

    @property
    def total_clases(self) -> int:
        return len(self._motor.model.names) if self._motor else 0

    def cargar_si_hace_falta(self) -> bool:
        """Carga los pesos si ya existen. Permite copiar best.pt sin reiniciar el servidor."""
        with self._candado:
            if self._motor is not None:
                return True
            if not self.ruta_pesos.is_file():
                self.error = f"No se encontró el archivo de pesos: {self.ruta_pesos.name}"
                return False
            fecha = self.ruta_pesos.stat().st_mtime
            if fecha == self._fecha_fallida:
                return False  # ya falló con este mismo archivo
            try:
                from inferencia_produccion import MotorInferenciaHanzi

                motor = MotorInferenciaHanzi(model_path=self.ruta_pesos)
                if motor.model.task != "classify":
                    raise ValueError(f"se esperaba un modelo de clasificación y es de tipo '{motor.model.task}'")
            except Exception as exc:  # un archivo dañado no debe tirar el servidor
                self._fecha_fallida = fecha
                self.error = f"No se pudo cargar {self.ruta_pesos.name}: {exc}"
                return False
            self._motor = motor
            self.error = None
            return True

    def reconocer(self, datos: bytes, modo: str, charset: str, top_k: int) -> dict:
        inicio = time.perf_counter()
        imagen = cv2.imdecode(np.frombuffer(datos, dtype=np.uint8), cv2.IMREAD_COLOR) if datos else None
        if imagen is None:
            raise ImagenInvalida("El cuerpo de la petición no es una imagen válida.")

        modelo_cargado = self.cargar_si_hace_falta()
        caja = localizar_trazo(imagen, modo)
        candidatos: list[dict] = []
        vista_modelo = None

        if caja is not None:
            # Lo que "ve" el modelo, para mostrarlo en la app
            procesada = preprocess_for_yolo(imagen, mode=modo)
            ok, png = cv2.imencode(".png", procesada)
            if ok:
                vista_modelo = base64.b64encode(png.tobytes()).decode("ascii")

            if modelo_cargado:
                with self._candado:
                    candidatos = self._motor.predecir_bytes(datos, mode=modo, top_k=top_k, charset=charset)

        return {
            "modelo_cargado": modelo_cargado,
            "hay_trazo": caja is not None,
            "caja": caja,
            "candidatos": candidatos,
            "vista_modelo": vista_modelo,
            "ms": round((time.perf_counter() - inicio) * 1000, 1),
        }
