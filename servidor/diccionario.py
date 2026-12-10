"""Ficha de un carácter (pinyin, significado, radical y componentes) y sus trazos, leídos de MongoDB.

El servidor entra con el usuario `hg_servidor`, que solo puede leer. Las credenciales salen de
`base_datos/.env`; la variable HANZI_MONGO_URI permite apuntar a otra instancia.
Si la base no está disponible, el reconocimiento sigue funcionando.
"""

import os
from pathlib import Path

from pymongo import MongoClient
from pymongo.errors import PyMongoError

RUTA_ENV = Path(__file__).resolve().parents[1] / "base_datos" / ".env"
ESPERA_MS = 1500
MAX_FAMILIA = 3


class BaseNoDisponible(RuntimeError):
    """MongoDB está apagado, sin configurar o rechazó la conexión."""


def _conexion_local() -> MongoClient | None:
    uri = os.environ.get("HANZI_MONGO_URI")
    if uri:
        return MongoClient(uri, serverSelectionTimeoutMS=ESPERA_MS)
    if not RUTA_ENV.is_file():
        return None
    env = dict(l.split("=", 1) for l in RUTA_ENV.read_text(encoding="utf-8").splitlines() if "=" in l)
    clave = env.get("HG_SERVIDOR_PASSWORD")
    if not clave:
        return None
    return MongoClient(
        "mongodb://127.0.0.1:27017",
        username="hg_servidor",
        password=clave,
        authSource="hanziguard",
        serverSelectionTimeoutMS=ESPERA_MS,
    )


def consulta_ficha(caracter: str) -> list[dict]:
    """Agregación: el carácter junto con su radical, sus componentes y su familia."""
    resumen = {"pinyin": 1, "significado_es": 1, "definicion_en": 1}
    # Familia: otros caracteres con el mismo radical. Solo los que el modelo puede
    # reconocer y tienen significado en español; el índice de `radical` acelera la búsqueda.
    familia = [
        {"$match": {"_id": {"$ne": caracter}, "en_modelo": True, "significado_es": {"$exists": True},
                    # El radical mismo no se repite: la ficha ya lo muestra aparte
                    "$expr": {"$ne": ["$_id", "$radical"]}}},
        {"$sort": {"_id": 1}},
        {"$limit": MAX_FAMILIA},
        {"$project": resumen},
    ]
    return [
        {"$match": {"_id": caracter}},
        {"$lookup": {"from": "caracteres", "localField": "radical", "foreignField": "_id",
                     "pipeline": [{"$project": resumen}], "as": "datos_radical"}},
        {"$lookup": {"from": "caracteres", "localField": "componentes", "foreignField": "_id",
                     "pipeline": [{"$project": resumen}], "as": "datos_componentes"}},
        {"$lookup": {"from": "caracteres", "localField": "radical", "foreignField": "radical",
                     "pipeline": familia, "as": "datos_familia"}},
    ]


def _significado(documento: dict) -> tuple[str | None, str | None]:
    """Devuelve (texto, idioma). Prefiere español y recurre al inglés de la fuente."""
    if documento.get("significado_es"):
        return documento["significado_es"], "es"
    if documento.get("definicion_en"):
        return documento["definicion_en"], "en"
    return None, None


def dar_forma(documento: dict) -> dict:
    """Convierte el resultado de la agregación al JSON que espera la app."""
    def parte(caracter: str, encontrados: dict[str, dict]) -> dict:
        datos = encontrados.get(caracter, {})
        texto, idioma = _significado(datos)
        return {"caracter": caracter, "pinyin": datos.get("pinyin", []), "significado": texto, "idioma": idioma}

    radicales = {d["_id"]: d for d in documento.get("datos_radical", [])}
    componentes = {d["_id"]: d for d in documento.get("datos_componentes", [])}
    texto, idioma = _significado(documento)
    radical = documento.get("radical")
    return {
        "caracter": documento["_id"],
        "pinyin": documento.get("pinyin", []),
        "significado": texto,
        "idioma": idioma,
        "sin_revisar": idioma == "es" and documento.get("traduccion") == "automatica",
        "radical": parte(radical, radicales) if radical else None,
        # En el orden en que aparecen al escribir el carácter, no en el que los devuelve $lookup
        "componentes": [parte(c, componentes) for c in documento.get("componentes", [])],
        # Sin radical, $lookup juntaría caracteres que no tienen nada en común
        "familia": [parte(d["_id"], {d["_id"]: d}) for d in documento.get("datos_familia", [])] if radical else [],
    }


class Diccionario:
    def __init__(self, cliente: MongoClient | None = None) -> None:
        self._cliente = cliente if cliente is not None else _conexion_local()

    def ficha(self, caracter: str) -> dict | None:
        """Ficha del carácter, o None si no está en la base."""
        resultado = self._consultar(lambda base: list(base["caracteres"].aggregate(consulta_ficha(caracter))))
        return dar_forma(resultado[0]) if resultado else None

    def trazos(self, caracter: str) -> dict | None:
        """Contornos y medianas en orden de escritura, o None si no hay datos."""
        documento = self._consultar(lambda base: base["trazos"].find_one({"_id": caracter}))
        if documento is None:
            return None
        return {"caracter": caracter, "contornos": documento["contornos"], "medianas": documento["medianas"]}

    def _consultar(self, operacion):
        if self._cliente is None:
            # La base pudo prepararse después de arrancar el servidor
            self._cliente = _conexion_local()
        if self._cliente is None:
            raise BaseNoDisponible("La base de datos no está configurada (ejecuta base_datos\\iniciar_base.ps1).")
        try:
            return operacion(self._cliente["hanziguard"])
        except PyMongoError as error:
            raise BaseNoDisponible("No se pudo consultar MongoDB. ¿Está Docker Desktop abierto?") from error

    def cerrar(self) -> None:
        if self._cliente is not None:
            self._cliente.close()
