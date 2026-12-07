# Arranca el servidor de inferencia (crea el entorno virtual la primera vez).
# Uso:  .\iniciar_servidor.ps1  [-Puerto 8000]
param([int]$Puerto = 8000)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$python = Join-Path $PSScriptRoot '.venv\Scripts\python.exe'

if (-not (Test-Path $python)) {
    Write-Host 'Creando entorno virtual e instalando dependencias (solo la primera vez)...'
    python -m venv .venv
    & $python -m pip install --upgrade pip
    & $python -m pip install torch torchvision --index-url https://download.pytorch.org/whl/cpu
    & $python -m pip install -r requirements.txt
}

if (-not (Test-Path 'pesos\best.pt') -and -not $env:HANZI_PESOS) {
    Write-Warning 'Falta pesos\best.pt: el servidor arrancará, pero no reconocerá caracteres hasta que lo copies ahí.'
}

Write-Host ''
Write-Host 'Direcciones que puede usar la app (Ajustes > Servidor):'
Write-Host "  Emulador de Android Studio : http://10.0.2.2:$Puerto"
Write-Host "  Teléfono por USB           : http://127.0.0.1:$Puerto   (antes: adb reverse tcp:$Puerto tcp:$Puerto)"
Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notmatch '^(127\.|169\.254\.)' } |
    ForEach-Object { Write-Host "  Teléfono por red ($($_.InterfaceAlias)) : http://$($_.IPAddress):$Puerto" }
Write-Host ''

& $python -m uvicorn app:app --host 0.0.0.0 --port $Puerto
