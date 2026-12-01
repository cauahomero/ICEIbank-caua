package com.iceibank.agencia.twopc;

import com.iceibank.agencia.config.AgenciasConfig;
import com.iceibank.agencia.config.ClienteInterno;
import com.iceibank.agencia.log.RegistroEventos;
import com.iceibank.agencia.model.Conta;
import com.iceibank.agencia.persistencia.EstadoDuravel;
import com.iceibank.agencia.relogio.RelogioVetorial;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Papel de PARTICIPANTE no 2PC: a agência da conta de origem (DEBITO) e a da conta de destino (CREDITO)
 * respondem a "preparar" (fase 1, votação) e "decidir" (fase 2, decisão).
 *
 * preparar e decidir são synchronized: a checagem de idempotência e a mudança de estado acontecem
 * sem outra mensagem da mesma transação no meio.
 */
@Component
public class ParticipanteService {

    private static final int TIMEOUT_MS = 2000;

    private final RelogioVetorial relogio;
    private final RegistroEventos registro;
    private final EstadoDuravel estado;
    private final Falhas falhas;
    private final RestClient http = ClienteInterno.criar(TIMEOUT_MS);
    // Para registrar "bloqueada" uma vez por transação, e não a cada 3 s
    private final Set<String> avisouBloqueio = ConcurrentHashMap.newKeySet();

    public ParticipanteService(RelogioVetorial relogio, RegistroEventos registro, EstadoDuravel estado, Falhas falhas) {
        this.relogio = relogio;
        this.registro = registro;
        this.estado = estado;
        this.falhas = falhas;
    }

    /**
     * FASE 1: só vota SIM se tiver certeza de que vai conseguir aplicar a operação quando o coordenador
     * mandar. Ao votar SIM ele se COMPROMETE: a reserva e a promessa vão para o disco ANTES da resposta.
     */
    public synchronized Map<String, Object> preparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
        if (vetorEnvio != null) relogio.aoReceber(vetorEnvio);

        String chave = Participacao.chave(txId, operacao.tipo());
        Participacao existente = estado.getParticipacoes().get(chave);
        if (existente != null) {
            // Idempotência: o coordenador pode repetir a pergunta; responde o mesmo voto, sem reservar de novo
            boolean nao = Participacao.ABORTADO.equals(existente.getEstado());
            return voto(nao ? "NAO" : "SIM", existente.getMotivo());
        }

        Conta conta = estado.getContas().get(operacao.idConta());
        String motivo = null;
        if (!Operacao.DEBITO.equals(operacao.tipo()) && !Operacao.CREDITO.equals(operacao.tipo())) {
            motivo = "Operação desconhecida: use DEBITO ou CREDITO.";
        } else if (conta == null) {
            motivo = "Conta não encontrada nesta agência.";
        } else if (operacao.valor() <= 0) {
            motivo = "O valor deve ser maior que zero.";
        } else if (operacao.debito() && !conta.reservar(operacao.valor())) {
            // reservar() confere o disponível e trava o valor de uma vez só
            motivo = "Saldo insuficiente.";
        }

        if (motivo != null) {
            estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, Participacao.ABORTADO, motivo));
            estado.salvar();
            registro.registrar("2PC_VOTO_NAO", relogio.eventoLocal(), detalhes(txId, operacao, motivo));
            return voto("NAO", motivo);
        }

        estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, Participacao.PREPARADO, null));
        estado.salvar(); // reserva + promessa duráveis ANTES de responder SIM
        registro.registrar("2PC_VOTO_SIM", relogio.eventoLocal(), detalhes(txId, operacao, null));
        falhas.falhar("participante-apos-votar"); // caiu depois de se comprometer, antes de responder
        return voto("SIM", null);
    }

    /**
     * FASE 2: aplica (COMMIT) ou descarta (ABORT) o que foi preparado. Idempotente: uma participação que já
     * não está PREPARADO é ignorada, então a mesma decisão pode chegar várias vezes sem duplicar o efeito.
     */
    public synchronized Map<String, Object> decidir(String txId, String decisao, int[] vetorEnvio) {
        if (vetorEnvio != null) relogio.aoReceber(vetorEnvio);
        if (!"COMMIT".equals(decisao) && !"ABORT".equals(decisao)) {
            return Map.of("erro", "Decisão inválida: use COMMIT ou ABORT.");
        }

        List<Participacao> minhas = estado.getParticipacoes().values().stream()
                .filter(p -> p.getTxId().equals(txId))
                .toList();
        if (minhas.isEmpty()) {
            // Abortar algo que nunca foi preparado aqui não muda nada; um COMMIT desconhecido é um erro
            if ("ABORT".equals(decisao)) return resposta();
            return Map.of("erro", "Transação desconhecida por este participante.");
        }

        falhas.falhar("participante-antes-de-aplicar"); // caiu com a decisão em mãos, sem aplicá-la
        for (Participacao p : minhas) {
            if (!Participacao.PREPARADO.equals(p.getEstado())) continue;
            Operacao op = p.getOperacao();
            Conta conta = estado.getContas().get(op.idConta());
            if ("COMMIT".equals(decisao)) {
                if (op.debito()) conta.efetivarReserva(op.valor());
                else conta.creditar(op.valor());
                p.setEstado(Participacao.COMMITADO);
            } else {
                if (op.debito()) conta.liberarReserva(op.valor());
                p.setEstado(Participacao.ABORTADO);
            }
            Map<String, Object> d = detalhes(txId, op, null);
            d.put("novoSaldo", conta.getSaldo());
            registro.registrar("2PC_" + decisao + "_APLICADO", relogio.eventoLocal(), d);
        }
        estado.salvar(); // saldo, reserva e estado da transação mudam juntos, de forma atômica
        return resposta();
    }

    /**
     * Quem votou SIM e não recebeu a decisão (o coordenador caiu, a rede falhou) está EM DÚVIDA: não pode
     * decidir sozinho, porque o coordenador pode ter decidido COMMIT e a outra agência já aplicado.
     * Só resta perguntar ao coordenador, a cada 3 s, até ele responder.
     */
    @Scheduled(initialDelay = 3000, fixedDelay = 3000)
    public void resolverEmDuvida() {
        for (Participacao p : List.copyOf(estado.getParticipacoes().values())) {
            if (!Participacao.PREPARADO.equals(p.getEstado())) continue;
            try {
                Map<String, Object> status = http.get()
                        .uri(AgenciasConfig.urlAgencia(p.getCoordenador()) + "/2pc/status/" + p.getTxId())
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {
                        });
                Object decisao = status == null ? null : status.get("decisao");
                if ("COMMIT".equals(decisao) || "ABORT".equals(decisao)) {
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("txId", p.getTxId());
                    d.put("decisao", decisao);
                    d.put("coordenador", p.getCoordenador());
                    registro.registrar("2PC_RESOLVIDA_POR_CONSULTA", relogio.eventoLocal(), d);
                    decidir(p.getTxId(), (String) decisao, null);
                    avisouBloqueio.remove(p.getTxId());
                }
            } catch (Exception e) {
                if (avisouBloqueio.add(p.getTxId())) {
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("txId", p.getTxId());
                    d.put("coordenador", p.getCoordenador());
                    d.put("idConta", p.getOperacao().idConta());
                    registro.registrar("2PC_BLOQUEADA_AGUARDANDO_COORDENADOR", relogio.eventoLocal(), d);
                }
            }
        }
    }

    private Map<String, Object> voto(String voto, String motivo) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("voto", voto);
        if (motivo != null) r.put("motivo", motivo);
        r.put("vetorEnvio", relogio.aoEnviar());
        return r;
    }

    private Map<String, Object> resposta() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("ok", true);
        r.put("vetorEnvio", relogio.aoEnviar());
        return r;
    }

    private static Map<String, Object> detalhes(String txId, Operacao op, String motivo) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("txId", txId);
        d.put("tipo", op.tipo());
        d.put("idConta", op.idConta());
        d.put("valor", op.valor());
        if (motivo != null) d.put("motivo", motivo);
        return d;
    }
}
