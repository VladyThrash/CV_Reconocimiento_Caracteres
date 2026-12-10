"""Crea la base `hanziguard` en MongoDB: roles, usuarios, esquema, índices y datos.

Se puede ejecutar las veces que haga falta: actualiza los documentos sin duplicarlos.

Uso (normalmente lo llama iniciar_base.ps1):
    python cargar_datos.py
"""

import json
import sys
from pathlib import Path

from pymongo import MongoClient, ReplaceOne, UpdateOne
from pymongo.errors import OperationFailure, PyMongoError

CARPETA = Path(__file__).resolve().parent
DICCIONARIO = CARPETA / "datos" / "makemeahanzi" / "dictionary.txt"
SIGNIFICADOS_ES = CARPETA / "datos" / "significados_es.txt"
VOCABULARIO = CARPETA / "datos" / "vocabulario_modelo.txt"
TRAZOS = CARPETA / "datos" / "makemeahanzi_trazos" / "graphics.txt"
BASE = "hanziguard"

# Principio de menor privilegio: el servidor de la app solo puede leer; (acciones, colecciones)
ROLES = {
    "lectorCaracteres": (["find"], ["caracteres", "trazos"]),
    "editorCaracteres": (["find", "insert", "update", "remove"], ["caracteres"]),
}
USUARIOS = {
    "hg_servidor": ("HG_SERVIDOR_PASSWORD", "lectorCaracteres"),
    "hg_editor": ("HG_EDITOR_PASSWORD", "editorCaracteres"),
}

ESQUEMA = {
    "$jsonSchema": {
        "bsonType": "object",
        "required": ["_id", "pinyin", "radical", "componentes", "en_modelo"],
        "properties": {
            "_id": {"bsonType": "string", "description": "El carácter"},
            "pinyin": {"bsonType": "array", "items": {"bsonType": "string"}},
            "significado_es": {"bsonType": "string"},
            "definicion_en": {"bsonType": "string"},
            "traduccion": {"enum": ["automatica", "revisada"]},
            "radical": {"bsonType": "string"},
            "descomposicion": {"bsonType": "string"},
            "componentes": {"bsonType": "array", "items": {"bsonType": "string"}},
            "etimologia": {"bsonType": "object"},
            "en_modelo": {"bsonType": "bool", "description": "El modelo puede reconocerlo"},
        },
    }
}


# Forma de cada trazo (contorno SVG) y su recorrido (mediana), en orden de escritura
ESQUEMA_TRAZOS = {
    "$jsonSchema": {
        "bsonType": "object",
        "required": ["_id", "contornos", "medianas"],
        "properties": {
            "_id": {"bsonType": "string", "description": "El carácter"},
            "contornos": {"bsonType": "array", "minItems": 1, "items": {"bsonType": "string"}},
            "medianas": {"bsonType": "array", "minItems": 1, "items": {"bsonType": "array"}},
        },
    }
}


def leer_env(ruta: Path = CARPETA / ".env") -> dict[str, str]:
    if not ruta.is_file():
        raise SystemExit("Falta .env: ejecuta preparar.py (o iniciar_base.ps1).")
    pares = (linea.split("=", 1) for linea in ruta.read_text(encoding="utf-8").splitlines() if "=" in linea)
    return {clave.strip(): valor.strip() for clave, valor in pares}


def componentes_de(descomposicion: str) -> list[str]:
    """Quita los operadores de composición (⿰, ⿱…).

    Si la fuente desconoce alguna parte (？) no devuelve nada: mostrar solo las demás confunde
    (para 水 quedaría únicamente el gancho 亅).
    """
    if "？" in descomposicion:
        return []
    partes = [c for c in descomposicion if not 0x2FF0 <= ord(c) <= 0x2FFF]
    return list(dict.fromkeys(partes))


def leer_significados() -> dict[str, str]:
    significados: dict[str, str] = {}
    for linea in SIGNIFICADOS_ES.read_text(encoding="utf-8").splitlines():
        if linea and not linea.startswith("#"):
            caracter, texto = linea.split("|", 1)
            significados[caracter.strip()] = texto.strip()
    return significados


def documentos():
    significados = leer_significados()
    modelo = set(VOCABULARIO.read_text(encoding="utf-8").split())
    with open(DICCIONARIO, encoding="utf-8") as archivo:
        for linea in archivo:
            entrada = json.loads(linea)
            caracter = entrada["character"]
            documento = {
                "pinyin": entrada.get("pinyin", []),
                "radical": entrada.get("radical", ""),
                "descomposicion": entrada.get("decomposition", ""),
                "componentes": [c for c in componentes_de(entrada.get("decomposition", "")) if c != caracter],
                "en_modelo": caracter in modelo,
            }
            if entrada.get("definition"):
                documento["definicion_en"] = entrada["definition"]
            etimologia = entrada.get("etymology")
            if etimologia:
                nombres = {"type": "tipo", "hint": "pista", "phonetic": "fonetico", "semantic": "semantico"}
                documento["etimologia"] = {nombres.get(k, k): v for k, v in etimologia.items() if v}
            yield caracter, documento, significados.get(caracter)


def crear_roles_y_usuarios(base, env: dict[str, str]) -> None:
    for rol, (acciones, colecciones) in ROLES.items():
        privilegios = [{"resource": {"db": BASE, "collection": c}, "actions": acciones} for c in colecciones]
        try:
            base.command("createRole", rol, privileges=privilegios, roles=[])
        except OperationFailure as error:
            if error.code != 51002:  # el rol ya existe
                raise
            base.command("updateRole", rol, privileges=privilegios, roles=[])
    for usuario, (variable, rol) in USUARIOS.items():
        try:
            base.command("createUser", usuario, pwd=env[variable], roles=[rol])
        except OperationFailure as error:
            if error.code != 51003:  # el usuario ya existe
                raise
            base.command("updateUser", usuario, pwd=env[variable], roles=[rol])


def crear_coleccion(base) -> None:
    if "caracteres" not in base.list_collection_names():
        base.create_collection("caracteres", validator=ESQUEMA)
    else:
        base.command("collMod", "caracteres", validator=ESQUEMA)
    coleccion = base["caracteres"]
    coleccion.create_index("radical")
    coleccion.create_index("componentes")
    coleccion.create_index("pinyin")


def cargar(base) -> int:
    operaciones = []
    for caracter, documento, significado in documentos():
        # Una traducción que alguien ya revisó no se vuelve a sobrescribir
        operaciones.append(UpdateOne({"_id": caracter}, {"$set": documento}, upsert=True))
        if significado:
            operaciones.append(
                UpdateOne(
                    {"_id": caracter, "traduccion": {"$ne": "revisada"}},
                    {"$set": {"significado_es": significado, "traduccion": "automatica"}},
                )
            )
    base["caracteres"].bulk_write(operaciones, ordered=True)
    return base["caracteres"].estimated_document_count()


def cargar_trazos(base) -> int:
    """Los datos se copian sin alterar la geometría; solo cambian los nombres de los campos."""
    if not TRAZOS.is_file():
        print(f"Sin datos de trazos ({TRAZOS.name}): la app no mostrará el modelo 3D. "
              "Descárgalos con base_datos\\descargar_trazos.ps1 y repite iniciar_base.ps1.")
        return 0
    if "trazos" not in base.list_collection_names():
        base.create_collection("trazos", validator=ESQUEMA_TRAZOS)
    else:
        base.command("collMod", "trazos", validator=ESQUEMA_TRAZOS)
    operaciones = []
    with open(TRAZOS, encoding="utf-8") as archivo:
        for linea in archivo:
            entrada = json.loads(linea)
            documento = {"contornos": entrada["strokes"], "medianas": entrada["medians"]}
            operaciones.append(ReplaceOne({"_id": entrada["character"]}, documento, upsert=True))
    base["trazos"].bulk_write(operaciones, ordered=False)
    return base["trazos"].estimated_document_count()


def main() -> None:
    sys.stdout.reconfigure(encoding="utf-8")
    env = leer_env()
    try:
        with MongoClient(
            "mongodb://127.0.0.1:27017",
            username="hg_admin",
            password=env["MONGO_ADMIN_PASSWORD"],
            authSource="admin",
            serverSelectionTimeoutMS=30_000,
        ) as cliente:
            base = cliente[BASE]
            crear_coleccion(base)
            crear_roles_y_usuarios(base, env)
            total = cargar(base)
            con_trazos = cargar_trazos(base)
            traducidos = base["caracteres"].count_documents({"significado_es": {"$exists": True}})
            del_modelo = base["caracteres"].count_documents({"en_modelo": True})
    except PyMongoError as error:
        raise SystemExit(f"No se pudo preparar la base de datos: {error}") from error
    print(f"Listo: {total} caracteres, {del_modelo} reconocibles por el modelo, {traducidos} con significado en español, "
          f"{con_trazos} con orden de trazos.")


if __name__ == "__main__":
    main()
