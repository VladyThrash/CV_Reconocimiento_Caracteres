"""Pruebas de la ficha de caracteres. No necesitan MongoDB: usan un diccionario simulado."""

import sys
from pathlib import Path
from urllib.parse import quote

import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app import crear_app  # noqa: E402
from diccionario import BaseNoDisponible, Diccionario, dar_forma  # noqa: E402

DOCUMENTO = {
    "_id": "好",
    "pinyin": ["hǎo"],
    "significado_es": "bueno, bien",
    "definicion_en": "good",
    "traduccion": "automatica",
    "radical": "女",
    "componentes": ["女", "子"],
    "datos_radical": [{"_id": "女", "pinyin": ["nǚ"], "significado_es": "mujer"}],
    # $lookup no garantiza el orden de los componentes
    "datos_componentes": [
        {"_id": "子", "pinyin": ["zǐ"], "definicion_en": "child"},
        {"_id": "女", "pinyin": ["nǚ"], "significado_es": "mujer"},
    ],
    "datos_familia": [
        {"_id": "她", "pinyin": ["tā"], "significado_es": "ella"},
        {"_id": "妈", "pinyin": ["mā"], "significado_es": "mamá"},
    ],
}


class DiccionarioFalso(Diccionario):
    def __init__(self, respuesta):
        self.respuesta = respuesta

    def ficha(self, caracter):
        if isinstance(self.respuesta, Exception):
            raise self.respuesta
        return self.respuesta

    trazos = ficha


def pedir(tmp_path, respuesta, caracter="好", ruta="caracter"):
    cliente = TestClient(crear_app(tmp_path / "no_hay.pt", DiccionarioFalso(respuesta)))
    return cliente.get(f"/{ruta}/" + quote(caracter))


def test_da_forma_respetando_orden_e_idioma():
    ficha = dar_forma(DOCUMENTO)
    assert ficha["significado"] == "bueno, bien"
    assert ficha["idioma"] == "es"
    assert ficha["sin_revisar"] is True
    assert ficha["radical"]["significado"] == "mujer"
    assert [c["caracter"] for c in ficha["componentes"]] == ["女", "子"]
    assert ficha["componentes"][1]["idioma"] == "en"
    assert [c["caracter"] for c in ficha["familia"]] == ["她", "妈"]
    assert ficha["familia"][1]["significado"] == "mamá"


def test_sin_radical_no_hay_familia():
    ficha = dar_forma({"_id": "A", "radical": "", "datos_familia": [{"_id": "B"}]})
    assert ficha["familia"] == []


def test_sin_traduccion_usa_el_ingles_y_tolera_partes_desconocidas():
    ficha = dar_forma({"_id": "倓", "pinyin": ["tán"], "definicion_en": "peaceful",
                       "radical": "人", "componentes": ["炎"]})
    assert (ficha["significado"], ficha["idioma"], ficha["sin_revisar"]) == ("peaceful", "en", False)
    assert ficha["componentes"][0] == {"caracter": "炎", "pinyin": [], "significado": None, "idioma": None}


def test_ruta_devuelve_la_ficha(tmp_path):
    respuesta = pedir(tmp_path, dar_forma(DOCUMENTO))
    assert respuesta.status_code == 200
    assert respuesta.json()["caracter"] == "好"


@pytest.mark.parametrize(
    "respuesta, caracter, codigo",
    [(None, "好", 404), (BaseNoDisponible("apagada"), "好", 503), (None, "好好", 400)],
)
def test_ruta_informa_los_fallos(tmp_path, respuesta, caracter, codigo):
    for ruta in ("caracter", "trazos"):
        assert pedir(tmp_path, respuesta, caracter, ruta).status_code == codigo


class ColeccionFalsa:
    def __init__(self, documentos):
        self.documentos = documentos

    def find_one(self, filtro):
        return self.documentos.get(filtro["_id"])


def test_trazos_conserva_el_orden_y_avisa_si_no_hay():
    documento = {"_id": "二", "contornos": ["M 0 0 Z", "M 1 1 Z"], "medianas": [[[0, 0]], [[1, 1]]]}
    diccionario = Diccionario({"hanziguard": {"trazos": ColeccionFalsa({"二": documento})}})
    assert diccionario.trazos("二") == {"caracter": "二", "contornos": documento["contornos"],
                                       "medianas": documento["medianas"]}
    assert diccionario.trazos("A") is None
