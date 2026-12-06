from pathlib import Path
from pipeline_produccion import run_blind_test_directory

BASE_TEST_DIR = Path(__file__).resolve().parent
RUNS_CLS_DIR = BASE_TEST_DIR.parent / "train" / "runs" / "classify"             # Salida del modelo de clasificación entrenado.

INPUT_DIR = BASE_TEST_DIR / "blind_tests" / "entrada"                           # Imagenes a probar en blind_test.
OUTPUT_DIR = BASE_TEST_DIR / "blind_tests" / "salida_procesada"                 # Salida de la inferencia sobre imagenes blind_test.


def obtener_mejores_pesos() -> Path:
    runs = sorted(RUNS_CLS_DIR.glob("train*"), key=lambda p: p.stat().st_mtime)
    if not runs:
        raise FileNotFoundError(f"No se encontraron entrenamientos en {RUNS_CLS_DIR}")
    best_pt = runs[-1] / "weights" / "best.pt"
    if not best_pt.exists():
        raise FileNotFoundError(f"No existe el archivo de pesos: {best_pt}")
    return best_pt


def main() -> None:
    INPUT_DIR.mkdir(parents=True, exist_ok=True)
    model_path = obtener_mejores_pesos()
    print(f"Cargando modelo: {model_path}\n")

    # mode: "pen" (bolígrafo/lápiz) o "marker" (plumón grueso)
    # charset: "mixed" (todos), "hanzi" (solo ideogramas CJK) o "alnum" (solo A-Z / 0-9)
    run_blind_test_directory(
        input_dir=INPUT_DIR,
        output_dir=OUTPUT_DIR,
        model_path=model_path,
        mode="pen",
        top_k=5,
        charset="mixed",
    )


if __name__ == "__main__":
    main()