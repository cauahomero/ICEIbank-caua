# Sobe o ambiente do ICEIBank (Sprint 4): as 3 agencias e o monitor de alertas em containers
# (docker compose), o RabbitMQ se necessario e o frontend. Abre uma janela com os logs de cada
# agencia, para dar para acompanhar (e derrubar uma agencia).
#
# Exemplos:
#   .\iniciar.cmd                     sobe tudo (recompila a imagem se o codigo mudou)
#   .\iniciar.cmd -Agencias 1         sobe so a agencia 1 (ex.: depois de derruba-la no teste de resiliencia)
#   .\iniciar.cmd -CdbSegundos 20     CDB rende a cada 20s em vez de 5 min
#   .\iniciar.cmd -SemJanelas         nao abre as janelas de log
#
# Broker na nuvem (CloudAMQP): coloque a URL amqps://... na primeira linha de iceibank\rabbitmq.local
# (arquivo ignorado pelo git) ou defina $env:RABBITMQ_URL. Sem nenhum dos dois, usa o RabbitMQ do Docker.
# O segredo das rotas internas fica em iceibank\.env (criado na primeira execucao, fora do git).
param(
    [int[]]$Agencias = @(0, 1, 2),
    [int]$CdbSegundos = 0,
    [switch]$SemFrontend,
    [switch]$SemMonitor,
    [switch]$SemJanelas
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$pastaFrontend = Join-Path $raiz 'frontend'
$PORTA_BASE = 4006
$somenteAlgumas = $PSBoundParameters.ContainsKey('Agencias')

function Passo($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }

# Testa IPv4 e IPv6: o Vite (Node) costuma escutar so em ::1
function PortaAberta($porta) {
    foreach ($endereco in '127.0.0.1', '::1') {
        $ip = [System.Net.IPAddress]::Parse($endereco)
        $cliente = New-Object System.Net.Sockets.TcpClient($ip.AddressFamily)
        try { $cliente.Connect($ip, $porta); return $true } catch { } finally { $cliente.Close() }
    }
    return $false
}

function EsperarPorta($porta, $segundos, $nome) {
    for ($i = 0; $i -lt $segundos; $i++) {
        if (PortaAberta $porta) { return }
        Start-Sleep -Seconds 1
    }
    throw "$nome nao respondeu na porta $porta depois de $segundos s."
}

function NovaJanela($titulo, $pasta, $comando) {
    $script = "`$host.UI.RawUI.WindowTitle = '$titulo'; chcp 65001 > `$null; [Console]::OutputEncoding = [Text.Encoding]::UTF8; $comando"
    Start-Process powershell -WorkingDirectory $pasta -ArgumentList '-NoExit', '-NoProfile', '-Command', $script | Out-Null
}

$docker = Get-Command docker -ErrorAction SilentlyContinue
$dockerExe = if ($docker) { $docker.Source } else { 'C:\Program Files\Docker\Docker\resources\bin\docker.exe' }
if (-not (Test-Path $dockerExe)) { throw "Docker nao encontrado. Instale e abra o Docker Desktop." }
function Compose { & $dockerExe compose -f (Join-Path $raiz 'docker-compose.yml') @args }

# 1. Segredo das rotas internas: gera um aleatorio na primeira vez
$arquivoEnv = Join-Path $raiz '.env'
if (-not (Test-Path $arquivoEnv)) {
    $token = -join ((1..48) | ForEach-Object { '{0:x}' -f (Get-Random -Maximum 16) })
    Set-Content -Path $arquivoEnv -Encoding ascii -Value "# Segredos locais: NAO versionar (esta no .gitignore)", "TOKEN_INTERNO=$token"
    Passo "Criei o .env com um TOKEN_INTERNO aleatorio"
}

# 2. Broker: sem RABBITMQ_URL no terminal, usa a URL do arquivo rabbitmq.local (fora do git).
#    Uma URL de localhost nao serve de dentro do container: nesse caso usa o servico rabbitmq do compose.
$arquivoUrl = Join-Path $raiz 'rabbitmq.local'
if (-not $env:RABBITMQ_URL -and (Test-Path $arquivoUrl)) {
    $env:RABBITMQ_URL = (Get-Content $arquivoUrl -TotalCount 1).Trim()
}
if ($env:RABBITMQ_URL -match 'localhost|127\.0\.0\.1') { Remove-Item Env:RABBITMQ_URL }
if ($env:RABBITMQ_URL) {
    # Mostra so o host, sem usuario e senha
    Passo "Usando o broker de RABBITMQ_URL: $(([Uri]$env:RABBITMQ_URL).Host)"
} else {
    Passo "Subindo o RabbitMQ no Docker"
    Compose up -d rabbitmq
    if ($LASTEXITCODE -ne 0) { throw "docker compose falhou. O Docker Desktop esta aberto (Engine running)?" }
    EsperarPorta 5672 60 'RabbitMQ'
    Write-Host "RabbitMQ no ar. Painel: http://localhost:15672 (iceibank / iceibank)"
}

# 3. Agencias (e monitor) em containers. --build recompila a imagem; sem mudancas, usa o cache
if ($CdbSegundos -gt 0) { $env:CDB_INTERVALO_MS = $CdbSegundos * 1000 }
$servicos = @($Agencias | ForEach-Object { "agencia-$_" })
if (-not $SemMonitor -and -not $somenteAlgumas) { $servicos += 'monitor-alertas' }
Passo "Subindo $($servicos -join ', ')"
$semDependencias = if ($env:RABBITMQ_URL) { @('--no-deps') } else { @() }
Compose up -d --build @semDependencias @servicos
if ($LASTEXITCODE -ne 0) { throw "docker compose up falhou." }

if (-not $SemJanelas) {
    foreach ($s in $servicos) {
        NovaJanela "Logs: $s" $raiz "docker compose logs -f --tail 30 $s"
    }
}

# 4. Frontend - so na subida completa e se ainda nao estiver rodando
if (-not $SemFrontend -and -not $somenteAlgumas) {
    if (PortaAberta 5173) {
        Passo "Frontend ja esta rodando em http://localhost:5173"
    } else {
        Passo "Subindo o frontend"
        if (-not (Test-Path (Join-Path $pastaFrontend 'node_modules'))) {
            Push-Location $pastaFrontend
            try { npm install } finally { Pop-Location }
        }
        NovaJanela "Frontend (5173)" $pastaFrontend "npm run dev"
    }
}

Passo "Esperando as agencias responderem"
foreach ($id in $Agencias) {
    EsperarPorta ($PORTA_BASE + $id) 90 "Agencia $id"
    Write-Host "Agencia $id pronta em http://localhost:$($PORTA_BASE + $id)"
}

if (-not $SemFrontend -and -not $somenteAlgumas) {
    EsperarPorta 5173 60 'Frontend'
    Start-Process 'http://localhost:5173'
}

Compose ps
Write-Host "`nTudo pronto. Login: operador / senha123. Para encerrar: .\parar.cmd" -ForegroundColor Green
