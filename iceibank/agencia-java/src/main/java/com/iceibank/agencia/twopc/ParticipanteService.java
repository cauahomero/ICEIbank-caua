package com.iceibank.agencia.twopc;

import com.iceibank.agencia.alerta.AlertasSaldo;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ParticipanteService {

    private static final int TIMEOUT_MS = 2000;

    private final RelogioVetorial relogio;
    private final RegistroEventos registro;
    private final EstadoDuravel estado;
    private final Falhas falhas;
    private final AlertasSaldo alertas;
    private final RestClient http = ClienteInterno.criar(TIMEOUT_MS);
    private final Set<String> avisouBloqueio = ConcurrentHashMap.newKeySet();

    public ParticipanteService(RelogioVetorial relogio, RegistroEventos registro, EstadoDuravel estado, Falhas falhas,
                               AlertasSaldo alertas) {
        this.relogio = relogio;
        this.registro = registro;
        this.estado = estado;
        this.falhas = falhas;
        this.alertas = alertas;
    }

    public synchronized Map<String, Object> preparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
        if (vetorEnvio != null) relogio.aoReceber(vetorEnvio);

        String chave = Participacao.chave(txId, operacao.tipo());
        Participacao existente = estado.getParticipacoes().get(chave);
        if (existente != null) {
            boolean nao = Participacao.ABORTADO.equals(existente.getEstado());
            return voto(nao ? "NAO" : "SIM", existente.getMotivo());
        }

        Conta conta = estado.getContas().get(operacao.idConta());
        String motivo = null;
        if (!Operacao.DEBITO.equals(operacao.tipo()) && !Operacao.CREDITO.equals(operacao.tipo())) {
            motivo = "Operação desconhecida: use DEBITO ou CREDITO.";
        } else if (conta == null) {
            motivo = "Conta " + operacao.idConta() + " não encontrada na agência " + estado.getIdAgencia() + ".";
        } else if (operacao.valor() <= 0) {
            motivo = "O valor deve ser maior que zero.";
        } else if (operacao.debito() && !conta.reservar(operacao.valor())) {
            motivo = "Saldo insuficiente.";
        }

        if (motivo != null) {
            estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, Participacao.ABORTADO, motivo));
            estado.salvar();
            registro.registrar("2PC_VOTO_NAO", relogio.eventoLocal(), detalhes(txId, operacao, motivo));
            return voto("NAO", motivo);
        }

        estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, Participacao.PREPARADO, null));
        estado.salvar();
        registro.registrar("2PC_VOTO_SIM", relogio.eventoLocal(), detalhes(txId, operacao, null));
        falhas.falhar("participante-apos-votar");
        return voto("SIM", null);
    }

    public synchronized Map<String, Object> decidir(String txId, String decisao, int[] vetorEnvio) {
        if (vetorEnvio != null) relogio.aoReceber(vetorEnvio);
        if (!"COMMIT".equals(decisao) && !"ABORT".equals(decisao)) {
            return Map.of("erro", "Decisão inválida: use COMMIT ou ABORT.");
        }

        List<Participacao> minhas = estado.getParticipacoes().values().stream()
                .filter(p -> p.getTxId().equals(txId))
                .toList();
        if (minhas.isEmpty()) {
            if ("ABORT".equals(decisao)) return resposta();
            return Map.of("erro", "Transação desconhecida por este participante.");
        }

        falhas.falhar("participante-antes-de-aplicar");
        List<Conta> debitadas = new ArrayList<>();
        for (Participacao p : minhas) {
            if (!Participacao.PREPARADO.equals(p.getEstado())) continue;
            Operacao op = p.getOperacao();
            Conta conta = estado.getContas().get(op.idConta());
            if ("COMMIT".equals(decisao)) {
                if (op.debito()) {
                    conta.efetivarReserva(op.valor());
                    debitadas.add(conta);
                } else {
                    conta.creditar(op.valor());
                }
                p.setEstado(Participacao.COMMITADO);
            } else {
                if (op.debito()) conta.liberarReserva(op.valor());
                p.setEstado(Participacao.ABORTADO);
            }
            Map<String, Object> d = detalhes(txId, op, null);
            d.put("novoSaldo", conta.getSaldo());
            registro.registrar("2PC_" + decisao + "_APLICADO", relogio.eventoLocal(), d);
        }
        estado.salvar();
        debitadas.forEach(c -> alertas.verificar(c, "TRANSFERENCIA"));
        return resposta();
    }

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
