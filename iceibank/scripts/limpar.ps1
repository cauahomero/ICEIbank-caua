# Comeca uma rodada de experimentos do zero: remove os containers das agencias e os volumes
# delas (estado: contas, reservas e transacoes; e os logs de eventos), alem das copias locais
# dos logs em agencia-java\data.
#   .\limpar.cmd
#
# Atencao: as contas criadas somem. Os vetores das agencias recomecam em [0,0,0] na proxima subida.

$raiz = Split-Path -Parent $PSScriptRoot
$pastaDados = Join-Path $raiz 'agencia-java\data'

$docker = Get-Command docker -ErrorAction SilentlyContinue
$dockerExe = if ($docker) { $docker.Source } else { 'C:\Program Files\Docker\Docker\resources\bin\docker.exe' }
function Compose { & $dockerExe compose -f (Join-Path $raiz 'docker-compose.yml') @args }

Compose rm --stop --force agencia-0 agencia-1 agencia-2
foreach ($id in 0..2) {
    & $dockerExe volume rm "iceibank_dados-$id" 2>$null | Out-Null
}
Write-Host "Containers e volumes das agencias removidos." -ForegroundColor Green

$arquivos = Get-ChildItem (Join-Path $pastaDados '*') -Include '*.jsonl', '*.json' -ErrorAction SilentlyContinue
if ($arquivos) {
    $arquivos | Remove-Item
    Write-Host "Copias locais apagadas: $($arquivos.Name -join ', ')" -ForegroundColor Green
}
