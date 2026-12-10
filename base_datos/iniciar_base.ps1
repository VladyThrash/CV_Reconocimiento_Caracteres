# Enciende MongoDB (Docker) y carga el diccionario de caracteres.
# Uso:  .\iniciar_base.ps1      (Docker Desktop debe estar abierto)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$python = Join-Path $PSScriptRoot '..\servidor\.venv\Scripts\python.exe'

if (-not (Test-Path $python)) {
    throw 'Primero ejecuta servidor\iniciar_servidor.ps1 para crear el entorno de Python.'
}

docker version --format '{{.Server.Version}}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Docker no responde. Abre Docker Desktop y vuelve a intentarlo.' }

& $python preparar.py
docker compose up -d
if ($LASTEXITCODE -ne 0) { throw 'No se pudo encender MongoDB.' }

& $python cargar_datos.py
