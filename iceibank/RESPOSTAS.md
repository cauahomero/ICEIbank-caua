# Sprint 1

## 6.4 Perguntas

1. Porque adotando somente o time stamp recebido ele poderia "voltar no tempo" ou simplesmente perder a consistencia do seu atual.
2. Porque garante a ordem causal: se um evento causou outro, seu timestamp deve ser menor. Só copiar o timestamp recebido faria o relógio "andar para trás" quando o contador local já estivesse mais adiantado, quebrando a ordenação com os eventos locais anteriores. O max preserva o progresso local (ou adota o do remetente, se maior) e o +1 garante que o recebimento é sempre posterior ao envio.

## 8.3 Perguntas

1. Porque aoEnviar()/aoReceber() servem para sincronizar relógios entre processos diferentes durante uma troca de mensagem. Na transferência local, débito e crédito ocorrem no mesmo processo, então basta eventoLocal() duas vezes. Já na transferência entre agências, o crédito é feito via chamada HTTP a outro processo — uma mensagem real —, então precisa de aoEnviar() na origem e aoReceber() no destino para preservar a causalidade entre os dois relógios.
2. Não é revertido. Isso significa que o sistema fica inconsistente: o dinheiro "some" temporariamente, quebrando a atomicidade que uma transferência bancária deveria garantir.
3. Formas de resolver:
   - 2PC: só debitar de fato após o destino confirmar que pode receber.
   - Saga compensatória: se falhar o crédito remoto, credita de volta o valor na origem

## 10.2 Perguntas

1. São concorrentes, não tem relação causal. Se A influenciou B então l(A) < l(B), então eles nunca podem ter relação casual

## 10.3 Perguntas

1. A regra só vale em um sentido. Se A causou B, então L(A) < L(B). No outro sentido um relógio pode estar mais adiantado que o outro. Lamport mostra uma ordem possivel mas não mostra quem influenciou quem.
2. Não. No passo 3 apareceram dois eventos de agências diferentes com o mesmo timestamp, e eles eram concorrentes. Só que se L(A) < L(B), isso pode significar tanto que A causou B quanto que os dois são independentes e um relógio só estava mais "adiantado", e o Lamport não consegue diferenciar esses casos porque ele é um único contador que mistura a história de todas as agências. Isso motiva o relógio vetorial.

## 11.3 Perguntas

1. Autenticação é verificar quem é o usuário. Autorização é verificar o que esse usuário pode fazer depois de identificado. Sim, um usuário autenticado consegue sacar de uma conta que não é dele. O sacar pega o id da URL e debita direto, sem comparar com o usuário do token.
2. Porque o JWT já carrega os dados dentro dele (usuário, tipo, expiração) e é assinado com a chave secreta. Para validar, o servidor só recalcula a assinatura com a chave que ele já tem e compara. Isso escala melhor do que sessão em memória: com sessão, cada servidor só conhece as sessões que ele criou, então com várias instâncias precisa de um lugar compartilhado (Redis, banco) ou de sticky session. Com JWT qualquer instância valida o token, tanto que um token gerado em uma agência funciona nas outras porque elas usam a mesma chave. A desvantagem é que não dá para invalidar um token antes de ele expirar.
3. Qualquer um com a chave consegue gerar tokens válidos, se passando por qualquer usuário ou até por uma agência (tipo "agencia"), e aí pode chamar o creditar-remoto e criar dinheiro em qualquer conta. O servidor não tem como diferenciar um token falso de um verdadeiro, e como a chave é a mesma nas 3 agências, todas ficam comprometidas. A única solução é trocar a chave, o que derruba todos os tokens. No caso da minha agencia elajá está exposta no application.properties.

## 12.3 Perguntas

1. Quando o login dá certo, o token que a API devolve é salvo no localStorage do navegador. Todas as chamadas à API passam por uma única função, a requisitar do api.js. Antes de cada requisição ela lê o token do localStorage e, se ele existir, coloca no cabeçalho Authorization: Bearer <token>. Então as telas não precisam se preocupar com o token, a função central faz isso sozinha. Como fica no localStorage, o token continua lá mesmo se a página for recarregada, e só é apagado quando a pessoa clica em Sair ou quando a API responde 401.
2. O frontend não confere a expiração sozinho. Ele só descobre que o token expirou quando faz a próxima requisição e o backend responde 401 com "Token expirado.". Como o filtro JWT roda antes do controller, a operação nem chega a ser executada, então não tem risco de ficar pela metade. Quando chega o 401, o token é apagado e a tela volta para o login com a mensagem "Sessão encerrada: Token expirado. Faça login novamente.". Então não é um erro genérico, a pessoa sabe o motivo. O ponto ruim é que o que ela tinha digitado no formulário se perde e ela precisa refazer a operação depois de entrar de novo. Daria para melhorar avisando antes de expirar, usando o expiraEmSegundos que o login devolve, ou com refresh token.
3. MVC no frontend:
   - Model: o modelo de verdade (a Conta, o saldo, as regras) está no backend. No frontend, o que mais se aproxima do Model é o api.js, que concentra o acesso aos dados, o token e a regra id % 3. Além dele, há os estados (useState) que guardam os dados que vieram da API.
   - View: é o JSX dos componentes (Login, ConsultaSaldo, Transferencia etc.) e o App.css.
   - Controller: são as funções que tratam os eventos dentro dos componentes (entrar, consultar, transferir, operar) e o hook useOperacao, que chama a API e transforma o resultado em mensagem de sucesso ou de erro, ou manda de volta para o login no 401. O App também tem um pouco de controller, porque controla a sessão e a agência selecionada.

   A separação existe, mas está misturada: View e Controller ficam no mesmo arquivo e no mesmo componente. Para ficar mais perto do MVC, daria para tirar a lógica dos componentes para hooks próprios (ex.: useConta) e deixar os componentes só com o JSX.

## 2.1 Funcionalidade adicional

1. Histórico por conta: GET /contas/{id}/historico (com ?limite=, padrão 20) lista os últimos eventos de uma conta, do mais recente para o mais antigo: abertura, depósito, saque, transferência enviada/recebida (local ou de outra agência) e rendimento do CDB, cada um com o timestamp de Lamport e o horário. Escolhi porque, como é um banco, ver o extrato da conta é uma funcionalidade útil, e o sistema já registrava tudo no log de eventos mas não tinha como consultar isso por conta. Também aparece no frontend, no cartão "Histórico da conta".
2. CDB: enquanto a agência está no ar, a cada 5 minutos cada conta com saldo recebe 0,1% do valor que tem na conta. Fiz porque achei que seria legal ter algo rodando em tempo real, uma regra que acontece sozinha com o sistema ativo, sem ninguém chamar um endpoint. Cada rendimento é um evento local no relógio de Lamport e aparece no histórico. A taxa e o intervalo ficam no application.properties (cdb.taxa e cdb.intervalo-ms). Precisei deixar os métodos da Conta synchronized, porque agora o agendador mexe nos saldos ao mesmo tempo que as requisições.


## Recapitulação: Mensageria, Pub/Sub e Relógio Vetorial (fechamento da Sprint 1)

### 1. Arquitetura atual e divisão em agências

O sistema tem 3 agências, que são o mesmo programa Spring Boot rodando 3 vezes. O que muda é a variável `AGENCIA_ID` (0, 1 ou 2), e a porta é `4006 + id` (4006, 4007, 4008). Cada processo tem:
- as contas dele em memória (`AgenciaState`, um `ConcurrentHashMap`), que somem quando ele reinicia;
- o próprio relógio de Lamport (`RelogioLamport`);
- um log de eventos em `data/eventos-agencia-N.jsonl` (`RegistroEventos`);
- o filtro JWT, com a mesma chave nas 3 agências, então um token emitido por uma vale nas outras;
- o agendador do CDB, que rende só as contas daquela agência.

Além delas tem o frontend React, que fala com qualquer agência pelo proxy do Vite (`/agencia0`, `/agencia1`, `/agencia2`), e o `MesclarLogs`, que junta os logs das 3 e ordena por Lamport.

A conta é associada à agência pela regra `id % 3` (`AgenciasConfig.agenciaResponsavel`). A conta 3 é da agência 0, a 4 da agência 1 e a 5 da agência 2. A agência recusa criar conta que não é dela, e as outras rotas devolvem 404 se a conta não estiver nela.

- **Operações locais:** criar conta, consultar saldo, depositar, sacar, histórico, rendimento do CDB e transferência quando origem e destino são da mesma agência.
- **Dependem de outra agência:** só a transferência em que o destino é de outra agência. A origem sempre tem que ser da agência que recebeu a requisição, que debita localmente e pede o crédito para a agência do destino.

```mermaid
flowchart LR
    F[Frontend React] -->|REST + JWT| A0[Agência 0 :4006<br/>contas id%3=0]
    F -->|REST + JWT| A1[Agência 1 :4007<br/>contas id%3=1]
    F -->|REST + JWT| A2[Agência 2 :4008<br/>contas id%3=2]
    A0 <-->|POST /creditar-remoto| A1
    A1 <-->|POST /creditar-remoto| A2
    A0 <-->|POST /creditar-remoto| A2
```

### 2. Comunicação atual entre as agências

É comunicação **direta e síncrona por REST**. A agência de origem usa o `RestTemplate` para chamar `POST http://localhost:<porta>/contas/{id}/creditar-remoto` na agência do destino, com um token JWT de serviço (`tipo=agencia`, que vale 60s). O corpo é:

```json
{ "valor": 100.0, "timestampLamport": 7, "origemAgencia": 0 }
```

Respostas esperadas:
- **200** `{ "mensagem": "Crédito remoto aplicado.", "saldoAtual": 100.0 }`;
- **404**, se a conta não existe no destino;
- **403**, se o token não for de agência;
- **401**, se o token for inválido ou estiver expirado.

A origem fica parada esperando a resposta para só então responder ao cliente.

Problemas:
- **Destino fora do ar:** o `RestTemplate` lança `RestClientException`, a origem registra `TRANSFERENCIA_FALHOU` e responde 502, mas **o débito já foi feito e não é revertido**. O dinheiro some.
- **Destino responde erro (ex.: 404, conta não existe):** o `RestTemplate` também trata como exceção, então cai no mesmo caso e o dinheiro some do mesmo jeito.
- **Destino demora:** o `RestTemplate` foi criado sem timeout, então a thread da origem e o cliente ficam esperando indefinidamente.
- **A mensagem se perde na volta:** o destino creditou, mas a resposta não chegou (queda de rede ou timeout). A origem acha que falhou e responde 502, mas o dinheiro foi transferido. O cliente recebe a informação errada e, se tentar de novo, credita duas vezes.

Ou seja, as duas agências precisam estar no ar **ao mesmo tempo** (acoplamento temporal) e não existe nenhuma nova tentativa nem compensação.

### 3. Operações distribuídas e seus efeitos

Exemplo: transferir R$ 100 da conta 3 (agência 0) para a conta 4 (agência 1).

```mermaid
sequenceDiagram
    participant C as Frontend
    participant A0 as Agência 0
    participant A1 as Agência 1
    C->>A0: POST /transferencias {3 → 4, 100}
    A0->>A0: JwtFiltro valida token
    A0->>A0: confere conta 3 e saldo
    A0->>A0: Lamport eventoLocal, debita 100 da conta 3<br/>log TRANSFERENCIA_DEBITO
    A0->>A0: 4 % 3 = 1 → destino é a agência 1<br/>Lamport aoEnviar
    A0->>A1: POST /contas/4/creditar-remoto (token de agência)
    A1->>A1: JwtFiltro + confere tipo=agencia
    A1->>A1: Lamport aoReceber, credita 100 na conta 4<br/>log TRANSFERENCIA_CREDITO_REMOTO
    A1-->>A0: 200 Crédito remoto aplicado
    A0-->>C: 200 Transferência concluída (entre agências)
```

Dados alterados:
- saldo da conta 3 (agência 0) e saldo da conta 4 (agência 1);
- os dois logs `.jsonl`;
- os dois relógios de Lamport.

A agência 0 considera a operação concluída quando recebe o 200 da agência 1. Entre o débito e o crédito tem uma janela em que o dinheiro está "no ar": saiu de uma conta e ainda não chegou na outra. Se algo falhar nessa janela, fica inconsistente.

Os eventos distribuídos que aparecem aqui são: débito na origem, envio do pedido de crédito, crédito no destino e confirmação de volta. Um detalhe: hoje o envio (`aoEnviar`) **não é registrado no log**, só o débito e o crédito. Então nos logs não dá para ver o momento exato em que a mensagem saiu.

### 4. Eventos que precisam ser comunicados

| Evento | Dados | Produtor | Consumidores |
|---|---|---|---|
| `CreditoSolicitado` | idTransferencia, idOrigem, idDestino, valor, agenciaOrigem, relógio | agência de origem (após o débito) | agência do destino |
| `CreditoConfirmado` | idTransferencia, idDestino, valor, saldoAtual, relógio | agência do destino | agência de origem (marca como concluída), frontend/notificação, auditoria |
| `CreditoRecusado` | idTransferencia, motivo (ex.: conta não existe), relógio | agência do destino | agência de origem (faz o estorno do débito) |
| `RendimentoCdbAplicado` | idConta, valor, taxa, novoSaldo, relógio | cada agência | auditoria, histórico consolidado, notificação ao cliente |

Os dois primeiros substituem a chamada direta. O último é um evento puramente informativo: ninguém precisa responder, só quem tiver interesse escuta, e é aí que o Pub/Sub faz mais sentido.

### 5. Mensageria e comunicação indireta

Usando um broker (ex.: RabbitMQ), a transferência entre agências ficaria assim:

- **Canal:** um exchange `iceibank.transferencias` com uma fila por agência (`agencia-0`, `agencia-1`, `agencia-2`), roteadas pela chave `agencia.N`. Cada agência consome só a sua fila.
- **Produtor:** a agência de origem. Ela debita, publica `CreditoSolicitado` na fila do destino e responde ao cliente **202 (pendente)** com o `idTransferencia`, em vez de ficar esperando.
- **Consumidor:** a agência do destino, que lê a mensagem, credita e publica `CreditoConfirmado`, ou `CreditoRecusado` se a conta não existir, na fila da origem.
- **A origem consome a resposta:** se for confirmado, marca a transferência como concluída; se for recusado, faz o **estorno** (credita de volta). Para auditoria, os eventos também podem ir para um tópico `iceibank.eventos` onde qualquer um assina.

```mermaid
sequenceDiagram
    participant C as Frontend
    participant A0 as Agência 0
    participant B as Broker
    participant A1 as Agência 1
    C->>A0: POST /transferencias {3 → 4, 100}
    A0->>A0: debita conta 3
    A0->>B: CreditoSolicitado → fila agencia-1
    A0-->>C: 202 pendente (idTransferencia)
    B->>A1: entrega CreditoSolicitado
    A1->>A1: credita conta 4
    A1->>B: CreditoConfirmado → fila agencia-0
    A1-->>B: ack
    B->>A0: entrega CreditoConfirmado
    A0->>A0: marca transferência como CONCLUIDA
    C->>A0: GET /transferencias/{id} → CONCLUIDA
```

Exemplo de mensagem:

```json
{
  "idMensagem": "9b1c6e2a-3f4d-4c11-9a1e-0f7b2d5c8e10",
  "tipo": "CreditoSolicitado",
  "idTransferencia": "t-5f2a",
  "agenciaOrigem": 0,
  "agenciaDestino": 1,
  "idOrigem": 3,
  "idDestino": 4,
  "valor": 100.0,
  "vetor": [3, 0, 0],
  "horaParede": "2026-10-05T22:00:17Z"
}
```

A vantagem é que, se a agência 1 estiver fora do ar, a mensagem fica esperando na fila e é processada quando ela voltar, sem perder dinheiro.

### 6. Entrega, duplicidade e processamento de mensagens

- **Cenário de duplicidade:** brokers normalmente garantem entrega "pelo menos uma vez". Se a agência 1 credita a conta 4 e cai antes de mandar o ack, o broker entrega a mesma mensagem de novo. Hoje o `creditar-remoto` não tem nenhum identificador, então creditaria **duas vezes**. O mesmo acontece no REST atual se o cliente reenviar uma transferência que deu timeout.
- **Cenário de falha e reprocessamento:** a agência 0 debita e cai antes de publicar a mensagem, e o débito fica sem crédito. Ou a publicação dá certo, mas a agência 1 recusa (conta não existe), e a agência 0 precisa processar o `CreditoRecusado` para estornar. Se essa mensagem de recusa for processada duas vezes, o estorno também duplica.
- **Fora de ordem:** se a origem manda um crédito e depois um estorno ou cancelamento da mesma transferência e eles chegam invertidos, o destino processaria o cancelamento de algo que ainda não aconteceu.

Para processar com segurança, cada mensagem precisa de:
- **`idMensagem` / `idTransferencia` únicos (UUID):** o consumidor guarda os ids já processados e ignora repetidos, ou seja, idempotência;
- **ack só depois de processar e registrar**, para não perder mensagem;
- **relógio vetorial**, para saber a ordem causal e detectar quando algo chegou antes da causa;
- **estado da transferência** (PENDENTE, CONCLUIDA, ESTORNADA), para saber se uma resposta ainda faz sentido;
- **número de tentativas**, para mandar para uma fila de erro (DLQ) depois de N falhas.

### 7. Eventos concorrentes e ordenação causal

Cenário:
1. A agência 0 transfere R$ 100 da conta 3 para a conta 4 (agência 1). Chamamos de **evento A**.
2. A agência 1 recebe, credita, e logo depois a conta 4 transfere esses R$ 100 para a conta 5 (agência 2). Esse é o **evento B**, que é causado por A, porque só existe porque o dinheiro chegou.
3. Ao mesmo tempo, a agência 2 faz um depósito na conta 5. Esse é o **evento C**, que é concorrente com A e com B.

Um serviço de auditoria assina o tópico de eventos. Se a mensagem de B chegar antes da de A (filas diferentes, uma mais lenta), a auditoria vê a conta 4 gastando R$ 100 que ela ainda não tinha recebido. Ela poderia achar que a conta ficou negativa, ou que foi uma fraude. O mesmo vale para C: pela ordem de chegada não dá para saber se o depósito aconteceu "antes" ou "depois" da transferência, e na verdade não tem antes nem depois, porque eles são independentes.

Ou seja, existem três ordens diferentes: a **ordem local** (dentro de cada agência), a **ordem de recebimento** (como as mensagens chegaram) e a **ordem causal** (o que causou o quê). Com Lamport dá para garantir que, se A causou B, então L(A) < L(B). Mas, olhando L(B) < L(C), não dá para saber se é causal ou só um relógio mais adiantado. Por isso precisa do vetorial.

### 8. Relógio vetorial na aplicação

As 3 agências participam do vetor, então ele é `V = [ag0, ag1, ag2]`. Cada agência guarda o seu, no lugar do (ou junto com o) `RelogioLamport`. Ele é atualizado nos mesmos três momentos de hoje:
- **evento local** (depósito, saque, débito, CDB): `V[eu] += 1`;
- **envio de mensagem:** `V[eu] += 1`, e o vetor vai junto no campo `vetor` da mensagem;
- **recebimento:** `V[k] = max(V[k], Vmsg[k])` para cada k, depois `V[eu] += 1`.

Todo evento do log passa a ter o campo `vetor`.

Para comparar dois eventos X e Y:
- **X → Y (X causou Y):** todo `X[k] <= Y[k]` e pelo menos um é menor;
- **concorrentes:** nem X → Y nem Y → X.

Exemplo, partindo de tudo zerado:

| Evento | Agência | Vetor |
|---|---|---|
| D1: depósito na conta 3 | ag0 | [1,0,0] |
| D2: depósito na conta 5 | ag2 | [0,0,1] |
| T1: débito 3 → 4 e envio | ag0 | [2,0,0] → envia [3,0,0] |
| T2: crédito na conta 4 | ag1 | max([0,0,0],[3,0,0]) + 1 → [3,1,0] |

- **D1 e D2 são concorrentes:** [1,0,0] tem ag0 maior e [0,0,1] tem ag2 maior, então nenhum é ≤ ao outro.
- **T1 → T2 é causal:** [3,0,0] ≤ [3,1,0] em todas as posições, com ag1 menor. O crédito foi causado pelo envio.

Com Lamport puro, D2 teria L=1 e T2 teria L=4, e daria para achar que D2 veio "antes" de T2. O vetor mostra que eles não têm relação.

### 9. Consistência e observabilidade dos eventos

Cada evento do log precisaria ter:
- **`vetor`**: para comparar quaisquer dois eventos (antes, depois ou concorrente);
- **`idEvento`**: único, para referenciar;
- **`idMensagem` e `idTransferencia`**: para ligar o envio na origem ao recebimento no destino e à confirmação (correlação);
- **eventos de `ENVIO` e `RECEBIMENTO` explícitos**, que hoje não existem para o envio;
- `agencia`, `tipo`, `horaParede` e o Lamport, que já existem.

Com isso dá para verificar:
- **Uma mensagem foi produzida antes de outra?** Compara os vetores dos eventos de envio.
- **Dois eventos são concorrentes?** Nenhum vetor é ≤ ao outro.
- **Uma agência recebeu algo causado por outra?** Se a agência 1 tem um evento com `V[0] >= k`, então ela já "viu" o k-ésimo evento da agência 0, direta ou indiretamente.

O `MesclarLogs` evoluiria para ler os vetores e, além de ordenar, imprimir para cada par de eventos de agências diferentes se é `→` ou `||` (concorrente). Também apontaria mensagens que chegaram antes da sua causa.

### 10. Proposta de evolução para a próxima implementação

**Operação modificada:** a transferência entre agências deixa de ser uma chamada REST direta e passa a ser feita por mensagens.

**Componentes:**
- RabbitMQ, subindo com `docker compose`;
- as 3 agências, cada uma ao mesmo tempo produtora e consumidora da sua fila;
- o `RelogioVetorial`, novo, junto com o Lamport;
- o `MesclarLogs` atualizado;
- o frontend mostrando a transferência como "pendente" até a confirmação.

**Mensagens trocadas:** `CreditoSolicitado` (origem → destino), `CreditoConfirmado` e `CreditoRecusado` (destino → origem), e os eventos informativos no tópico `iceibank.eventos`.

**Metadados adicionados:** `idMensagem`, `idTransferencia`, `vetor`, `agenciaOrigem`/`agenciaDestino` e `tentativa`. O log ganha os eventos de envio e recebimento e o campo `vetor`.

**Mudanças no código:**
- `TransferenciasController` publica a mensagem e responde 202, em vez de usar o `RestTemplate`;
- um listener consome a fila da agência;
- um registro de transferências (PENDENTE, CONCLUIDA, ESTORNADA) com `GET /transferencias/{id}`;
- um conjunto de `idMensagem` já processados, para a idempotência.

**Como demonstrar que funciona:**
1. **Destino fora do ar:** desligar a agência 1, transferir de 3 para 4 e ver a transferência "pendente". Ligar a agência 1 e ver o crédito sair e a transferência virar "concluída", sem perder dinheiro, que hoje se perde.
2. **Duplicidade:** publicar a mesma mensagem duas vezes e ver que a conta 4 é creditada uma vez só e que o log mostra a duplicata ignorada.
3. **Recusa:** transferir para uma conta que não existe e ver o estorno na conta de origem e no histórico.
4. **Ordem causal:** fazer o cenário da pergunta 7 (A → B, com C concorrente) e mostrar no `MesclarLogs` que A → B e que C é concorrente com os dois, mesmo com as mensagens chegando fora de ordem.


# Sprint 2

> **Observação sobre o broker:** o plano gratuito do CloudAMQP hoje só oferece LavinMQ, que implementa o mesmo protocolo do RabbitMQ (AMQP 0-9-1: exchange topic, filas duráveis, routing keys), então o código é o mesmo e só muda a URL. Para rodar com RabbitMQ de verdade, basta não definir a URL: o iniciar.cmd sobe o RabbitMQ do docker-compose.yml (alternativa da seção 4.1 do roteiro).

## 6.4 Perguntas

1. O vetor cresce junto com o número de agências: com 10 agências cada mensagem leva 10 números em vez de 3. Para 10 isso não é problema (são poucos bytes a mais por mensagem). Vira problema quando são centenas ou milhares de processos, ou quando eles entram e saem o tempo todo, porque cada mensagem carrega um contador para cada processo e todos precisam saber quem são os outros. Aí se usam variações mais compactas do relógio vetorial.
2. V1 aconteceu antes de V2. Comparando posição a posição: 3 <= 3, 1 <= 2 e 0 <= 0, ou seja, V1 é menor ou igual em todas e menor na posição 1. Então V1 -> V2: a agência 1 já tinha visto tudo o que V1 viu e ainda fez mais um evento.
3. São concorrentes. Na posição 0, V1 é maior (3 > 1), e na posição 1, V2 é maior (1 < 3). Nenhum é menor ou igual ao outro em todas as posições, então nenhum influenciou o outro.

## 7.5 Perguntas

1. Quando a agência 1 voltou, ela se conectou na fila e recebeu na hora a mensagem que tinha ficado retida (no painel a fila-agencia-1 estava com 1 mensagem pronta enquanto ela estava fora). A mensagem foi entregue, mas a conta 4 não existia mais, porque as contas ficam em memória e sumiram quando a agência reiniciou. No log da agência 1 apareceu TRANSFERENCIA_CREDITO_RECUSADO com "Conta de destino 4 não encontrada". Então não foi a mensageria que falhou, ela fez a parte dela; o problema é que o estado da agência não é persistido. Na minha implementação a agência 1 responde CREDITO_RECUSADO para a origem, e a agência 0 estorna o valor (TRANSFERENCIA_ESTORNADA), então o dinheiro volta para a conta 3 em vez de sumir.
2. Melhorou que a mensagem não se perde mais: no Sprint 1, com a agência fora do ar, a chamada REST falhava na hora e o débito ficava "pendurado". Agora a mensagem espera na fila até a agência voltar, e as agências não precisam estar no ar ao mesmo tempo. O que continua em aberto é que "a mensagem não se perde" não quer dizer "o sistema está correto": as contas ainda somem quando a agência reinicia, e entre o débito e o crédito existe um tempo em que o dinheiro não está em nenhuma das duas contas. A confirmação com estorno que eu fiz evita perder o dinheiro nesse caso, mas o jeito certo seria persistir as contas e tratar a transferência como uma transação distribuída (2PC ou Saga, que é o Sprint 4). Também tem a duplicidade: o broker entrega "pelo menos uma vez", então eu guardo o idMensagem das mensagens já processadas para não creditar duas vezes.
3. É um problema, sim. Quem tem a URL do broker (usuário e senha) consegue publicar na exchange com a routing key agencia.1.creditar e criar dinheiro em qualquer conta, porque o consumidor confia em qualquer mensagem que chega na fila. Hoje isso é limitado porque o broker exige usuário e senha e a conexão é por TLS, e a URL fica no arquivo rabbitmq.local, que não vai para o git. Mas as três agências usam o mesmo usuário, então se a URL vazar (ou uma agência for comprometida) dá para forjar créditos. Para melhorar: um usuário por agência, com permissão só para publicar nas routing keys que ela precisa, e assinar as mensagens (por exemplo com um HMAC ou um JWT no cabeçalho) para o consumidor verificar quem mandou.

## 8.3 Perguntas

1. O vetor tem um contador para cada agência, então ele guarda quanto da história de cada uma o evento já "viu". Comparando posição a posição dá para saber se um evento viu tudo o que o outro viu (aí um causou o outro) ou se cada um viu algo que o outro não viu (aí são concorrentes). No vetor vale nos dois sentidos: V(A) < V(B) se e somente se A causou B. Com Lamport é um número só, que mistura a história de todas as agências, e só vale um sentido: se A causou B então L(A) < L(B), mas L(A) < L(B) não prova nada.
2. No meu teste o script apontou como concorrentes o CRIAR_CONTA da conta 5 na agência 2, com vetor [0,0,1], e o TRANSFERENCIA_DEBITO da agência 0, com vetor [2,0,0]. Faz sentido: a criação da conta 5 aconteceu só na agência 2 e nenhuma mensagem saiu ou chegou nela até ali (as posições 0 e 1 estão zeradas), e o débito na agência 0 também não tinha recebido nada da agência 2 (posição 2 zerada). Um não teve como influenciar o outro. Já a transferência da conta 3 para a 4 apareceu nos pares causais: o débito na agência 0 com [2,0,0] -> o crédito na agência 1 com [3,2,0], porque o crédito só aconteceu por causa da mensagem que saiu da agência 0.
3. Seria, sim: com milhões de eventos dá na ordem de 10^12 comparações. Dá para melhorar sem comparar todos com todos: os eventos de uma mesma agência já estão em ordem pelo próprio contador dela, então para cada evento dá para achar por busca binária a faixa de eventos de cada outra agência que são concorrentes com ele, em vez de testar um por um. Também dá para limitar a análise ao que interessa (só eventos da mesma conta ou da mesma transferência, ou só uma janela de tempo) e processar em paralelo ou em streaming conforme os eventos chegam, em vez de ler tudo e comparar no final.

## 2.1 Funcionalidade adicional

Alerta de saldo baixo: quando um saque ou uma transferência deixa o saldo de uma conta abaixo de um limite (alerta.saldo-baixo.limite, padrão R$ 100), a agência publica um evento na exchange iceibank.eventos com a routing key alerta.saldo-baixo.agencia.N, que é um tópico separado das transferências. A fila-alertas assina alerta.# e recebe os alertas das três agências, e o MonitorAlertas (que sobe numa janela própria pelo iniciar.cmd) consome essa fila e mostra os alertas na hora. O envio do alerta também conta como evento no relógio vetorial e fica registrado no log como ALERTA_SALDO_BAIXO. Escolhi porque mostra o lado "publish/subscribe" de verdade: a agência só publica, sem saber quem vai ouvir, e quem quiser ser avisado só assina o tópico, sem mexer nas agências. Além disso, fiz a confirmação de entrega: a agência de destino responde CREDITO_CONFIRMADO ou CREDITO_RECUSADO, e a origem marca a transferência como concluída ou estorna o débito (o frontend acompanha esse status).

## Uso de IA

Usei o Claude (Anthropic) para apoiar a implementação do frontend e algumas partes do back, para fazer os scripts e a revisão das respostas. Código funcional revisado e testado.


# Sprint 3

## 5.5 Perguntas

1. A regra de "maior ID vence" é só uma convenção. O que o algoritmo precisa é de um critério que todas as agências apliquem do mesmo jeito e que nunca dê empate, e os IDs são únicos e comparáveis. Se a regra fosse invertida (menor ID vence), a eleição mandaria a mensagem para quem tem ID menor e quem venceria seria a agência ativa de menor ID, normalmente a 0. O resultado seria diferente, mas continuaria correto: todas concordariam sobre uma única líder. O nome "Bully" (valentão) vem daí: o mais "forte" (maior ID) sempre toma a liderança, mesmo de uma líder que já estava no cargo.
2. É esperado. Na subida, as 3 agências começam eleições quase ao mesmo tempo e cada `ELEICAO_RECEBIDA` faz a agência que recebeu começar a própria eleição. No print `eleicao-inicial.png` a agência 2 registrou `TORNOU_LIDER` várias vezes (com os vetores [6,9,8], [9,9,13] e [9,9,17]), uma para cada eleição que ela começou depois de receber `ELEICAO_RECEBIDA` da 0 ou da 1. Por isso a agência 0 recebeu 4 `LIDER_ANUNCIADO` seguidos, todos com `liderId=2`. Também pode acontecer de uma agência menor se declarar líder antes de a maior estar no ar e logo depois ser "derrubada" pelo anúncio da maior. Isso não é bug, porque o algoritmo não promete uma eleição só, promete convergir: o último anúncio sempre vem da agência de maior ID ativa, e no fim as 3 respondem `liderAtual: 2` em `/bully/lider`. O custo é a quantidade de mensagens, que no Bully chega a O(n²) no pior caso.
3. Para este projeto, que roda em `localhost` numa máquina de laboratório, o risco prático é baixo. Mas o problema é real. Disparar eleições em loop por `/bully/eleicao` é só um incômodo (gera tráfego e logs). O mais grave é o `/bully/coordenador`, também sem autenticação: qualquer um pode mandar `{"liderId": 0}` e fazer uma agência acreditar numa líder falsa, que pode até estar fora do ar. Hoje a líder é só informativa, então nada quebra. No Sprint 4 ela vai coordenar o 2PC, e aí uma líder forjada poderia travar ou manipular transferências. Para resolver, as agências precisariam se autenticar entre si: um segredo compartilhado com HMAC no corpo da mensagem, um JWT de serviço ou TLS mútuo. Outra camada seria deixar as portas `/bully/*` acessíveis só na rede interna das agências.

## 6.4 Perguntas

1. Com 100 ms a queda da líder seria percebida quase na hora, mas cada agência faria 10 requisições por segundo só para perguntar "você está viva?". Com mais agências isso cresce rápido: é uma conversa de n para 1 em cima da líder, que é justamente quem mais vai trabalhar a partir do Sprint 4. Também aumentam os falsos positivos: uma pausa curta na líder (garbage collection do Java, por exemplo) já bastaria para alguém achar que ela caiu e começar uma eleição sem necessidade. Com 60 s o tráfego é desprezível, mas o sistema pode ficar até um minuto inteiro acreditando numa líder morta, e no Sprint 4 isso seria um minuto sem conseguir coordenar transferências. O intervalo é um equilíbrio entre o tempo para detectar a falha (no pior caso, intervalo + timeout) e o custo das verificações. Os 3 s do roteiro fazem sentido para uma rede local com 3 agências.
2. No meu teste, quando a agência 2 voltou ela registrou `ELEICAO_INICIADA` e `TORNOU_LIDER` em seguida, e as agências 0 e 1 passaram de `liderAtual: 1` para `liderAtual: 2`. A liderança mudou sem que nada estivesse errado com a 1. Em geral isso não é desejável, porque toda troca de líder tem custo e um momento de instabilidade. Se a troca acontecer no meio de uma operação coordenada pela líder (no Sprint 4, um 2PC que já mandou o "prepare" e ainda não mandou o "commit"), a líder antiga perde o papel com uma transação pela metade, as outras agências ficam com recursos travados esperando uma decisão e a líder nova não sabe que essa transação existe. Pior ainda se as duas agirem como líder ao mesmo tempo por alguns instantes ("split brain"). E se a agência que volta for instável, ela pode cair e voltar várias vezes, provocando uma eleição a cada vez. Por isso muitos sistemas preferem manter a líder atual enquanto ela estiver saudável: quem volta só aceita a líder que já existe, ou espera um tempo antes de tentar a liderança.
3. O sistema confundiria lentidão com queda. No heartbeat, uma líder viva mas lenta seria considerada morta: a agência registraria `LIDER_NAO_RESPONDEU`, apagaria a líder e começaria uma eleição. Na eleição, uma agência de ID maior que respondeu tarde seria tratada como fora do ar, e a agência menor se declararia líder. Logo depois a maior também anunciaria que é líder, e as agências ficariam recebendo anúncios trocados, com duas líderes por um tempo e eleições se repetindo. É o problema clássico de que, num sistema assíncrono, não dá para distinguir com certeza uma máquina lenta de uma máquina morta, e o Bully assume que o timeout é confiável. Ajudaria ter timeouts maiores e adaptativos, exigir algumas falhas seguidas antes de declarar a líder morta e, no Sprint 4, usar um número de "mandato" (época) em cada anúncio, para descartar mensagens de uma líder antiga.

## 7.3 Perguntas

> **Observação:** no Java o script virou `HistoricoLideranca.java`, executado pelo `historico-lideranca.cmd`, no mesmo esquema do `MesclarLogs`. Além das duas seções do roteiro, ele mostra uma terceira que agrupa anúncios repetidos da mesma líder, para separar uma troca de liderança de verdade da "tempestade" de anúncios.

1. Na subida das 11:31, a liderança não chegou a mudar de mãos: a única agência que se declarou líder foi a 2. Mas ela fez isso 4 vezes em menos de 1 segundo (de 11:31:31.798 a 11:31:32.627). No mesmo intervalo houve 7 `ELEICAO_INICIADA`, 4 `ELEICAO_RECEBIDA` e 8 `LIDER_ANUNCIADO`. Para chegar a uma resposta que já estava certa desde o primeiro anúncio, foram trocadas cerca de 12 mensagens HTTP: 4 de eleição e 8 de coordenador, porque cada `TORNOU_LIDER` avisa as outras duas agências. O resultado final não muda, mas o custo é real. É tráfego de rede e trabalho repetido (cada mensagem também incrementa o relógio vetorial e grava no log), e o log fica poluído com eventos repetidos. Na subida ainda há tempo perdido: quando uma agência pergunta a outra que ainda não terminou de subir, ela espera até o `TIMEOUT_MS` de 1 s antes de desistir. Com 3 agências isso não pesa, mas o Bully troca O(n²) mensagens no pior caso, então com dezenas de agências subindo juntas a tempestade cresceria rápido. Se uma operação dependesse da líder, ela teria que esperar a eleição estabilizar.

## 8.3 Perguntas

> **Observação:** o app fica em `app_mobile/` (instruções no `app_mobile/README.md`). Para o app também rodar no navegador (`flutter run -d chrome`), as agências passaram a liberar CORS para `localhost` (`config/CorsConfig.java`). O frontend web não precisava disso porque usa o proxy do Vite, e no Android CORS não existe.

1. O `MonitorLideranca` consulta a cada 3 segundos, o mesmo intervalo do heartbeat das agências. Não adianta consultar mais rápido do que as próprias agências percebem a queda: depois que a líder cai, elas levam alguns segundos para notar e reeleger, e consultar a cada 500 ms só mostraria a mesma resposta várias vezes. No teste, o painel mudou 2 segundos depois de eu derrubar a agência 2. Do lado do celular, cada consulta é uma requisição pequena (um JSON de poucos bytes), mas acordar o rádio a cada poucos segundos gasta bateria. Por isso o polling só roda com o app na tela: com o `AppLifecycleListener`, o timer para quando o app vai para segundo plano e volta (com uma consulta imediata) quando o app reabre. Também não começo uma consulta nova enquanto a anterior ainda espera timeouts, para não acumular requisições quando as agências estão fora do ar. Se a liderança mudasse raramente e a bateria importasse mais, daria para aumentar o intervalo, ou trocar o polling por push (WebSocket ou notificação), com o servidor avisando o app só quando houver troca.
2. A cada rodada o app consulta uma agência só: a última que respondeu e, se ela não responder, a próxima. Ele mostra o que essa agência acredita, junto com qual agência foi consultada e a hora. Então, se numa rodada ele perguntou à agência 0 (que ainda acha que a líder é a 2) e na rodada seguinte, depois de a 0 ter caído, perguntou à 1 (que já sabe da 1), o painel pode mostrar a 2 por mais alguns segundos e depois trocar. Também pode receber `liderAtual: null`, quando a agência esqueceu a líder antiga e está no meio da eleição, e aí o painel mostra "Eleição em andamento..." em vez de inventar uma líder. Não é um problema real para o app, porque a líder ainda é só informativa e a divergência se resolve sozinha: o Bully converge e, numa das próximas consultas (poucos segundos), todas as agências respondem a mesma líder. Seria um problema se o app usasse essa resposta para decidir para quem mandar uma operação crítica (o que pode acontecer no Sprint 4). Aí seria melhor confirmar com mais de uma agência ou deixar a própria agência redirecionar a requisição para a líder.
3. Foi reaproveitado o modelo de comunicação inteiro: a mesma API REST, os mesmos endpoints e formatos JSON, o login JWT com o token no cabeçalho `Authorization`, o tratamento de erros pela mensagem em `{"erro": ...}` com o status HTTP, o 401 levando de volta ao login com a explicação, e o acompanhamento da transferência entre agências (consultar `/transferencias/{id}` até CONCLUIDA ou ESTORNADA). A organização também é parecida: uma camada de API isolada (`api.js` / `api.dart`) e componentes de tela que só chamam essa camada. O que mudou por ser mobile:
   - **Endereço das agências:** o navegador falava com o proxy do Vite, e o app fala direto com as agências. No emulador Android, `localhost` é o próprio emulador, então o app usa `10.0.2.2`, e num celular de verdade é preciso passar o IP do PC. Também foi preciso liberar HTTP sem TLS no `AndroidManifest`.
   - **Persistência:** `shared_preferences` no lugar do `localStorage`.
   - **Ciclo de vida:** um app pode ir para segundo plano a qualquer momento, por isso o polling da liderança para e volta conforme o estado do app (no navegador eu não precisei pensar nisso).
   - **Entrada de dados:** teclado numérico e aceitar vírgula no valor ("50,25").
   - **Escolha da agência:** em vez do seletor de "agência de entrada" do web, o app calcula sozinho a agência dona da conta (`id % 3`), porque numa tela pequena é melhor esconder esse detalhe da pessoa usuária.
   - **Rede instável:** num celular a conexão cai com frequência, então o login e o painel já tentam as outras agências quando uma não responde. É isso que vai ser aprofundado na parte offline-first.

## 9.6 Perguntas

> **Observação:** no Java, o `obterVetorAtual()` entrou no `RelogioVetorial`, a comparação ficou em `relogio/CompararVetores.java` (o `comparar` do Sprint 2 devolvia 0 tanto para vetores iguais quanto para concorrentes, e aqui é preciso separar os dois casos) e o endpoint é o `POST /contas/{id}/sincronizar` do `ContasController`. Fiz duas coisas além do roteiro. A primeira foi estender o endpoint para `TRANSFERENCIA` (com `idDestino`): a checagem do vetor é a mesma, e aplicar é chamar a transferência normal. A segunda foi fazer a comparação e a operação sob o lock do relógio, para nenhum outro evento entrar entre "o vetor está igual" e "apliquei". A resposta de conflito também diz a relação encontrada (`ANTES`, `CONCORRENTES`...). Os passos da tarefa estão no `testar-sincronizacao.cmd`, que gerou o print `conflito-sincronizacao.png`.

1. Comparar só o saldo esconde o que aconteceu no meio. Um depósito de 100 seguido de um saque de 100 deixa o saldo igual, e mesmo assim a conta teve duas operações que o app nunca viu. Se o app decidiu um saque offline olhando um estado antigo, a decisão pode não fazer mais sentido, mesmo que o número final coincida. O vetor não compara o resultado, compara a história: cada evento da agência incrementa a posição dela, então qualquer evento a mais desde a leitura do app aparece, mesmo os que se cancelam. O vetor também diz que tipo de diferença é. `ANTES` quer dizer que o app está atrasado (só faltam eventos para ele), e `CONCORRENTES` quer dizer que os dois lados têm eventos que o outro não viu. O saldo não diz nada sobre causalidade. No teste, li o vetor `[12,5,18]`, fiz um depósito direto e a sincronização com o vetor antigo voltou 409 com `vetorAtual: [13,5,18]`. Logo depois, sincronizar com `[13,5,18]` funcionou.
2. O relógio vetorial do Sprint 2 foi feito para ordenar os eventos de uma agência inteira em relação às outras, não para versionar uma conta. Por isso há uma posição por agência, e ela anda a cada evento da agência, seja qual for a conta. Na prática, o vetor anda por muitos motivos que não têm nada a ver com a conta do app: operações em qualquer outra conta da mesma agência, o rendimento do CDB a cada 5 minutos, mensagens recebidas da fila de transferências, alertas de saldo e até as mensagens da eleição Bully (uma queda de líder já gera `LIDER_NAO_RESPONDEU`, `ELEICAO_INICIADA`...). O resultado são falsos conflitos: com a agência movimentada, quase toda sincronização volta 409. A simplificação existe porque o relógio já estava pronto e qualquer evento detectado é um conflito "seguro" (nunca deixa passar uma mudança real). Para ficar preciso por conta, cada conta precisaria da sua própria versão: um contador (ou um vetor) dentro da `Conta`, incrementado só pelos eventos que tocam aquela conta (depósito, saque, débito/crédito de transferência, rendimento), devolvido no `GET /contas/{id}` e comparado na sincronização. É o mesmo princípio de *optimistic locking* com número de versão ou `ETag` + `If-Match` em HTTP. Daria para ir além e olhar o tipo da operação: um depósito é comutativo (somar 50 antes ou depois de outra operação dá o mesmo saldo), então poderia ser aplicado mesmo com conflito, e só o saque precisaria revalidar o saldo.
3. Para mim o certo é perguntar à pessoa usuária, mostrando o saldo atual que veio no 409. Tentar de novo automaticamente, reenviando com o `vetorAtual` da resposta, anularia a proteção: seria o mesmo que não checar nada, porque a operação sempre acabaria aplicada às cegas, que é justamente o que o 409 quer evitar. Descartar em silêncio também é ruim. A pessoa fez a operação achando que estava tudo certo, e sumir com ela sem avisar faz o app parecer não confiável. Num banco, "meu depósito sumiu" é pior do que uma pergunta. Por isso, na Parte F o app vai marcar a operação como "em conflito", mostrar a operação pendente e o saldo atual da conta, e oferecer duas opções: aplicar mesmo assim (aí o app reenvia com o vetor novo, agora com a pessoa sabendo do estado atual) ou descartar. Se o saldo atual não cobrir um saque, a própria agência responde "Saldo insuficiente" e o app mostra isso.

## 10.3 Perguntas

> **Observação:** a parte offline fica em `app_mobile/lib/offline/`. O `ArmazenamentoLocal` guarda as contas e a fila no Hive, o `OfflineFirst` cuida da fila, da detecção de rede e da sincronização, e o `widgets/painel_pendentes.dart` mostra a fila na tela. No backend, a resposta de sucesso do `/sincronizar` passou a devolver também o `vetorAtual`. Sem isso, duas operações offline seguidas na mesma conta (feitas com o mesmo vetor) davam conflito entre si: a primeira avança o vetor e a segunda chega com o vetor antigo. Com o vetor novo na resposta, o app sabe que a única mudança foi a operação dele e passa esse vetor para as próximas da mesma conta. Os testes estão em `test/offline_test.dart`, com uma agência falsa que aplica a mesma regra de vetor do backend.

1. Escolhi o **Hive**, na versão `hive_ce`, que é a continuação mantida pela comunidade do Hive original, parado desde 2022. O motivo principal é que ele funciona igual no Android e no navegador: no celular grava arquivos na pasta do app e no Chrome usa o IndexedDB. Eu testo o app pelo Chrome, então isso pesou. O `sqflite` não roda na web, e o `Drift` roda, mas na web exige configurar o SQLite em WebAssembly e usa geração de código. O segundo motivo é o formato dos dados: são duas coleções pequenas, as contas por número e a fila em ordem de criação, que só precisam de "ler/gravar pela chave". Um banco SQL com tabelas, migrações e consultas seria mais estrutura do que o problema pede. Considerei também continuar no `shared_preferences`, que o app já usa para o token, mas ele foi feito para preferências simples, não para uma lista de registros que muda o tempo todo. Se o app crescesse (extrato com muitos lançamentos, filtros por data), eu iria para o Drift, por causa das consultas.
2. Fiz o depósito de R$ 30 na conta 3 offline (o app mostrou "PENDENTE" e o saldo provisório de R$ 580,00) e, enquanto ele estava offline, saquei R$ 200 da mesma conta direto na agência. Ao reconectar, o app sincronizou sozinho e a agência respondeu 409. A operação não sumiu e nem foi reenviada. Ela ficou na fila em vermelho, marcada como **CONFLITO**, com o texto "A conta 3 mudou na agência enquanto o app estava offline, então esta operação NÃO foi aplicada", o saldo real devolvido no 409 (R$ 350,55, já com um rendimento do CDB que também tinha acontecido nesse meio-tempo) e quanto ficaria com a operação. O título do painel muda para "Precisa da sua decisão", e há dois botões: **Descartar** ou **Aplicar mesmo assim**. A cópia local da conta também é atualizada com o saldo e o vetor reais. Cliquei em "Aplicar mesmo assim": o app reenviou com o `vetorAtual` do 409, a agência aplicou e o saldo foi para R$ 380,55. Escolhi perguntar, como adiantei na resposta 3 da 9.6, porque as outras opções são piores num banco. Tentar de novo sozinho, com o vetor novo, aplicaria a operação às cegas, que é exatamente o que o 409 existe para impedir. Descartar sem avisar faria um depósito "sumir" sem explicação. Mostrando o saldo real, a pessoa decide sabendo o que mudou: ela pode descobrir, por exemplo, que o saque que apareceu foi de outra pessoa com acesso à conta, e aí não faz sentido simplesmente reaplicar.
3. O risco é a pessoa tratar como certo um dinheiro que ainda não existe na agência. O saldo provisório pode nunca se confirmar: o saque pode ser recusado por saldo insuficiente quando chegar, a operação pode entrar em conflito, ou o celular pode quebrar antes de sincronizar. Se alguém vê "R$ 580,00" e promete um pagamento com base nisso, a decisão foi tomada em cima de um número otimista. Para um banco o saque é o caso mais grave, porque no mundo real o dinheiro sai antes da confirmação. O meu design tenta reduzir isso de algumas formas:
   - O saldo provisório nunca aparece como se fosse o saldo. A consulta offline diz "último saldo conhecido... salvo às 15:01:52" e mostra o provisório separado, com quantas operações pendentes ele inclui.
   - Cada operação pendente fica listada em amarelo, com "PENDENTE" e a hora em que foi feita, até a agência aplicar. Só aí ela vai para "Sincronizadas agora há pouco", com o saldo confirmado pela agência. Os avisos amarelos de "sem conexão" e "guardado na fila" nas telas de saldo e depósito somem sozinhos quando a fila daquela conta é sincronizada, para não sobrar na tela um saldo provisório que já virou real.
   - Enquanto estiver sem rede, a barra do app mostra um ícone e o painel diz "Sem conexão".
   - O app só aceita saque offline se o saldo provisório cobrir o valor, e só opera offline em contas que já consultou com conexão (precisa do saldo e do vetor de verdade).
   - A fila fica gravada no Hive, então fechar o app não perde nada, e quem decide no fim é sempre a agência: ela recusa com 409 se a conta mudou e com 400 se o saldo não der, e o app mostra os dois casos em vermelho.

   Mesmo assim o risco não some. Por isso, num banco de verdade, o modo offline costuma ficar restrito a consultas ou a valores pequenos.

## 2.1 Funcionalidade adicional

Fiz duas das opções do roteiro, as duas no painel de liderança do app (`lib/lideranca.dart` e `lib/widgets/painel_lider.dart`). O print é o `evidencias/sprint3/app-agencias-ativas-historico.png`.

1. **Indicador de agências ativas:** a cada 3 s o `MonitorLideranca` consulta `GET /bully/lider` nas 3 agências em paralelo (antes consultava uma só e pulava para a próxima quando ela não respondia). O painel mostra "Agências: X de 3 no ar" (verde com 3, laranja com 1 ou 2, vermelho com 0) e uma linha por agência: verde com o tempo de resposta (ex.: "no ar · 9 ms") ou vermelha com "fora do ar desde 14:39:59". A líder ganha uma estrela. Como agora o app ouve todas as agências, ele também mostra quando elas não concordam sobre a líder: a linha da agência diz "vê a agência 2 como líder" ou "em eleição", e aparece o aviso "As agências ainda não concordam sobre a líder". Isso deixa visível na tela a convergência do Bully que eu tinha descrito na resposta 2 da 8.3. As consultas são em paralelo para a rodada continuar levando no máximo o timeout de uma consulta (2 s) mesmo com agências fora do ar. Escolhi esta porque o painel só dizia quem era a líder, e na queda de uma agência não dava para ver quem ainda estava respondendo. Também vai ser útil na parte offline-first, porque é o mesmo sinal de "estou sem conexão com as agências".
2. **Histórico de líderes:** cada troca de líder vista pelo app vira uma linha no histórico (as 10 últimas, mais recente primeiro), com quando a agência foi eleita, até quando foi líder e quanto tempo ficou. A primeira líder aparece como "já era líder às ...", porque o app não sabe quando ela foi eleita, só quando a viu pela primeira vez. Respostas com `liderAtual: null` (agência no meio da eleição) não criam entrada, para o histórico mostrar só líderes de verdade. Antes o painel mostrava só a última troca. Com o histórico dá para acompanhar uma sequência inteira, por exemplo derrubar a 2 (a 1 assume) e religar a 2 (ela volta a ser líder), e ver quanto tempo cada uma ficou no cargo. O histórico fica em memória, então começa vazio quando o app é aberto. Para ver eleições de antes disso existe o `historico-lideranca.cmd`, que lê os logs das agências.

Testes: os testes de unidade do monitor (`test/widget_test.dart`) simulam as agências com um `MockClient` e cobrem agências caindo e voltando, divergência, o histórico com a sequência 2 → 1 → 2 e o caso de eleição em andamento. No Chrome, com as agências no ar: ao derrubar a 2, o painel passou para "2 de 3 no ar" e o histórico registrou "Agência 1 eleita às 14:39:17" 3 s depois. Ao religar a 2, ela voltou a ser líder às 14:39:41 e o histórico ficou com 2 trocas.


# Sprint 4

## 5.10 Perguntas

> **Observação:** o backend é em Java. O `armazenamento.js` virou o `persistencia/EstadoDuravel.java` (temporário, `FileChannel.force(true)` e `Files.move` com `ATOMIC_MOVE`), o `autenticacaoInterna.js` virou o filtro `auth/FiltroTokenInterno.java`, e a imagem usa dois estágios: Maven para compilar e `eclipse-temurin:17-jre-alpine` para rodar. A conta continua com id informado e `nomeAluno`, e as portas no PC continuam 4006 a 4008, para o front React, o app Flutter e os scripts não precisarem mudar.

1. Porque escrever direto no arquivo definitivo primeiro trunca o arquivo e depois escreve aos poucos. Uma queda no meio deixa um JSON cortado ou vazio, e na volta a agência não consegue carregar o estado: perde as contas e as promessas do 2PC. Com o temporário, a pior queda deixa um `.tmp` pela metade, que é ignorado, e o arquivo antigo continua inteiro. O `fsync` (`canal.force(true)`) garante que o conteúdo novo está no disco, e não só no cache do sistema, antes do rename. O rename é atômico: quem lê vê o arquivo antigo inteiro ou o novo inteiro, nunca um pedaço. No teste `persistencia-volume.png`, a conta continuou com o mesmo saldo depois do `docker compose restart agencia-0`.
2. Sem o volume, o estado fica no disco do próprio container, que é descartado quando o container é recriado (`docker compose down` + `up`, ou um `up` com configuração nova): as contas somem. No 2PC é pior. Um participante que votou SIM e perdeu o disco esquece a reserva e a promessa. Se a coordenadora mandar COMMIT, ele não conhece a transação (responde 409) ou aplica num saldo que já foi gasto por outra operação, e o crédito do outro lado acontece sem o débito: o dinheiro é criado. Na Parte D eu recriei as agências várias vezes com `up -d` para ligar os pontos de falha, e os saldos e as transações continuaram lá justamente por causa dos volumes.
3. Viola, sim. O relógio vetorial só funciona se a posição de cada agência nunca voltar: um evento depois da queda precisa ter um vetor maior que os de antes. Se a agência 0 registrou eventos até `[5,0,0]`, cai e volta em `[0,0,0]`, o próximo evento vira `[1,0,0]`, que parece anterior a `[5,0,0]`, mesmo tendo acontecido depois. Eu vi isso acontecer nos testes da Parte D: a agência 2 voltava com `[0, 0, 1]` depois de ter registrado `[40, 68, 83]`. Corrigi gravando o vetor no volume (`relogio-agencia-N.txt`) a cada mudança e retomando ele na subida.
4. Quem descobre o segredo (num log, no `.env`, numa agência comprometida) pode chamar qualquer rota interna de qualquer agência, inclusive `/2pc/decidir` e `/bully/coordenador`, e não dá para saber qual agência fez a chamada, porque todas usam o mesmo segredo. Ele também viaja em texto puro no HTTP, e trocar o segredo exige reiniciar todas as agências ao mesmo tempo. Seria mais robusto usar TLS mútuo (cada agência com o próprio certificado, então a identidade é por agência), deixar as portas internas só numa rede privada entre as agências, ou assinar as mensagens com HMAC e um horário, para impedir que uma mensagem capturada seja repetida.

## 6.6 Perguntas

1. Porque o SIM é uma promessa que a coordenadora usa para decidir COMMIT. Se a agência respondesse primeiro e só depois gravasse, uma queda entre as duas coisas deixaria a coordenadora achando que ela prometeu, enquanto ela voltaria sem a reserva e sem lembrar da transação. O COMMIT chegaria para algo desconhecido, ou o saldo já teria sido gasto por outra operação, e o crédito aconteceria do outro lado sem o débito. No meu código a ordem é reservar, `estado.salvar()`, registrar o `2PC_VOTO_SIM` e só então responder. O ponto de falha `participante-apos-votar` fica exatamente entre gravar e responder, e no cenário 2 da Parte D a agência voltou com a participação `PREPARADO` e a reserva.
2. Ser idempotente é receber a mesma mensagem uma ou várias vezes e ter o mesmo efeito de receber uma vez. É obrigatório porque a rede não garante entrega "exatamente uma vez": uma resposta perdida faz a coordenadora perguntar de novo, e a decisão é reenviada a cada 3 s até ser confirmada. Sem idempotência, um COMMIT repetido debitaria duas vezes e um preparar repetido reservaria em dobro. No teste, preparar 100 duas vezes deu SIM, SIM e reservado 100 (não 200), e COMMIT duas vezes tirou 100 do saldo uma vez só. A chave da participação é `txId:tipo`, para débito e crédito na mesma agência (contas 0 e 3) não serem confundidos com repetição.
3. Porque depois do SIM ela não sabe o que a coordenadora decidiu. Se todas votaram SIM, a coordenadora pode já ter decidido COMMIT e a outra agência já ter creditado. Se esta abortasse sozinha por timeout, liberaria a reserva e o dinheiro ficaria nas duas contas. Por isso, em dúvida, ela só pergunta (`/2pc/status` a cada 3 s) e registra `2PC_BLOQUEADA_AGUARDANDO_COORDENADOR` enquanto ninguém responde. É o bloqueio do 2PC, que eu provoquei de propósito no cenário 5.
4. Porque a decisão ainda pode ser ABORT, e aí basta destravar o valor, sem precisar devolver um dinheiro que já saiu. E porque, sem nada travado, duas transferências ao mesmo tempo da mesma conta poderiam votar SIM vendo o mesmo saldo (saldo 1000, duas de 800): as duas receberiam COMMIT e a conta ficaria negativa. Com a reserva, a segunda vê disponível 200 e vota NÃO. No teste, com saldo 850 e 800 reservados, um saque de 500 voltou 422 com `disponivel: 50`.

## 7.4 Perguntas

1. Porque, depois que algum participante aplica um COMMIT, a coordenadora não pode mais esquecer essa decisão. Na ordem contrária, se ela avisasse COMMIT a um participante e caísse antes de gravar, ao voltar acharia a transação em PREPARANDO e presumiria ABORT: um lado teria aplicado o COMMIT e o outro receberia ABORT. Gravando antes, quem volta sabe exatamente o que decidiu e só reentrega. O cenário 4 da Parte D mostra isso: a líder caiu logo depois de gravar o COMMIT, voltou e a transferência se completou.
2. Uma coordenação em PREPARANDO nunca teve decisão, então nenhum participante pode ter recebido COMMIT nem aplicado nada, e abortar só libera reservas. Presumir COMMIT seria perigoso: algum participante pode ter votado NÃO, ou nem ter recebido o preparar, e aplicar o crédito sem o débito correspondente criaria dinheiro. É o que o `recuperar()` faz ao subir (`2PC_ABORTO_PRESUMIDO`, visto no cenário 3), e também o que o `/2pc/status` responde para uma transação que a coordenadora não conhece.
3. Não causa problema. Os dois papéis usam estados separados no mesmo arquivo: `coordenacoes` (o que ela conduz) e `participacoes` (o que ela prometeu, com chave `txId:tipo`). A coordenadora fala com o participante local pela mesma rota HTTP que usa com os outros, então a lógica é a mesma. No teste, a transferência da conta 302 para a 300 com a líder 2 fez COMMIT normalmente. Se ela cair, perde os dois papéis juntos, mas o arquivo guarda os dois, e a recuperação de cada um funciona como se fossem agências diferentes.
4. A garantia é a atomicidade entre agências: o débito e o crédito acontecem os dois ou nenhum, mesmo com quedas no meio. No Sprint 2 a origem debitava, publicava no RabbitMQ e só depois o destino descobria se podia creditar. Com a conta 99, que não existe, era preciso um estorno assíncrono, e se a mensagem se perdesse o dinheiro sumia. Agora o destino vota NÃO na fase 1 e a origem só tinha reservado: o ABORT apenas libera a reserva (no teste, `422 "Conta 99 não encontrada na agência 0."` sem débito). O custo é a latência (duas rodadas de mensagens, e o cliente espera todas), a dependência da líder (sem líder, 503) e o bloqueio: um participante que votou SIM fica com o dinheiro reservado até a coordenadora responder, como no cenário 5.

## 8.6 Testes de falha

> **Como medi o invariante:** o `scripts/invariante.ps1` lê o arquivo de estado durável de cada agência direto do volume (funciona até com a agência parada) e mostra, por agência, a soma dos saldos, o total reservado, as participações em dúvida (`PREPARADO`) e as coordenações ainda não concluídas. Para o rendimento do CDB não mexer nos saldos durante os testes, subi as agências com `CDB_INTERVALO_MS=86400000`. A líder era a agência 2. Usei as contas 30 (Ana, agência 0) e 31 (Bruno, agência 1), sempre com R$ 10. As transferências dos cenários 1 e 2 foram pedidas direto à líder (porta 4008), e as dos cenários 3, 4 e 5 à agência 0 (porta 4006), que encaminha para a líder: assim dá para ver o que o cliente recebe quando a líder cai.
>
> Antes do cenário 1 a soma era **R$ 4.531,58**, com R$ 0 reservado, e foi exatamente essa soma no fim de cada cenário (no cenário 4 o dinheiro mudou de conta, mas a soma não mudou).

### Cenário 1: participante fora do ar na fase 1

- **O que fiz:** `docker compose stop agencia-1` e transferi da 30 para a 31.
- **Esperado:** ABORT por timeout e a reserva do débito liberada.
- **Observado:** o cliente recebeu `422` com `"Agência 1 não respondeu a tempo."`. A agência 0 tinha votado SIM e reservado os R$ 10, e liberou a reserva ao receber o ABORT:
  ```
  agencia-0 | 2PC_VOTO_SIM {txId=7a28bde1..., tipo=DEBITO, idConta=30, valor=10.0}
  agencia-2 | 2PC_VOTO_TIMEOUT {agencia=1, txId=7a28bde1...}
  agencia-2 | 2PC_DECISAO_ABORT {txId=7a28bde1...}
  agencia-0 | 2PC_ABORT_APLICADO {..., idConta=30, novoSaldo=908.84}
  ```
  A líder continuou reentregando o ABORT para a agência 1 a cada 3 s. Quando subi a agência 1 de novo, ela respondeu (o participante aceita ABORT de uma transação que não conhece) e a líder registrou `2PC_CONCLUIDA {decisao=ABORT}`.
- **Invariante:** respeitado. Soma R$ 4.531,58, nada reservado, nada em dúvida.

### Cenário 2: participante cai depois de votar (`participante-apos-votar`)

- **O que fiz:** `FALHA_2PC_0=participante-apos-votar`, recriei a agência 0 e transferi da 30 para a 31.
- **Esperado:** o coordenador não recebe o voto, conta como NÃO e decide ABORT. A agência 0 volta com a promessa gravada, pergunta ao coordenador e libera a reserva (`2PC_RESOLVIDA_POR_CONSULTA`).
- **Observado:** a primeira parte foi igual ao esperado. A agência 0 gravou o voto SIM e caiu antes de responder, a líder deu timeout e decidiu ABORT, e o cliente recebeu `422`. Mas a resolução **não veio pela consulta**, e sim pela reentrega da própria líder:
  ```
  agencia-0 | 2PC_VOTO_SIM {txId=3cf96485..., tipo=DEBITO, idConta=30, valor=10.0}
  agencia-0 | [FALHA INJETADA] participante-apos-votar: derrubando a agência 0 agora
  agencia-2 | 2PC_VOTO_TIMEOUT {agencia=0, txId=3cf96485...}
  agencia-2 | 2PC_DECISAO_ABORT {txId=3cf96485...}
  agencia-1 | 2PC_ABORT_APLICADO {..., idConta=31, novoSaldo=601.7}
  agencia-0 | Started AgenciaApplication in 3.639 seconds
  agencia-2 | 2PC_DECISAO_ENVIADA {para=0, txId=3cf96485..., decisao=ABORT}
  agencia-0 | 2PC_ABORT_APLICADO {..., idConta=30, novoSaldo=908.84}
  agencia-2 | 2PC_CONCLUIDA {decisao=ABORT, txId=3cf96485...}
  ```
  **Por que diverge do roteiro:** no meu código os dois lados tentam resolver a dúvida. O participante pergunta ao coordenador a cada 3 s (`resolverEmDuvida`), e o coordenador reentrega a cada 3 s as decisões ainda não confirmadas (`reentregarPendentes`). A agência sobe em menos de 4 s, e quem chega primeiro resolve. Aqui ganhou a reentrega. As duas formas aplicam a mesma decisão (o `decidir` só mexe em participações `PREPARADO`, então aplicar duas vezes não tem efeito), por isso o resultado é o mesmo. A consulta aparece de fato nos cenários 3, 4 e 5, quando é o coordenador que está fora e não tem como reentregar.
- **Invariante:** respeitado. Soma R$ 4.531,58 e nenhuma reserva presa.

### Cenário 3: coordenador cai antes de decidir (`coordenador-antes-de-decidir`)

- **O que fiz:** `FALHA_2PC_2=coordenador-antes-de-decidir`, recriei a agência 2 e transferi da 30 para a 31 pela agência 0.
- **Esperado:** os participantes votam SIM e ficam em dúvida. A líder volta, `recuperar()` registra `2PC_ABORTO_PRESUMIDO` e os participantes descobrem o ABORT.
- **Observado:** foi exatamente isso. O cliente recebeu `503` da agência 0. Enquanto a 2 reiniciava, as duas participantes registraram o bloqueio, e logo depois resolveram por consulta:
  ```
  agencia-0 | 2PC_VOTO_SIM {txId=89157124..., tipo=DEBITO, idConta=30, valor=10.0}
  agencia-1 | 2PC_VOTO_SIM {txId=89157124..., tipo=CREDITO, idConta=31, valor=10.0}
  agencia-2 | [FALHA INJETADA] coordenador-antes-de-decidir: derrubando a agência 2 agora
  agencia-0 | 2PC_BLOQUEADA_AGUARDANDO_COORDENADOR {txId=89157124..., coordenador=2, idConta=30}
  agencia-2 | 2PC_ABORTO_PRESUMIDO {txId=89157124...}
  agencia-0 | 2PC_RESOLVIDA_POR_CONSULTA {txId=89157124..., decisao=ABORT, coordenador=2}
  agencia-0 | 2PC_ABORT_APLICADO {..., idConta=30, novoSaldo=908.84}
  agencia-1 | 2PC_RESOLVIDA_POR_CONSULTA {txId=89157124..., decisao=ABORT, coordenador=2}
  agencia-2 | 2PC_CONCLUIDA {txId=89157124..., decisao=ABORT}
  ```
  Nos poucos segundos sem a 2, o Bully elegeu a agência 1 (`TORNOU_LIDER {idAgencia=1}`), e a 2 retomou a liderança quando voltou.
- **Invariante:** respeitado. Soma R$ 4.531,58, nada reservado.

### Cenário 4: coordenador cai depois de decidir COMMIT (`coordenador-apos-decidir`)

- **O que fiz:** `FALHA_2PC_2=coordenador-apos-decidir`, recriei a agência 2 e transferi da 30 para a 31 pela agência 0.
- **Esperado:** a decisão COMMIT já está gravada, então a líder a entrega quando volta e a transferência se completa, mesmo com o cliente recebendo erro.
- **Observado:** o cliente recebeu `503 {"erro":"Coordenador indisponível. Nada foi aplicado; tente novamente."}`, e mesmo assim a transferência aconteceu:
  ```
  agencia-2 | 2PC_DECISAO_COMMIT {txId=2b2b3fdb...}
  agencia-2 | [FALHA INJETADA] coordenador-apos-decidir: derrubando a agência 2 agora
  agencia-0 | 2PC_BLOQUEADA_AGUARDANDO_COORDENADOR {txId=2b2b3fdb..., coordenador=2, idConta=30}
  agencia-1 | 2PC_RESOLVIDA_POR_CONSULTA {txId=2b2b3fdb..., decisao=COMMIT, coordenador=2}
  agencia-1 | 2PC_COMMIT_APLICADO {..., idConta=31, novoSaldo=611.7}
  agencia-0 | 2PC_RESOLVIDA_POR_CONSULTA {txId=2b2b3fdb..., decisao=COMMIT, coordenador=2}
  agencia-0 | 2PC_COMMIT_APLICADO {..., idConta=30, novoSaldo=898.84}
  agencia-2 | 2PC_CONCLUIDA {txId=2b2b3fdb..., decisao=COMMIT}
  ```
  A conta 30 foi de 908,84 para 898,84 e a 31 de 601,70 para 611,70.
  **Defeito encontrado:** a mensagem do 503 dizia "Nada foi aplicado; tente novamente", e isso é falso aqui. Se o cliente seguisse a mensagem e tentasse de novo, transferiria R$ 20 em vez de R$ 10, porque a nova tentativa ganha outro txId.
  **Correção:** a agência que encaminha não tem como saber em que ponto a líder caiu, mas sabe se o pedido chegou a ela. Agora o `TransferenciasController` separa os dois casos. Se a conexão nem foi aberta (conexão recusada, nome não encontrado ou tempo esgotado ao conectar), nada foi aplicado e a mensagem antiga continua certa. Se a líder recebeu o pedido e parou de responder no meio, a resposta continua `503`, mas agora diz a verdade:
  ```
  HTTP 503 {"resultado":"INDETERMINADO","coordenador":2,"erro":"A agência 2 (coordenadora) parou de responder no meio da transferência. Ela pode ter sido concluída: confira o saldo e o extrato antes de tentar de novo."}
  ```
  Repeti o cenário 4 depois da correção: veio essa resposta e o COMMIT foi aplicado em seguida. Com a líder já parada antes do pedido, veio o "Nada foi aplicado", e de fato nada mudou. O app mostra o `INDETERMINADO` como aviso amarelo de "pendente", e não como erro.
- **Invariante:** respeitado. A soma continuou R$ 4.531,58 (só mudou de conta) e nada ficou reservado.

### Cenário 5: o bloqueio do 2PC

- **O que fiz:** repeti o cenário 3 (apaguei o marcador `falha-2-coordenador-antes-de-decidir.consumida`). Para a 2 não voltar sozinha, antes da transferência troquei a política de reinício do container com `docker update --restart no iceibank-agencia-2-1`. Assim ela caiu e ficou `Exited (1)`, sem depender de rodar o `docker compose stop` nos ~4 s que a agência leva para subir.
- **Esperado:** as participantes registram `2PC_BLOQUEADA_AGUARDANDO_COORDENADOR`, a conta mostra `reservado > 0` e um saque do saldo é recusado com 422. O bloqueio termina quando a líder volta.
- **Observado:**
  ```
  agencia-0 | 2PC_VOTO_SIM {txId=cd410fad..., tipo=DEBITO, idConta=30, valor=10.0}
  agencia-2 | [FALHA INJETADA] coordenador-antes-de-decidir: derrubando a agência 2 agora
  agencia-0 | 2PC_BLOQUEADA_AGUARDANDO_COORDENADOR {txId=cd410fad..., coordenador=2, idConta=30}
  agencia-1 | 2PC_BLOQUEADA_AGUARDANDO_COORDENADOR {txId=cd410fad..., coordenador=2, idConta=31}
  agencia-1 | TORNOU_LIDER {idAgencia=1}
  ```
  `GET /contas/30` → `saldo: 898.84, reservado: 10.0, disponivel: 888.84`, e o saque de R$ 898,84 voltou `422 {"erro":"Saldo insuficiente.", "reservado":10.0, "disponivel":888.84}`. O `invariante.ps1` mostrou R$ 10 reservado, uma participação em dúvida nas agências 0 e 1 e uma coordenação aberta na 2. Mesmo bloqueadas nessa transação, as agências continuaram atendendo o resto: com a agência 1 como líder interina, uma transferência de R$ 5 da 31 para a 30 fez COMMIT normalmente (coordenada pela agência 1). Quando rodei `docker compose start agencia-2`:
  ```
  agencia-2 | 2PC_ABORTO_PRESUMIDO {txId=cd410fad...}
  agencia-0 | 2PC_RESOLVIDA_POR_CONSULTA {txId=cd410fad..., decisao=ABORT, coordenador=2}
  agencia-0 | 2PC_ABORT_APLICADO {..., idConta=30, valor=10.0}
  agencia-1 | 2PC_RESOLVIDA_POR_CONSULTA {txId=cd410fad..., decisao=ABORT, coordenador=2}
  agencia-2 | 2PC_CONCLUIDA {decisao=ABORT, txId=cd410fad...}
  ```
  Depois do teste recriei a agência 2 sem a variável, o que devolveu a política `restart: on-failure`.
- **Invariante:** durante o bloqueio a soma ficou em R$ 4.531,58, mas com R$ 10 presos. Depois que a líder voltou, nada reservado e nada em dúvida.

### Outra coisa que os testes mostraram (corrigida)

O relógio vetorial não é durável. Depois de cada queda, a agência 2 voltou com o vetor zerado (`[0, 0, 1]` no `2PC_ABORTO_PRESUMIDO`), menor que o de eventos que ela mesma tinha registrado antes de cair (`[40, 68, 83]` no `2PC_DECISAO_COMMIT` do cenário 4). Os saldos e as decisões do 2PC sobrevivem à queda porque estão no `estado-agencia-N.json`, mas o vetor só existe em memória. Para o log, isso quebra a ordem causal: o `mesclar-logs` coloca eventos de depois da queda antes de eventos de antes dela.

**Correção:** o `RelogioVetorial` agora grava o vetor em `relogio-agencia-N.txt`, no volume, a cada mudança (arquivo temporário + rename atômico, como o estado). Ao subir, ele lê esse arquivo. Se o arquivo ainda não existe, como na primeira subida depois da mudança, ele retoma a partir do maior vetor encontrado no `eventos-agencia-N.jsonl`. Repetindo o cenário 4, a agência 2 caiu depois de `2PC_DECISAO_COMMIT` com `[110, 171, 133]`, voltou com `relógio vetorial retomado em [110, 171, 133]`, e o evento seguinte saiu com `[110, 171, 138]`.

## 8.7 Perguntas

1. Porque o participante não decide nada sozinho com base no próprio voto. Votar SIM é só uma promessa: "se o coordenador mandar COMMIT, eu consigo aplicar". Ele grava essa promessa e reserva o dinheiro, mas fica em dúvida até saber a decisão. Quem decide é sempre o coordenador, e ele decide uma vez só: como não recebeu o voto, contou como NÃO e gravou ABORT. A decisão gravada do coordenador é que "vence", e o voto SIM em disco só significava que o participante aceitaria qualquer uma das duas. Nenhum lado aplicou nada diferente: a agência 1 aplicou ABORT e a 0, quando voltou, também. O participante fica sabendo de duas formas: o coordenador reentrega a decisão a cada 3 s até ele confirmar, e ele mesmo pergunta em `/2pc/status/{txId}` a cada 3 s enquanto tiver uma participação `PREPARADO`. No meu teste quem chegou primeiro foi a reentrega. Inconsistência só haveria se o participante, ao voltar, decidisse sozinho (aplicasse o débito porque "votou SIM", ou soltasse a reserva sem perguntar), e é exatamente isso que o estado `PREPARADO` impede.
2. É uma falha de **disponibilidade (liveness)**. Safety é "nada de errado acontece": nenhuma agência aplicou COMMIT enquanto outra aplicava ABORT, o dinheiro não foi criado nem destruído, e a soma ficou em R$ 4.531,58 o tempo todo. O que deixou de acontecer foi o progresso: a transação ficou parada, e os R$ 10 da conta 30 ficaram indisponíveis enquanto a líder esteve fora. Isso é o protocolo escolhendo safety em vez de liveness. Para progredir, o participante teria que chutar uma decisão, e se chutasse ABORT enquanto o coordenador tinha gravado COMMIT (como no cenário 4), aí sim quebraria a safety. Como ele não tem como saber, a única opção segura é esperar. É o defeito conhecido do 2PC: ele é um protocolo **bloqueante** quando o coordenador cai depois da fase 1. O 3PC, ou o 2PC com o coordenador replicado por consenso (Paxos/Raft), existem para atacar justamente isso.
3. Do jeito que estava, não. O pior não era o erro, era a mensagem. O 503 dizia "Nada foi aplicado; tente novamente", e quem seguisse a instrução faria a transferência duas vezes, porque cada tentativa ganha outro txId. O erro em si não é o problema: numa rede sempre vai existir o caso "não sei se deu certo", e é mais honesto dizer isso do que inventar um resultado. O que a API precisa é deixar o cliente descobrir o resultado real e tentar de novo sem risco:
   - **Resposta honesta:** devolver `"resultado": "INDETERMINADO"` em vez de "nada foi aplicado". Isso eu já corrigi (ver o cenário 4).
   - **Comprovante consultável por txId:** um `GET` que diga `COMMIT`, `ABORT` ou `EM_ANDAMENTO` para aquela transação (o `/2pc/status/{txId}` já faz isso, mas é interno e exige o token das agências). É o que a Parte F vai criar.
   - **txId (ou chave de idempotência) escolhido pelo cliente:** se o app gera o identificador antes de enviar e manda o mesmo em todas as tentativas, a agência reconhece a repetição e devolve o resultado da primeira, em vez de transferir de novo. Hoje o txId é gerado pela líder, então o cliente que levou o 503 nem sabe qual é. Implementei isso depois, junto com a consulta do resultado (ver a 2.1 da Sprint 4).
   - **Extrato:** a transferência aparece no histórico das duas contas, então o app pode consultar antes de deixar a pessoa repetir.
4. Ninguém além da própria líder antiga. Cada participação guarda o `coordenador` que mandou o prepare, e o `resolverEmDuvida` pergunta sempre a ele (`/2pc/status/{txId}` na agência 2), nunca à líder atual. A líder nova (a agência 1, no cenário 5) não sabe que essas transações existem, porque as coordenações ficam só no `estado-agencia-2.json`, dentro do volume da agência 2. No meu teste foi isso: a 1 virou líder e coordenou outras transferências normalmente, mas os R$ 10 da conta 30 ficaram presos até a agência 2 voltar e rodar o `recuperar()`. Então o código cobre o caso no sentido de que **não erra** (as transações só esperam), mas não no sentido de **resolver sem a líder antiga**: se a agência 2 nunca voltasse (disco perdido, máquina trocada), a reserva ficaria presa para sempre.
   Também seria perigoso só mandar os participantes perguntarem à líder nova. Para uma transação que ela não conhece, o `statusDe` responde "ABORT (aborto presumido)". Se a líder antiga tivesse gravado COMMIT antes de cair (o cenário 4) e um participante já tivesse aplicado, o outro soltaria a reserva, e o dinheiro seria criado. Faltaria:
   - **Log de decisões replicado:** a decisão ser gravada num lugar que a nova líder consiga ler (nas outras agências, por consenso, ou num armazenamento comum), para ela assumir as coordenações abertas e reentregar as decisões.
   - **Época (mandato) da liderança:** cada transação levar o número do mandato da líder que a iniciou, para a nova líder saber que existem transações de um mandato anterior e não responder "desconhecida, então ABORT" para elas.
   - **Protocolo de terminação entre participantes:** os participantes trocarem o que sabem. Se algum já recebeu COMMIT ou ABORT, todos aplicam o mesmo. Se algum votou NÃO, dá para abortar com segurança. Só quando todos votaram SIM e ninguém sabe a decisão é que não há saída além de esperar o coordenador, que é o bloqueio do cenário 5.

## 9.2 Observabilidade das transações

> **Observação:** o `agencia/transacoes.js` é o do roteiro. Só precisei exportar o `TOKEN_INTERNO` no `agencia/src/config.js` (ele não existia lá, e sem ele todas as agências respondiam 401). O `/2pc/transacoes` da agência em Java devolve os mesmos campos que o script lê. Para não precisar colar o segredo no terminal, o `transacoes.cmd` lê o token do `.env` e roda o script.

1. Depois de uma transferência da conta 30 para a 31 pedida na agência 0 (`COMMIT`, txId `15037715`, print `transacoes-js.png`), filtrando essa transação:
   ```
   === Agência 0 (http://localhost:4006) ===
     [participante] 15037715  DEBITO conta 30 valor 10  estado=COMMITADO
   === Agência 1 (http://localhost:4007) ===
     [participante] 15037715  CREDITO conta 31 valor 10  estado=COMMITADO
   === Agência 2 (http://localhost:4008) ===
     [coordenador] 15037715  estado=CONCLUIDA  decisao=COMMIT
   ```
   A coordenadora é a agência 2, a líder do Bully, mesmo o pedido tendo entrado pela agência 0. As agências 0 e 1 aparecem só como participantes, uma com o DEBITO e a outra com o CREDITO, as duas em `COMMITADO`. Na lista completa aparecem também os outros estados: `ABORTADO` nas transferências abortadas (saldo insuficiente, conta inexistente, timeouts da Parte D) e `CONCLUIDA decisao=ABORT` na coordenadora. A agência 1 também aparece como `[coordenador]` de uma transação (`fbeba03e`): é a que ela coordenou quando foi líder interina no cenário 5.
2. Durante o bloqueio (repeti o cenário 5, txId `8c321ba7`):
   ```
   === Agência 0 (http://localhost:4006) ===
     [participante] 8c321ba7  DEBITO conta 30 valor 10  estado=PREPARADO
   === Agência 1 (http://localhost:4007) ===
     [participante] 8c321ba7  CREDITO conta 31 valor 10  estado=PREPARADO
   === Agência 2 (http://localhost:4008) ===
     fora do ar
   ```
   Os participantes ficam em `PREPARADO`: votaram SIM e esperam a decisão. A coordenadora aparece "fora do ar", porque o script pergunta pela API e ela está parada. O estado dela só dá para ver no disco, e o `scripts/invariante.ps1` mostra uma coordenação aberta na agência 2, que é a `PREPARANDO` sem decisão. Depois do `docker compose start agencia-2`, a mesma consulta mostrou os participantes em `ABORTADO` e a coordenadora em `CONCLUIDA decisao=ABORT` (aborto presumido).

## 9.3 Perguntas

1. É um problema, sim. Cada transferência deixa uma coordenação na líder e duas participações nas agências envolvidas, e tudo fica no `estado-agencia-N.json`. Como esse arquivo é regravado inteiro a cada `salvar()`, que acontece em toda operação, cada depósito fica mais lento conforme o histórico cresce, além do disco e da memória. Só com os meus testes, as três agências já somavam 16 coordenações e 31 participações. A política que eu proporia:
   - **Só apagar o que terminou.** Coordenação `CONCLUIDA`, ou seja, decidida e confirmada por todos os participantes, e participação `COMMITADO` ou `ABORTADO`. Nunca uma `PREPARANDO`, uma `DECIDIDA` ainda sem confirmação ou uma participação `PREPARADO`, porque é exatamente isso que a recuperação precisa.
   - **Esperar um tempo antes de apagar** (por exemplo, alguns dias), e não apagar logo ao concluir. O registro concluído ainda é útil para responder a reenvios atrasados e para auditoria.
   - **Mover para um arquivo de histórico** em vez de jogar fora. Num banco o registro da transação precisa existir por anos, só não precisa estar no arquivo quente que é regravado a cada operação.

   O cuidado com o aborto presumido é a ordem das coisas. Para uma transação que não conhece, o `/2pc/status` responde ABORT. Se a líder apagasse uma coordenação COMMIT enquanto algum participante ainda estivesse em `PREPARADO`, esse participante perguntaria, ouviria "desconhecida, então ABORT" e liberaria a reserva, enquanto o outro lado já tinha creditado. O dinheiro seria criado. Por isso a coordenação só pode ser esquecida depois que **todos** os participantes confirmaram a decisão (`p.confirmou` em todos, que é o que leva a `CONCLUIDA`). Do lado do participante o risco é menor: se ele apagar uma participação finalizada e receber a mesma decisão de novo, o ABORT é aceito sem efeito, e o COMMIT dá 409. Só que esse 409 faria a líder reentregar para sempre. Então o participante também deve guardar o registro por um tempo maior que o período de reentrega.
2. Quando é preciso saber o que cada agência **já tinha visto** no momento de um evento, e não só em que hora ele aconteceu. O horário de parede diz "veio depois", mas isso depende de o relógio de cada container estar acertado e não prova que um evento influenciou o outro. Dois exemplos dos meus testes:
   - **Cenário 4, de onde veio o COMMIT:** a líder registrou `2PC_DECISAO_COMMIT` com `[40, 68, 83]`, e a agência 1 aplicou o COMMIT com `2PC_RESOLVIDA_POR_CONSULTA` em `[44, 77, 80]`. Pelo horário, a aplicação veio depois da decisão, como esperado. Pelo vetor, os dois eventos são **concorrentes**: na posição da agência 2, a agência 1 está em 80, ou seja, não "viu" o evento 83 da líder. A explicação é que ela soube da decisão pela consulta ao `/2pc/status`, e essa rota não carrega o vetor (a reentrega pelo `/2pc/decidir` carrega). O vetor revelou uma ligação causal que o log não registra, e o horário de parede esconderia isso. A correção seria a resposta do `/2pc/status` também levar o `vetorEnvio`.
   - **Bloqueio, causa ou coincidência:** quando a líder cai, aparecem quase juntos o `2PC_VOTO_SIM` de uma agência, o `LIDER_NAO_RESPONDEU` de outra e os `2PC_BLOQUEADA_AGUARDANDO_COORDENADOR`. Pelo horário, a ordem entre agências diferentes depende do relógio de cada máquina. Pelo vetor dá para dizer com certeza se o bloqueio veio depois do prepare daquela transação (o vetor do bloqueio domina o do `2PC_PREPARAR_ENVIADO` da líder) e quais eventos são independentes. Isso separa o que é consequência da queda do que só aconteceu ao mesmo tempo.

   Isso só funciona com o vetor sobrevivendo às quedas. Antes da correção da Parte D, a agência 2 voltava em `[0, 0, 1]`, e todos os eventos dela depois de uma queda pareciam anteriores aos de antes.

## 2.1 Funcionalidade adicional

**Chave de idempotência na transferência e consulta do resultado.** É a resposta 3 da 8.7 colocada em prática. No cenário 4 da Parte D o cliente recebia um 503 sem saber se a transferência tinha acontecido, e tentar de novo podia transferir duas vezes, porque cada tentativa ganhava outro txId.

- **Como usar:** o cliente gera uma chave (8 a 64 caracteres: letras, números, `-` ou `_`) e manda no header `Idempotency-Key` ou no campo `chave` do corpo do `POST /transferencias`, sempre a mesma em todas as tentativas daquela transferência. Chave em formato inválido dá 400. Sem chave, tudo funciona como antes.
- **Repetição:** a chave viaja até a líder junto com o pedido e fica gravada na coordenação (`estado-agencia-N.json`), então sobrevive a uma queda. Se a mesma chave chega de novo com a mesma origem, destino e valor, a líder devolve o resultado da primeira vez com `"repetida": true` e não transfere de novo. Se chega com outros dados, devolve 409 `CONFLITO`. Se a primeira ainda está em andamento, devolve 202 `EM_ANDAMENTO`, inclusive para dois pedidos simultâneos com a mesma chave.
- **Depois de uma troca de líder:** antes de executar, a líder pergunta às outras agências (`GET /2pc/resultado/{id}`, rota interna com o token) se alguma já coordenou aquela chave. Assim, se a líder antiga tinha feito a transferência e voltou ao ar, a nova não repete.
- **Consulta:** `GET /transferencias/resultado/{txIdOuChave}` (com JWT) responde 200 com `COMMIT`, `ABORT` ou `EM_ANDAMENTO`, ou 404 se nenhuma agência no ar conhece aquele id. Quando o 503 `INDETERMINADO` acontece com chave, a resposta já traz a chave e o caminho dessa consulta.

Teste com as agências no ar (líder 2): a primeira transferência de R$ 10 da conta 30 para a 31 com a chave `teste-2028807739`, enviada à agência 0, deu COMMIT. A mesma chave enviada à agência 1 devolveu o mesmo txId com `repetida: true`, e a conta 30 só perdeu R$ 10. A mesma chave com valor 99 deu 409 `CONFLITO`, a consulta pela chave devolveu o COMMIT, um id inexistente deu 404, a chave `x` deu 400, e o invariante continuou em R$ 4.531,58.

Limitações: se a líder muda **enquanto a antiga está fora do ar**, a nova não consegue perguntar a ela, e a mesma chave pode virar uma segunda transferência. Resolver isso de vez é o mesmo problema do log de decisões replicado da resposta 4 da 8.7. E a chave guarda o resultado, seja ele qual for: se a primeira tentativa deu ABORT (por exemplo, saldo insuficiente), repetir a mesma chave devolve o mesmo ABORT. Para tentar de novo depois de depositar, o cliente usa uma chave nova.

## 10.6 Parte F: nuvem local com LocalStack

Tudo sobe com o `nuvem.cmd`. Ele empacota as duas Lambdas, sobe o LocalStack (profile `nuvem` do compose), roda o `localstack/init.sh` e recria as agências com o `SNS_TOPIC_ARN`. O token fica só no `.env`, que está no `.gitignore`. A publicação é feita em Java (`nuvem/EventosNuvem.java`, com o SDK v2 da AWS), em segundo plano e com timeout de 2 s, e a coordenadora chama logo depois de gravar a decisão.

- **COMMIT:** a transferência de R$ 5 da conta 30 para a 31 (`abd6c2c3...`) gerou `NUVEM_EVENTO_PUBLICADO` na líder (agência 2). Uns 10 s depois, o comprovante estava em `s3://iceibank-comprovantes/comprovantes/abd6c2c3-....json`, e o DynamoDB tinha 1 item. A primeira chamada demorou porque o LocalStack precisa preparar o container da Lambda.
- **ABORT:** uma transferência de R$ 999.999 deu 422 por saldo insuficiente, e o comprovante dela existe com `"resultado": "ABORT"` e `"mensagem": "Transferencia nao realizada."`.
- **`consultar-comprovante`:** feita em Node, a partir da `gerar-comprovante`. Ela lê o índice no DynamoDB e o JSON no S3 e fica exposta pelo API Gateway em `GET http://localhost:4566/restapis/iceibank/dev/_user_request_/comprovantes/{txId}`. A tag `_custom_id_` deixa o id da API fixo. Com o `txId` real ela devolveu o comprovante completo, e com `nao-existe` devolveu 404 `{"erro":"Nenhum comprovante para a transação nao-existe."}`.
- **Nuvem fora do ar:** com o `docker compose stop localstack`, a transferência `dff1b636...` concluiu com COMMIT normalmente. No log da coordenadora apareceu `NUVEM_PUBLICACAO_FALHOU {erro=ApiCallTimeoutException}`. Depois de subir o LocalStack de novo, o comprovante dessa transferência **não existe**, por dois motivos:
  1. o evento nunca chegou ao SNS e ninguém tenta publicar de novo;
  2. o LocalStack não guarda estado entre reinícios, então voltou vazio (0 funções, nenhum bucket) e precisou do `init.sh` outra vez.

  Isso é o que a pergunta 3 abaixo discute.

- **Cenários 2 e 3 da Parte D com o `SNS_TOPIC_ARN` ativo:** repeti os dois para ver se a publicação mudou alguma coisa no 2PC. Não mudou.
  - **Cenário 2 (`participante-apos-votar` na agência 0):** a sequência foi a mesma da Parte D:
    - 422 por timeout do voto e `2PC_DECISAO_ABORT`;
    - a reentrega da líder até a agência 0 voltar e aplicar o ABORT;
    - `2PC_CONCLUIDA`.

    O `NUVEM_EVENTO_PUBLICADO` apareceu logo depois da decisão, sem atrasar nada, e o comprovante `dcfae4d0...` existe com `"resultado": "ABORT"`.
  - **Cenário 3 (`coordenador-antes-de-decidir` na agência 2):** também igual:
    - 503 `INDETERMINADO` para o cliente;
    - as duas participantes em `2PC_BLOQUEADA_AGUARDANDO_COORDENADOR`;
    - a agência 1 virando líder por alguns segundos;
    - a 2 voltando com `2PC_ABORTO_PRESUMIDO`;
    - as participantes resolvendo por `2PC_RESOLVIDA_POR_CONSULTA`.

    Aqui **não houve publicação**, e a API devolve 404 para o `bc0484c3...`: a decisão saiu do `recuperar()`, que não publica na nuvem. É outro exemplo da pergunta 3 abaixo, e com o padrão outbox esse ABORT também teria comprovante.
  - **Invariante:** antes e depois dos dois cenários, a soma ficou em R$ 4.531,58, sem nada reservado nem em dúvida.

Prints em `evidencias/sprint4/`: `localstack-saude.png` (os 6 serviços `running`), `comprovante-s3-dynamo.png` (o comprovante `9be20eb3...` no S3 e no DynamoDB), `api-comprovante.png` (o mesmo comprovante pela API) e `nuvem-fora-do-ar.png` (COMMIT com o LocalStack parado e `NUVEM_PUBLICACAO_FALHOU` na líder).

## 10.7 Perguntas

1. A garantia está em dois lugares da `serverless/gerar-comprovante/index.mjs`:
   - **S3:** o objeto usa a chave `comprovantes/{txId}.json`, então gravar de novo só sobrescreve o mesmo arquivo com o mesmo conteúdo.
   - **DynamoDB:** o `PutCommand` tem `ConditionExpression: 'attribute_not_exists(txId)'` (linha 40). Na segunda vez, ele falha com `ConditionalCheckFailedException`, e a função trata esse erro como sucesso (linha 44).

   Um cenário concreto: a Lambda processa o lote, grava no S3 e no DynamoDB, mas passa do *visibility timeout* da fila. Isso é fácil no LocalStack, porque a primeira execução prepara o container. A mensagem fica visível de novo e é entregue outra vez. Também acontece se a função cai depois de gravar e antes de devolver a resposta: o SQS não sabe que deu certo e reentrega. Do nosso lado, um evento repetido também pode surgir se um dia a coordenadora republicar decisões na recuperação.
2. Se a função lança uma exceção, o SQS considera o lote inteiro como falho e devolve todas as mensagens para a fila, inclusive as que já tinham sido processadas. Elas são reprocessadas, o que só não causa estrago porque a função é idempotente. Mesmo assim é trabalho dobrado. Pior: uma mensagem "venenosa", que sempre falha (por exemplo, um JSON inválido), faria as outras 4 do lote voltarem toda vez, até todas irem juntas para a DLQ. Com `batchItemFailures` (linha 51), só o `messageId` que falhou volta para a fila. As outras são apagadas, e a ruim pode ir sozinha para a DLQ depois do número máximo de tentativas.
3. Para o dinheiro, é aceitável, porque o comprovante é só uma notificação e a fonte da verdade continua sendo o estado das agências. Para o cliente, não é: a transferência aconteceu e não tem comprovante, e foi exatamente isso que eu vi no teste com o LocalStack parado. No padrão **outbox**, o evento é gravado **na mesma escrita atômica** da decisão: uma "caixa de saída" no próprio `estado-agencia-N.json`, junto com a coordenação. Um processo separado lê a outbox, publica no SNS e só remove o evento depois do sucesso. Aqui eu faria assim:
   - **Gravar junto:** ao gravar a decisão, gravar no mesmo `salvar()` um item `{txId, evento, publicado: false}`.
   - **Publicar em segundo plano:** uma tarefa agendada, como a de reentrega que já existe a cada 3 s, tenta publicar os itens pendentes e marca `publicado: true` quando o SNS confirma.
   - **Recuperar na subida:** o `recuperar()` não precisa de nada especial, porque os pendentes continuam na outbox e são publicados quando a agência sobe.

   Isso dá entrega "pelo menos uma vez" até a nuvem. Se a agência cair depois de publicar e antes de marcar, o evento sai de novo, e é por isso que a Lambda já é idempotente. Também resolveria o caso da nuvem fora do ar: o comprovante seria gerado quando o LocalStack voltasse.
4. As agências precisam de **estado** (contas, reservas, votos e decisões em disco), de processos sempre ligados (Bully, reentrega a cada 3 s, rendimento do CDB) e de baixa latência a cada pedido. Containers são bons para isso: volume persistente, sem *cold start*, e eu controlo quando a agência sobe e cai. Em troca, pago pelas máquinas mesmo paradas e escalo "na mão". O comprovante é o oposto: sem estado, disparado por evento, com um tráfego que acompanha o das transferências. No serverless, ele escala sozinho com a fila, custa zero sem uso e não tem servidor para manter. O custo é o *cold start*, que eu vi: a primeira execução levou alguns segundos. O 2PC dentro de uma função serverless seria má ideia por três motivos:
   - **Tempo:** a função tem limite de tempo e pode ser encerrada a qualquer momento, e o coordenador precisa ficar vivo até todos confirmarem. Com um participante fora do ar, isso pode levar minutos ou horas, como no bloqueio do cenário 5.
   - **Estado:** a função não tem disco durável próprio para a decisão. Ela precisaria de um banco externo, que vira o novo ponto de bloqueio.
   - **Reentrega:** quem cuidaria da reentrega e da recuperação, que são processos contínuos? E o participante precisa manter reservas e responder a consultas, o que não combina com uma função efêmera que pode ter várias instâncias ao mesmo tempo.
5. As **permissões**. No LocalStack, criei o papel `lambda-role` sem nenhuma política, e a Lambda gravou no S3 e no DynamoDB mesmo assim, porque o IAM não é verificado por padrão. Na AWS real, a primeira execução daria `AccessDenied`, e eu precisaria dar ao papel `s3:PutObject`/`s3:GetObject`, `dynamodb:PutItem`/`GetItem` e as permissões do SQS (`ReceiveMessage`, `DeleteMessage`). A agência também precisaria de credenciais de verdade com `sns:Publish`, e não as chaves `test`. Outras diferenças:
   - o *cold start* e a latência de rede, que mudam o timeout de 2 s da publicação, ainda mais com a agência fora da AWS;
   - os limites de concorrência da Lambda e o *visibility timeout* da fila, que precisa ser maior que o tempo da função;
   - o custo: cada publicação, mensagem, invocação, PUT no S3 e escrita no DynamoDB é cobrada. No LocalStack isso não aparece.

## Uso de IA

Nesta sprint trabalhei junto com o Claude (Anthropic), pelo Claude Code, num esquema de co-work: eu levava o roteiro de cada parte, a gente discutia como encaixar no que já existia (o backend em Java em vez do Node do roteiro, por exemplo), ia implementando e testando nos containers, e quando algo dava errado investigávamos juntos pelos logs. Foi assim que apareceram as correções da Parte D, como o relógio vetorial que voltava a zero e a mensagem do 503 que mandava repetir a transferência. Os testes de falha eu rodei e printei no meu terminal, e as respostas partiram do que vimos acontecer neles, com a IA ajudando a revisar o texto e a conferir se o raciocínio fechava.

Além do que está no repositório, usei a IA para montar materiais de estudo só para mim, que não fazem parte da entrega e não vão entrar no repositório: um resumo visual de cada parte da sprint (o fluxo do 2PC, o que cada ponto de falha testa, o que olhar em cada print) e explicações dos conceitos que eu ainda não dominava, como aborto presumido, bloqueio e a diferença entre safety e liveness. Isso me ajudou a entender o protocolo antes de responder às perguntas, em vez de só ter o código funcionando.

Todo o código foi revisado e testado por mim antes de ir para o repositório.

