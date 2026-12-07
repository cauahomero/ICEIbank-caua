param([switch]$SemRecriarAgencias)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
function Passo($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }
function Compose { $ErrorActionPreference = 'Continue'; & docker compose -f (Join-Path $raiz 'docker-compose.yml') @args }

$arquivoEnv = Join-Path $raiz '.env'
$linhas = if (Test-Path $arquivoEnv) { Get-Content $arquivoEnv } else { @() }
function ValorEnv($nome) {
    $linha = $linhas | Where-Object { $_ -match "^$nome=" } | Select-Object -First 1
    if ($linha) { ($linha -split '=', 2)[1].Trim() } else { '' }
}
if (-not (ValorEnv 'LOCALSTACK_AUTH_TOKEN')) {
    throw "Falta LOCALSTACK_AUTH_TOKEN no .env (veja .env.example). Pegue o token no painel da sua conta do LocalStack."
}
if (-not (ValorEnv 'SNS_TOPIC_ARN')) {
    Write-Host "Aviso: SNS_TOPIC_ARN nao esta no .env; as agencias nao vao publicar as decisoes." -ForegroundColor Yellow
}

Passo "Empacotando as funcoes Lambda"
$build = Join-Path $raiz 'serverless\build'
New-Item -ItemType Directory -Force -Path $build | Out-Null
foreach ($funcao in 'gerar-comprovante', 'consultar-comprovante') {
    Compress-Archive -Path (Join-Path $raiz "serverless\$funcao\index.mjs") -DestinationPath (Join-Path $build "$funcao.zip") -Force
    Write-Host "serverless\build\$funcao.zip"
}

Passo "Subindo o LocalStack"
Compose --profile nuvem up -d localstack
if ($LASTEXITCODE -ne 0) { throw "docker compose falhou ao subir o LocalStack." }
$saude = $null
for ($i = 0; $i -lt 90 -and -not $saude; $i++) {
    try { $saude = Invoke-RestMethod -Uri 'http://localhost:4566/_localstack/health' -TimeoutSec 2 } catch { Start-Sleep -Seconds 2 }
}
if (-not $saude) { throw "O LocalStack nao respondeu em http://localhost:4566. Veja: docker compose logs localstack" }
Write-Host "LocalStack $($saude.version) ($($saude.edition))"

$ErrorActionPreference = 'Continue'
Compose exec -T localstack awslocal lambda get-function --function-name gerar-comprovante 2>&1 | Out-Null
$jaExiste = $LASTEXITCODE -eq 0
$ErrorActionPreference = 'Stop'
if ($jaExiste) {
    Passo "Os recursos ja existem neste LocalStack"
} else {
    Passo "Criando os recursos (init.sh)"
    Compose exec -T localstack sh /scripts/init.sh
    if ($LASTEXITCODE -ne 0) { throw "O init.sh falhou." }
}

if (-not $SemRecriarAgencias) {
    Passo "Recriando as agencias para lerem o SNS_TOPIC_ARN"
    $arquivoUrl = Join-Path $raiz 'rabbitmq.local'
    if (-not $env:RABBITMQ_URL -and (Test-Path $arquivoUrl)) { $env:RABBITMQ_URL = (Get-Content $arquivoUrl -TotalCount 1).Trim() }
    $semDependencias = @(if ($env:RABBITMQ_URL) { '--no-deps' })
    Compose up -d --build @semDependencias agencia-0 agencia-1 agencia-2
}

Write-Host "`nNuvem local pronta. Comprovantes: http://localhost:4566/restapis/iceibank/dev/_user_request_/comprovantes/<txId>" -ForegroundColor Green
