# Diagnostico de la conexion con SEDAM: correr estando conectada a la red del KU.
#   powershell -ExecutionPolicy Bypass -File diagnostico_bridge.ps1
# Todo lo que muestra se guarda en diagnosticos\diagnostico_<fecha>.txt junto con la captura de
# tramas de la API, para revisarlo despues desde una red con internet.
$ErrorActionPreference = "SilentlyContinue"
Set-Location $PSScriptRoot

$carpeta = Join-Path $PSScriptRoot "diagnosticos"
New-Item -ItemType Directory -Force $carpeta | Out-Null
$fecha = Get-Date -Format "yyyyMMdd_HHmmss"
Start-Transcript -Path (Join-Path $carpeta "diagnostico_$fecha.txt") | Out-Null

function Probar($ip, $puerto) {
  $c = New-Object System.Net.Sockets.TcpClient
  $ok = $c.ConnectAsync($ip, $puerto).Wait(3000) -and $c.Connected
  $c.Close()
  return $ok
}
function Texto($ok) { if ($ok) { "responde" } else { "NO responde" } }

Write-Host "`n=== 1. IPs de esta PC y tipo de red ===" -ForegroundColor Cyan
$ips = Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike "127.*" -and $_.IPAddress -notlike "169.254*" -and $_.InterfaceAlias -notlike "vEthernet*" }
$ips | ForEach-Object {
  $perfil = (Get-NetConnectionProfile -InterfaceIndex $_.InterfaceIndex).NetworkCategory
  "{0,-16} {1}  (red {2})" -f $_.IPAddress, $_.InterfaceAlias, $perfil
}

Write-Host "`n=== 2. Docker y la API ===" -ForegroundColor Cyan
$contenedor = docker ps --filter "name=operaciones-api" --format "{{.Names}}  {{.Status}}  {{.Ports}}"
$dockerOk = $? -and $contenedor
if ($dockerOk) { $contenedor } else { "Docker Desktop NO esta corriendo o la API no esta levantada" }
$apiOk = $false
try { $apiOk = (Invoke-WebRequest -UseBasicParsing -TimeoutSec 5 https://localhost:3001/health).StatusCode -eq 200 } catch {}
"API /health: " + $(if ($apiOk) { "200" } else { "NO responde" })

Write-Host "`n=== 3. Puerto 5910 en esta PC (por si el Bridge apunta aqui) ===" -ForegroundColor Cyan
$ips | ForEach-Object { "5910 por {0}: {1}" -f $_.IPAddress, (Texto (Probar $_.IPAddress 5910)) }
Get-NetFirewallProfile | ForEach-Object { "Firewall {0}: {1}" -f $_.Name, $(if ($_.Enabled) { "activo" } else { "apagado" }) }
$regla = Get-NetFirewallRule -DisplayName "Bridge SEDAM 5910"
if ($regla) { "Regla 'Bridge SEDAM 5910': habilitada=$($regla.Enabled) perfil=$($regla.Profile)" } else { "Regla 'Bridge SEDAM 5910': NO existe" }

Write-Host "`n=== 4. Mensajes de SEDAM en la API (ultimas 2 h) ===" -ForegroundColor Cyan
$logs = docker compose --project-directory ..\docker --env-file ..\docker\.env.docker -f ..\docker\compose.yaml logs --since 2h api 2>&1 | Select-String "BRIDGE|client socket tcp|Socket Server|CHAT SEDAM" | ForEach-Object { $_.Line }
$logs | Select-Object -Last 20

Write-Host "`n=== 5. Captura de tramas ===" -ForegroundColor Cyan
$captura = Join-Path $carpeta "captura_$fecha.log"
docker cp operaciones-api-1:/app/api/storage/sedam/captura.log $captura 2>&1 | Out-Null
if (Test-Path $captura) {
  $lineas = (Get-Content $captura | Measure-Object -Line).Lines
  "Copiada a $captura ($lineas lineas). Ultimas:"
  Get-Content $captura -Encoding UTF8 -Tail 8 | ForEach-Object { if ($_.Length -gt 160) { $_.Substring(0, 160) + "..." } else { $_ } }
} else { "Todavia no ha llegado nada de SEDAM (no hay captura)." }

Write-Host "`n=== RESULTADO ===" -ForegroundColor Yellow
$puertoOk = $ips | Where-Object { Probar $_.IPAddress 5910 }
if (-not $dockerOk -or -not $apiOk) {
  "Abre Docker Desktop y espera a que la API arranque (o, en la carpeta docker: docker compose --env-file .env.docker up -d). NO uses --build sin internet."
} elseif (-not $puertoOk) {
  "El puerto 5910 no responde en esta PC. Revisa la regla de firewall 'Bridge SEDAM 5910' y que la API este levantada."
} elseif ($logs -match "New client socket tcp") {
  "TODO BIEN: el Bridge SEDAM se conecto a la API. Si el panel no muestra unidades, puede que nadie este transmitiendo."
} else {
  "La API escucha en 5910 pero ningun Bridge se ha conectado: configura el cliente Bridge SEDAM con la IP de esta PC y el puerto 5910."
}

Stop-Transcript | Out-Null
"`nGuardado en $carpeta"
