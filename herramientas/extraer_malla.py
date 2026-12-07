"""Genera los recursos del villano para Android a partir del programa OpenGL original.

Lee los nodos, los triángulos y el contorno de `villano_original/GC_Rostro_Fase2_Hacker_v2.c`
y escribe `android/app/src/main/assets/enemigo/malla.txt`. También copia la textura BMP.

Uso:  python herramientas/extraer_malla.py
"""

import re
import shutil
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
ORIGEN = RAIZ / "herramientas" / "villano_original"
DESTINO = RAIZ / "android" / "app" / "src" / "main" / "assets" / "enemigo"


def bloque(codigo: str, declaracion: str) -> str:
    """Contenido entre las llaves del arreglo cuya declaración coincide con la expresión."""
    inicio = re.search(declaracion + r"[^=]*=\s*\{", codigo)
    if not inicio:
        raise ValueError(f"No se encontró el arreglo: {declaracion}")
    fin = codigo.index("};", inicio.end())
    return codigo[inicio.end() : fin]


def main() -> None:
    codigo = (ORIGEN / "GC_Rostro_Fase2_Hacker_v2.c").read_text(encoding="utf-8", errors="replace")

    numero = r"(-?\d+(?:\.\d+)?)f?"
    nodos = re.findall(
        rf'\{{\s*(\d+)\s*,\s*"[^"]*"\s*,\s*{numero}\s*,\s*{numero}\s*,\s*{numero}\s*\}}',
        bloque(codigo, r"rostro_base\[TOTAL_NODOS\]"),
    )
    triangulos = re.findall(r"\{\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*\}", bloque(codigo, r"triangulos\[\]\[3\]"))
    borde = re.findall(r"\d+", bloque(codigo, r"borde\[NODOS_BORDE\]"))

    assert [int(n[0]) for n in nodos] == list(range(478)), f"nodos inesperados: {len(nodos)}"
    assert len(triangulos) == 917, f"triángulos inesperados: {len(triangulos)}"
    assert len(borde) == 37, f"nodos de borde inesperados: {len(borde)}"
    assert all(0 <= int(i) < 478 for t in triangulos for i in t)

    DESTINO.mkdir(parents=True, exist_ok=True)
    lineas = [f"nodos {len(nodos)}", *(f"{x} {y} {z}" for _, x, y, z in nodos)]
    lineas += [f"triangulos {len(triangulos)}", *(" ".join(t) for t in triangulos)]
    lineas += [f"borde {len(borde)}", " ".join(borde)]
    (DESTINO / "malla.txt").write_text("\n".join(lineas) + "\n", encoding="ascii", newline="\n")
    shutil.copyfile(ORIGEN / "textura_anonymous.bmp", DESTINO / "textura_anonymous.bmp")
    print(f"Malla escrita en {DESTINO}: {len(nodos)} nodos, {len(triangulos)} triángulos, {len(borde)} de borde.")


if __name__ == "__main__":
    main()
