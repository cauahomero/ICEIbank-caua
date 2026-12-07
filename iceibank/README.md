# ICEIBank

## Rendimento CDB

Enquanto a agência está no ar, as contas rendem como um CDB: a cada **30 minutos**, cada conta com saldo positivo recebe **0,1% do saldo atual**. Como o rendimento entra no saldo, o próximo é calculado sobre um valor maior (juros compostos).

- **Cálculo:** `rendimento = saldo atual × 0,001`, arredondado para centavos. Saldos abaixo de R$ 5 não chegam a render 1 centavo e ficam de fora.
- **Exemplo:** uma conta com R$ 1.000,00 recebe R$ 1,00 e vai para R$ 1.001,00; meia hora depois recebe R$ 1,00 de novo (0,1% de 1.001,00 = 1,001) e vai para R$ 1.002,00.
- **Saldo considerado:** o saldo total, inclusive o valor reservado por uma transferência 2PC em andamento.
- **Quem paga:** cada agência rende só as contas que estão sob a responsabilidade dela (`id % 3`), e só enquanto está no ar. Uma agência parada não rende nada no período, e o intervalo recomeça quando ela sobe.
- **Onde aparece:** cada rendimento é um evento `RENDIMENTO_CDB` no log da agência, com o valor, a taxa e o novo saldo, e aparece no extrato do app e do front como "Rendimento CDB (0.10%)".
- **Código:** `agencia-java/src/main/java/com/iceibank/agencia/cdb/RendimentoCdb.java`.

### Configuração

| O quê | Onde | Padrão |
|---|---|---|
| Taxa por intervalo | `cdb.taxa` em `agencia-java/src/main/resources/application.properties` | `0.001` (0,1%) |
| Intervalo | `cdb.intervalo-ms` no mesmo arquivo; no Docker, a variável `CDB_INTERVALO_MS` | `1800000` (30 min) |

Para mudar o intervalo sem recompilar:

```powershell
.\iniciar.cmd -CdbSegundos 20
```

Nos testes de falha do 2PC (Sprint 4, Parte D), o rendimento muda a soma dos saldos e atrapalha a conferência do invariante. Para desligá-lo na prática, suba as agências com um intervalo de um dia:

```powershell
$env:CDB_INTERVALO_MS = "86400000"; docker compose up -d --no-deps agencia-0 agencia-1 agencia-2
```

## Uso de IA

O desenvolvimento contou com o apoio do Claude Code (Anthropic) em regime de co-work: implementação, depuração, scripts de teste e revisão das respostas. Os detalhes de cada sprint estão no fim de cada seção do `RESPOSTAS.md`.
