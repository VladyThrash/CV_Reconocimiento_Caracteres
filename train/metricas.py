from pathlib import Path
import pandas as pd

BASE_TRAIN_DIR = Path(__file__).resolve().parent
RUNS_DIR = BASE_TRAIN_DIR / "runs" / "classify"


def mostrar_tabla_metricas() -> None:
    runs = sorted(RUNS_DIR.glob("train*"), key=lambda p: p.stat().st_mtime)
    if not runs:
        raise FileNotFoundError(f"No hay entrenamientos registrados en {RUNS_DIR}")

    ultimo_run = runs[-1]
    csv_path = ultimo_run / "results.csv"
    df = pd.read_csv(csv_path)
    df.columns = df.columns.str.strip()

    cols = [c for c in df.columns if not c.startswith("lr/")]
    print(f"Carpeta: {ultimo_run}")
    print(f"Pesos óptimos: {ultimo_run / 'weights' / 'best.pt'}\n")
    print(df[cols].to_string(index=False))


if __name__ == "__main__":
    mostrar_tabla_metricas()