import argparse
import json
from pathlib import Path
import tempfile
from typing import Literal
import cv2
import numpy as np
from ultralytics import YOLO

from pipeline_produccion import (
    PROFILES,
    _extraer_topk_de_probs,
    construir_tabla_clases,
    preprocess_for_yolo,
)

BASE_TEST_DIR = Path(__file__).resolve().parent
RUNS_CLS_DIR = BASE_TEST_DIR.parent / "train" / "runs" / "classify"         # Path al modelo.


def obtener_mejores_pesos() -> Path:
    runs = sorted(RUNS_CLS_DIR.glob("train*"), key=lambda p: p.stat().st_mtime)
    if not runs:
        raise FileNotFoundError(f"No se encontraron entrenamientos en {RUNS_CLS_DIR}")
    best_pt = runs[-1] / "weights" / "best.pt"
    if not best_pt.exists():
        raise FileNotFoundError(f"No existe el archivo de pesos: {best_pt}")
    return best_pt


class MotorInferenciaHanzi:
    """Mantiene el modelo cargado en memoria y ejecuta inferencia unitaria limpia."""

    def __init__(self, model_path: str | Path | None = None, imgsz: int = 96) -> None:
        resolved_weights = Path(model_path) if model_path is not None else obtener_mejores_pesos()
        self.model = YOLO(str(resolved_weights))
        self.imgsz = imgsz
        self._cache_clases: dict[str, tuple[dict[int, str], object]] = {}

    def _obtener_mapa_clases(
        self,
        names: dict[int, str],
        charset: Literal["mixed", "hanzi", "alnum"],
    ):
        if charset not in self._cache_clases:
            self._cache_clases[charset] = construir_tabla_clases(names, charset)
        return self._cache_clases[charset]

    def _inferir_desde_bgr(
        self,
        raw_bgr: np.ndarray,
        mode: Literal["pen", "marker"] = "pen",
        top_k: int = 5,
        charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
    ) -> list[dict[str, str | float]]:
        if mode not in PROFILES:
            raise ValueError(f"Modo inválido '{mode}'. Usa 'pen' o 'marker'.")

        temp_proc_path: Path | None = None
        clean_bgr: np.ndarray | None = None

        try:
            # 1. Transformar la imagen cruda al formato canónico 96x96
            clean_bgr = preprocess_for_yolo(raw_bgr, mode=mode, yolo_imgsz=self.imgsz)

            # 2. Guardar imagen procesada temporal para inferencia
            with tempfile.NamedTemporaryFile(
                prefix="proc_hanzi_", suffix=".png", delete=False
            ) as tmp_file:
                temp_proc_path = Path(tmp_file.name)

            if not cv2.imwrite(str(temp_proc_path), clean_bgr):
                raise RuntimeError("No se pudo escribir la imagen procesada temporal.")

            # 3. Ejecutar inferencia unitaria
            results = self.model.predict(
                source=str(temp_proc_path),
                imgsz=self.imgsz,
                verbose=False,
            )
            res = results[0]
            if res.probs is None:
                return []

            decoded_names, charset_mask = self._obtener_mapa_clases(res.names, charset)
            candidatos = _extraer_topk_de_probs(
                res.probs.data, decoded_names, charset_mask, top_k
            )

            return [
                {"caracter": cls_name, "confianza": score}
                for cls_name, score in candidatos
            ]
        finally:
            # 4. Eliminar siempre la imagen procesada temporal al finalizar
            if temp_proc_path is not None:
                temp_proc_path.unlink(missing_ok=True)
            del clean_bgr

    def predecir_archivo(
        self,
        ruta_imagen: str | Path,
        mode: Literal["pen", "marker"] = "pen",
        top_k: int = 5,
        charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
        eliminar_entrada: bool = False,
    ) -> list[dict[str, str | float]]:
        img_path = Path(ruta_imagen)
        if not img_path.is_file():
            raise FileNotFoundError(f"No se encontró la imagen de entrada: {img_path}")

        try:
            raw_bgr = cv2.imread(str(img_path))
            if raw_bgr is None:
                raise ValueError(f"No se pudo decodificar la imagen: {img_path}")
            return self._inferir_desde_bgr(
                raw_bgr=raw_bgr,
                mode=mode,
                top_k=top_k,
                charset=charset,
            )
        finally:
            if eliminar_entrada:
                img_path.unlink(missing_ok=True)

    def predecir_bytes(
        self,
        imagen_bytes: bytes,
        mode: Literal["pen", "marker"] = "pen",
        top_k: int = 5,
        charset: Literal["mixed", "hanzi", "alnum"] = "mixed",
    ) -> list[dict[str, str | float]]:
        buffer = np.frombuffer(imagen_bytes, dtype=np.uint8)
        raw_bgr = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
        if raw_bgr is None:
            raise ValueError("El buffer recibido no corresponde a una imagen válida.")

        return self._inferir_desde_bgr(
            raw_bgr=raw_bgr,
            mode=mode,
            top_k=top_k,
            charset=charset,
        )


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Inferencia unitaria de producción para reconocimiento manuscrito."
    )
    parser.add_argument("imagen", type=str, help="Ruta de la imagen a evaluar.")
    parser.add_argument(
        "--mode",
        choices=["pen", "marker"],
        default="pen",
        help="Perfil de trazo: 'pen' (pluma/lápiz) o 'marker' (plumón).",
    )
    parser.add_argument(
        "--charset",
        choices=["mixed", "hanzi", "alnum"],
        default="mixed",
        help="Filtro de alfabeto: 'mixed', 'hanzi' o 'alnum'.",
    )
    parser.add_argument(
        "--top-k",
        type=int,
        default=5,
        help="Cantidad de candidatos principales a devolver.",
    )
    parser.add_argument(
        "--weights",
        type=str,
        default=None,
        help="Ruta opcional a best.pt (por defecto usa el entrenamiento más reciente).",
    )
    parser.add_argument(
        "--eliminar-entrada",
        action="store_true",
        help="Elimina también la imagen original tras obtener la predicción.",
    )
    args = parser.parse_args()

    motor = MotorInferenciaHanzi(model_path=args.weights)
    top_predicciones = motor.predecir_archivo(
        ruta_imagen=args.imagen,
        mode=args.mode,
        top_k=args.top_k,
        charset=args.charset,
        eliminar_entrada=args.eliminar_entrada,
    )
    print(json.dumps(top_predicciones, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()