# Descarga el orden de trazos (graphics.txt, unos 31 MB) y su licencia desde Make Me a Hanzi.
# No esta en el repositorio por su tamano. Uso:  .\descargar_trazos.ps1   y despues  .\iniciar_base.ps1
# Licencia de los datos: Arphic Public License (ARPHICPL.TXT); debe acompanar siempre al archivo.
$ErrorActionPreference = 'Stop'
$destino = Join-Path $PSScriptRoot 'datos\makemeahanzi_trazos'
$origen = 'https://raw.githubusercontent.com/skishore/makemeahanzi/master'
# Huella de la version con la que se probo el proyecto (2026-12-04)
$huella = 'A28C478B5178E98F67F510B2D52FDE08A69DC664654EF43498253B9B764D46EE'

New-Item -ItemType Directory -Force $destino | Out-Null
Invoke-WebRequest "$origen/graphics.txt" -OutFile (Join-Path $destino 'graphics.txt')
Invoke-WebRequest "$origen/APL/english/ARPHICPL.TXT" -OutFile (Join-Path $destino 'ARPHICPL.TXT')

$real = (Get-FileHash (Join-Path $destino 'graphics.txt') -Algorithm SHA256).Hash
if ($real -ne $huella) {
    Write-Warning 'graphics.txt cambio respecto a la version probada; si algo falla, revisa el formato.'
}
Write-Host "Listo: $destino"
