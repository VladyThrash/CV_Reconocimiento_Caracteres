"""API de inferencia de HanziGuard AR.

Arranque:  python -m uvicorn app:app --host 0.0.0.0 --port 8000
Pesos:     pesos/best.pt (o la ruta indicada en la variable de entorno HANZI_PESOS)
"""

import os
from pathlib import Path
from typing import Literal

from fastapi import FastAPI, HTTPException, Query, Request
from fastapi.concurrency import run_in_threadpool

from diccionario import BaseNoDisponible, Diccionario
from reconocedor import BASE_DIR, ImagenInvalida, Reconocedor

MAX_BYTES = 6 * 1024 * 1024


def crear_app(ruta_pesos: Path | None = None, diccionario: Diccionario | None = None) -> FastAPI:
    ruta = ruta_pesos or Path(os.environ.get("HANZI_PESOS") or BASE_DIR / "pesos" / "best.pt")
    reconocedor = Reconocedor(ruta)
    diccionario = diccionario or Diccionario()
    app = FastAPI(title="HanziGuard AR - Servidor de inferencia", version="0.1.0")

    @app.get("/salud")
    def salud() -> dict:
        reconocedor.cargar_si_hace_falta()
        return {
            "estado": "ok",
            "modelo_cargado": reconocedor.listo,
            "clases": reconocedor.total_clases,
            "detalle": reconocedor.error,
        }

    @app.post("/reconocer")
    async def reconocer(
        request: Request,
        modo: Literal["pen", "marker"] = "pen",
        charset: Literal["mixed", "hanzi", "alnum"] = "hanzi",
        top_k: int = Query(5, ge=1, le=10),
    ) -> dict:
        """El cuerpo de la petición es la imagen (JPEG o PNG) de la región enfocada."""
        datos = bytearray()
        async for parte in request.stream():
            datos.extend(parte)
            if len(datos) > MAX_BYTES:
                raise HTTPException(status_code=413, detail="Imagen demasiado grande.")
        try:
            return await run_in_threadpool(reconocedor.reconocer, bytes(datos), modo, charset, top_k)
        except ImagenInvalida as exc:
            raise HTTPException(status_code=400, detail=str(exc)) from exc

    def consultar(buscar, caracter: str, ausente: str) -> dict:
        if len(caracter) != 1:
            raise HTTPException(status_code=400, detail="Se espera un solo carácter.")
        try:
            resultado = buscar(caracter)
        except BaseNoDisponible as exc:
            raise HTTPException(status_code=503, detail=str(exc)) from exc
        if resultado is None:
            raise HTTPException(status_code=404, detail=ausente)
        return resultado

    # Sin async: pymongo es bloqueante
    @app.get("/caracter/{caracter}")
    def caracter(caracter: str) -> dict:
        """Ficha de un carácter reconocido."""
        return consultar(diccionario.ficha, caracter, "Ese carácter no está en el diccionario.")

    @app.get("/trazos/{caracter}")
    def trazos(caracter: str) -> dict:
        """Forma de los trazos en orden de escritura, para el modelo 3D."""
        return consultar(diccionario.trazos, caracter, "No hay trazos para ese carácter.")

    return app


app = crear_app()
