param([int[]]$Agencias = @(0, 1, 2))

$total = 0.0
$reservadoTotal = 0.0
$linhas = foreach ($i in $Agencias) {
    $json = docker run --rm -v "iceibank_dados-${i}:/d" --entrypoint cat iceibank-agencia "/d/estado-agencia-$i.json"
    $estado = ($json -join "`n") | ConvertFrom-Json
    $saldo = ($estado.contas | Measure-Object -Property saldo -Sum).Sum
    $reservado = ($estado.contas | Measure-Object -Property reservado -Sum).Sum
    $emDuvida = @($estado.participacoes.PSObject.Properties | Where-Object { $_.Value.estado -eq 'PREPARADO' }).Count
    $abertas = @($estado.coordenacoes.PSObject.Properties | Where-Object { $_.Value.estado -ne 'CONCLUIDA' }).Count
    $total += $saldo
    $reservadoTotal += $reservado
    [pscustomobject]@{
        Agencia      = $i
        Contas       = @($estado.contas).Count
        SomaSaldos   = [math]::Round($saldo, 2)
        Reservado    = [math]::Round($reservado, 2)
        EmDuvida     = $emDuvida
        CoordAbertas = $abertas
    }
}
$linhas | Format-Table -AutoSize | Out-String | Write-Host
Write-Host ("Soma dos saldos: {0:N2}   Reservado: {1:N2}" -f $total, $reservadoTotal) -ForegroundColor Cyan
