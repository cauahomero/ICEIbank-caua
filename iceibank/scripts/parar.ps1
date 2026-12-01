# Encerra o ambiente do ICEIBank. Os containers param, mas os volumes (estado e logs) continuam.
#   .\parar.cmd                 para agencias, monitor e frontend (o RabbitMQ continua, com as filas)
#   .\parar.cmd -Agencias 1     derruba so a agencia 1 (teste de resiliencia)
#   .\parar.cmd -Broker         tambem para o container do RabbitMQ
param(
    [int[]]$Agencias = @(0, 1, 2),
    [switch]$Broker
)

$raiz = Split-Path -Parent $PSScriptRoot
$somenteAlgumas = $PSBoundParameters.ContainsKey('Agencias')

$docker = Get-Command docker -ErrorAction SilentlyContinue
$dockerExe = if ($docker) { $docker.Source } else { 'C:\Program Files\Docker\Docker\resources\bin\docker.exe' }
function Compose { & $dockerExe compose -f (Join-Path $raiz 'docker-compose.yml') @args }

$servicos = @($Agencias | ForEach-Object { "agencia-$_" })
if (-not $somenteAlgumas) { $servicos += 'monitor-alertas' }
if ($Broker) { $servicos += 'rabbitmq' }
Compose stop @servicos

if (-not $somenteAlgumas) {
    $conexoes = Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conexoes) { Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue }
    if ($conexoes) { Write-Host "Frontend encerrado." }
}
