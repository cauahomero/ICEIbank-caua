package com.iceibank.agencia.twopc;

import com.iceibank.agencia.config.AgenciasConfig;
import com.iceibank.agencia.config.ClienteInterno;
import com.iceibank.agencia.log.RegistroEventos;
import com.iceibank.agencia.nuvem.EventosNuvem;
import com.iceibank.agencia.persistencia.EstadoDuravel;
import com.iceibank.agencia.relogio.RelogioVetorial;
import jakarta.annotation.PostConstruct;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

@Component
public class CoordenadorService {

    private static final int TIMEOUT_MS = 2000;

    private final RelogioVetorial relogio;
    private final RegistroEventos registro;
    private final EstadoDuravel estado;
    private final Falhas falhas;
    private final EventosNuvem eventosNuvem;
    private final RestClient http = ClienteInterno.criar(TIMEOUT_MS);
    private final Set<String> chavesEmUso = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "2pc-coordenador");
        t.setDaemon(true);
        return t;
    });

    public CoordenadorService(RelogioVetorial relogio, RegistroEventos registro, EstadoDuravel estado, Falhas falhas,
                              EventosNuvem eventosNuvem) {
        this.relogio = relogio;
        this.registro = registro;
        this.estado = estado;
        this.falhas = falhas;
        this.eventosNuvem = eventosNuvem;
    }

    public Map<String, Object> coordenar(int idOrigem, int idDestino, double valor) {
        return coordenar(idOrigem, idDestino, valor, null);
    }

    public Map<String, Object> coordenar(int idOrigem, int idDestino, double valor, String chave) {
        if (chave == null) return executar(idOrigem, idDestino, valor, null);
        if (!chavesEmUso.add(chave)) return emAndamento(chave);
        try {
            Coordenacao existente = buscar(chave);
            if (existente != null) {
                if (existente.idOrigem != idOrigem || existente.idDestino != idDestino || existente.valor != valor) {
                    return conflito(chave);
                }
                return repetida(situacao(existente));
            }
            Map<String, Object> remota = consultarOutrasAgencias(chave);
            if (remota != null) return repetida(remota);
            return executar(idOrigem, idDestino, valor, chave);
        } finally {
            chavesEmUso.remove(chave);
        }
    }

    private Map<String, Object> executar(int idOrigem, int idDestino, double valor, String chave) {
        String txId = UUID.randomUUID().toString();
        Coordenacao coord = new Coordenacao(txId, idOrigem, idDestino, valor, List.of(
                new Coordenacao.Participante(AgenciasConfig.agenciaResponsavel(idOrigem), new Operacao(Operacao.DEBITO, idOrigem, valor)),
                new Coordenacao.Participante(AgenciasConfig.agenciaResponsavel(idDestino), new Operacao(Operacao.CREDITO, idDestino, valor))));
        coord.chave = chave;
        estado.getCoordenacoes().put(txId, coord);
        estado.salvar();
        Map<String, Object> inicio = new LinkedHashMap<>();
        inicio.put("txId", txId);
        if (chave != null) inicio.put("chave", chave);
        inicio.put("idOrigem", idOrigem);
        inicio.put("idDestino", idDestino);
        inicio.put("valor", valor);
        registro.registrar("2PC_INICIO", relogio.eventoLocal(), inicio);

        emParalelo(coord.participantes, p -> pedirVoto(txId, p));
        falhas.falhar("coordenador-antes-de-decidir");

        boolean todosSim = coord.participantes.stream().allMatch(p -> "SIM".equals(p.voto));
        coord.decisao = todosSim ? "COMMIT" : "ABORT";
        coord.estado = Coordenacao.DECIDIDA;
        estado.salvar();
        registro.registrar("2PC_DECISAO_" + coord.decisao, relogio.eventoLocal(), Map.of("txId", txId));
        falhas.falhar("coordenador-apos-decidir");
        eventosNuvem.publicarDecisao(coord);

        emParalelo(coord.participantes, p -> entregarDecisao(coord, p));
        concluirSeTudoConfirmado(coord);
        return resumo(coord);
    }

    private void pedirVoto(String txId, Coordenacao.Participante p) {
        try {
            int[] vetorEnvio = relogio.aoEnviar();
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("txId", txId);
            d.put("para", p.agencia);
            d.put("operacao", p.operacao);
            registro.registrar("2PC_PREPARAR_ENVIADO", vetorEnvio, d);
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("txId", txId);
            corpo.put("operacao", p.operacao);
            corpo.put("coordenador", estado.getIdAgencia());
            corpo.put("vetorEnvio", vetorEnvio);
            Map<String, Object> resp = http.post()
                    .uri(AgenciasConfig.urlAgencia(p.agencia) + "/2pc/preparar")
                    .body(corpo)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            receberVetor(resp);
            p.voto = (String) resp.get("voto");
            p.motivo = (String) resp.get("motivo");
        } catch (Exception e) {
            p.voto = "NAO";
            p.motivo = "Agência " + p.agencia + " não respondeu a tempo.";
            registro.registrar("2PC_VOTO_TIMEOUT", relogio.eventoLocal(), Map.of("txId", txId, "agencia", p.agencia));
        }
    }

    private void entregarDecisao(Coordenacao coord, Coordenacao.Participante p) {
        if (p.confirmou) return;
        try {
            int[] vetorEnvio = relogio.aoEnviar();
            registro.registrar("2PC_DECISAO_ENVIADA", vetorEnvio,
                    Map.of("txId", coord.txId, "para", p.agencia, "decisao", coord.decisao));
            Map<String, Object> resp = http.post()
                    .uri(AgenciasConfig.urlAgencia(p.agencia) + "/2pc/decidir")
                    .body(Map.of("txId", coord.txId, "decisao", coord.decisao, "vetorEnvio", vetorEnvio))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            receberVetor(resp);
            p.confirmou = true;
        } catch (Exception e) {
        }
    }

    private void concluirSeTudoConfirmado(Coordenacao coord) {
        synchronized (coord) {
            if (!Coordenacao.DECIDIDA.equals(coord.estado)) return;
            if (!coord.participantes.stream().allMatch(p -> p.confirmou)) return;
            coord.estado = Coordenacao.CONCLUIDA;
        }
        estado.salvar();
        registro.registrar("2PC_CONCLUIDA", relogio.eventoLocal(), Map.of("txId", coord.txId, "decisao", coord.decisao));
    }

    @Scheduled(initialDelay = 3000, fixedDelay = 3000)
    public void reentregarPendentes() {
        for (Coordenacao coord : List.copyOf(estado.getCoordenacoes().values())) {
            if (!Coordenacao.DECIDIDA.equals(coord.estado)) continue;
            emParalelo(coord.participantes.stream().filter(p -> !p.confirmou).toList(), p -> entregarDecisao(coord, p));
            concluirSeTudoConfirmado(coord);
        }
    }

    @PostConstruct
    public void recuperar() {
        boolean mudou = false;
        for (Coordenacao coord : estado.getCoordenacoes().values()) {
            if (!Coordenacao.PREPARANDO.equals(coord.estado)) continue;
            coord.decisao = "ABORT";
            coord.estado = Coordenacao.DECIDIDA;
            mudou = true;
            registro.registrar("2PC_ABORTO_PRESUMIDO", relogio.eventoLocal(), Map.of("txId", coord.txId));
        }
        if (mudou) estado.salvar();
    }

    public Map<String, Object> statusDe(String txId) {
        Coordenacao coord = estado.getCoordenacoes().get(txId);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("txId", txId);
        if (coord == null) {
            r.put("decisao", "ABORT");
            r.put("observacao", "transação desconhecida (aborto presumido)");
        } else {
            r.put("decisao", coord.decisao == null ? "EM_ANDAMENTO" : coord.decisao);
        }
        return r;
    }

    public Map<String, Object> resultadoLocal(String id) {
        Coordenacao coord = buscar(id);
        return coord == null ? null : situacao(coord);
    }

    public Map<String, Object> resultado(String id) {
        Map<String, Object> local = resultadoLocal(id);
        return local != null ? local : consultarOutrasAgencias(id);
    }

    private Coordenacao buscar(String id) {
        Coordenacao porTxId = estado.getCoordenacoes().get(id);
        if (porTxId != null) return porTxId;
        return estado.getCoordenacoes().values().stream()
                .filter(c -> id.equals(c.chave))
                .findFirst()
                .orElse(null);
    }

    private Map<String, Object> consultarOutrasAgencias(String id) {
        for (int agencia = 0; agencia < AgenciasConfig.NUMERO_AGENCIAS; agencia++) {
            if (agencia == estado.getIdAgencia()) continue;
            try {
                Map<String, Object> r = http.get()
                        .uri(AgenciasConfig.urlAgencia(agencia) + "/2pc/resultado/" + id)
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {
                        });
                if (r != null) return r;
            } catch (Exception e) {
            }
        }
        return null;
    }

    private Map<String, Object> situacao(Coordenacao coord) {
        if (coord.decisao != null) return resumo(coord);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("txId", coord.txId);
        if (coord.chave != null) r.put("chave", coord.chave);
        r.put("resultado", "EM_ANDAMENTO");
        r.put("coordenador", estado.getIdAgencia());
        r.put("mensagem", "A transferência ainda está sendo decidida pelo 2PC. Consulte de novo em alguns segundos.");
        return r;
    }

    private static Map<String, Object> repetida(Map<String, Object> original) {
        Map<String, Object> r = new LinkedHashMap<>(original);
        r.put("repetida", true);
        return r;
    }

    private static Map<String, Object> emAndamento(String chave) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("chave", chave);
        r.put("resultado", "EM_ANDAMENTO");
        r.put("repetida", true);
        r.put("mensagem", "Já existe um pedido com esta chave sendo processado agora. Consulte o resultado em alguns segundos.");
        return r;
    }

    private static Map<String, Object> conflito(String chave) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("chave", chave);
        r.put("resultado", "CONFLITO");
        r.put("erro", "Esta chave de idempotência já foi usada numa transferência com outra origem, destino ou valor.");
        return r;
    }

    private Map<String, Object> resumo(Coordenacao coord) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("txId", coord.txId);
        if (coord.chave != null) r.put("chave", coord.chave);
        r.put("resultado", coord.decisao);
        r.put("coordenador", estado.getIdAgencia());
        List<String> motivos = coord.participantes.stream()
                .filter(p -> !"SIM".equals(p.voto))
                .map(p -> p.motivo)
                .toList();
        r.put("motivos", motivos);
        r.put("pendentesDeConfirmacao", coord.participantes.stream().filter(p -> !p.confirmou).map(p -> p.agencia).toList());
        if ("COMMIT".equals(coord.decisao)) {
            r.put("mensagem", "Transferência concluída pelo 2PC (coordenada pela agência " + estado.getIdAgencia() + ").");
        } else {
            r.put("erro", "Transferência abortada: " + String.join(" ", motivos));
        }
        return r;
    }

    private void receberVetor(Map<String, Object> resp) {
        if (resp == null || !(resp.get("vetorEnvio") instanceof List<?> lista)) return;
        relogio.aoReceber(lista.stream().mapToInt(v -> ((Number) v).intValue()).toArray());
    }

    private void emParalelo(List<Coordenacao.Participante> participantes, Consumer<Coordenacao.Participante> acao) {
        CompletableFuture.allOf(participantes.stream()
                .map(p -> CompletableFuture.runAsync(() -> acao.accept(p), executor))
                .toArray(CompletableFuture[]::new)).join();
    }
}
