"""Genera base_datos/.env con contraseñas aleatorias, si todavía no existe.

El archivo queda fuera del control de versiones (ver .gitignore).
"""

import secrets
from pathlib import Path

RUTA = Path(__file__).resolve().parent / ".env"
CLAVES = ("MONGO_ADMIN_PASSWORD", "HG_SERVIDOR_PASSWORD", "HG_EDITOR_PASSWORD")


def main() -> None:
    if RUTA.exists():
        print(".env ya existe; se conserva.")
        return
    lineas = [f"{clave}={secrets.token_urlsafe(18)}" for clave in CLAVES]
    RUTA.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"Contraseñas nuevas guardadas en {RUTA.name} (no lo compartas ni lo subas al repositorio).")


if __name__ == "__main__":
    main()
