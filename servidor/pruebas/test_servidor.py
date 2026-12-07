"""Pruebas del servidor. Ejecutar desde `servidor/`:  .venv\\Scripts\\python -m pytest pruebas

La prueba con modelo solo corre si HANZI_PRUEBA_PESOS apunta a un archivo .pt de clasificación.
"""

import os
import sys
from pathlib import Path

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app import crear_app  # noqa: E402
from pipeline_produccion import PROFILES, crop_and_center_character, extract_clean_ink  # noqa: E402
from trazo import caja_de_componentes  # noqa: E402


def hoja_con_caracter(lado: int = 600) -> np.ndarray:
    """Hoja blanca con un 十 dibujado con trazos entre (150,150) y (450,450)."""
    img = np.full((lado, lado, 3), 235, dtype=np.uint8)
    cv2.line(img, (150, 300), (450, 300), (20, 20, 20), 14)
    cv2.line(img, (300, 150), (300, 450), (20, 20, 20), 14)
    return img


def como_jpeg(img: np.ndarray) -> bytes:
    return cv2.imencode(".jpg", img)[1].tobytes()


@pytest.fixture(scope="module")
def cliente_sin_modelo(tmp_path_factory) -> TestClient:
    return TestClient(crear_app(tmp_path_factory.mktemp("pesos") / "no_existe.pt"))


def test_salud_sin_pesos(cliente_sin_modelo):
    datos = cliente_sin_modelo.get("/salud").json()
    assert datos["modelo_cargado"] is False
    assert "no_existe.pt" in datos["detalle"]


def test_localiza_el_trazo_sin_modelo(cliente_sin_modelo):
    datos = cliente_sin_modelo.post("/reconocer", content=como_jpeg(hoja_con_caracter())).json()
    assert datos["hay_trazo"] is True
    assert datos["candidatos"] == []
    assert datos["vista_modelo"]
    caja = datos["caja"]
    assert caja["x"] == pytest.approx(0.24, abs=0.04)
    assert caja["y"] == pytest.approx(0.24, abs=0.04)
    assert caja["w"] == pytest.approx(0.52, abs=0.06)
    assert caja["h"] == pytest.approx(0.52, abs=0.06)


def test_hoja_en_blanco_no_tiene_trazo(cliente_sin_modelo):
    blanco = np.full((500, 500, 3), 230, dtype=np.uint8)
    datos = cliente_sin_modelo.post("/reconocer", content=como_jpeg(blanco)).json()
    assert datos["hay_trazo"] is False
    assert datos["caja"] is None
    assert datos["candidatos"] == []


@pytest.mark.parametrize("cuerpo", [b"", b"esto no es una imagen"])
def test_rechaza_cuerpos_invalidos(cliente_sin_modelo, cuerpo):
    assert cliente_sin_modelo.post("/reconocer", content=cuerpo).status_code == 400


def test_rechaza_imagenes_enormes(cliente_sin_modelo):
    assert cliente_sin_modelo.post("/reconocer", content=b"0" * (7 * 1024 * 1024)).status_code == 413


def test_rechaza_parametros_desconocidos(cliente_sin_modelo):
    r = cliente_sin_modelo.post("/reconocer?modo=crayon", content=como_jpeg(hoja_con_caracter()))
    assert r.status_code == 422


def test_pesos_danados_no_tiran_el_servidor(tmp_path):
    malo = tmp_path / "best.pt"
    malo.write_bytes(b"no soy un modelo")
    cliente = TestClient(crear_app(malo))
    assert cliente.get("/salud").json()["modelo_cargado"] is False
    assert cliente.post("/reconocer", content=como_jpeg(hoja_con_caracter())).status_code == 200


@pytest.mark.parametrize("modo", ["pen", "marker"])
def test_caja_coincide_con_el_recorte(modo):
    """El lado del lienzo que genera el pipeline original debe corresponder con nuestra caja."""
    perfil = PROFILES[modo]
    img = hoja_con_caracter()
    cv2.circle(img, (520, 90), 6, (20, 20, 20), -1)  # mancha lejana que ambos deben ignorar
    limpia = extract_clean_ink(img, perfil)
    _, _, w, h = caja_de_componentes(limpia, perfil.min_component_area)
    lienzo = crop_and_center_character(limpia, perfil)
    esperado = max(w, h) + 2 * int(round(max(w, h) * 0.18))
    assert lienzo.shape == (esperado, esperado)


@pytest.mark.skipif(not os.environ.get("HANZI_PRUEBA_PESOS"), reason="sin pesos de prueba")
def test_flujo_completo_con_modelo():
    cliente = TestClient(crear_app(Path(os.environ["HANZI_PRUEBA_PESOS"])))
    assert cliente.get("/salud").json()["modelo_cargado"] is True
    datos = cliente.post(
        "/reconocer?charset=mixed&top_k=3", content=como_jpeg(hoja_con_caracter())
    ).json()
    assert datos["modelo_cargado"] is True
    assert len(datos["candidatos"]) == 3
    confianzas = [c["confianza"] for c in datos["candidatos"]]
    assert confianzas == sorted(confianzas, reverse=True)
    assert all(c["caracter"] for c in datos["candidatos"])
