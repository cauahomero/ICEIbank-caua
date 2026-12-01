# Copia os logs de eventos dos volumes das agencias (containers) para agencia-java\data,
# onde o MesclarLogs e o HistoricoLideranca leem. Funciona com o container parado.
# Usado pelo mesclar-logs.cmd e pelo historico-lideranca.cmd.

$raiz = Split-Path -Parent $PSScriptRoot
$pastaDados = Join-Path $raiz 'agencia-java\data'
New-Item -ItemType Directory -Force -Path $pastaDados | Out-Null

$docker = Get-Command docker -ErrorAction SilentlyContinue
$dockerExe = if ($docker) { $docker.Source } else { 'C:\Program Files\Docker\Docker\resources\bin\docker.exe' }

foreach ($id in 0..2) {
    $arquivo = "eventos-agencia-$id.jsonl"
    & $dockerExe compose -f (Join-Path $raiz 'docker-compose.yml') cp "agencia-${id}:/dados/$arquivo" (Join-Path $pastaDados $arquivo) 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) { Write-Host "Agencia ${id}: sem container ou sem log; usando a copia local, se houver." -ForegroundColor DarkGray }
}
