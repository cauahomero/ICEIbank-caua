package com.iceibank.agencia.controller;

import com.iceibank.agencia.persistencia.EstadoDuravel;
import com.iceibank.agencia.relogio.RelogioVetorial;
import com.iceibank.agencia.twopc.Operacao;
import com.iceibank.agencia.twopc.ParticipanteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rotas internas do 2PC, chamadas só por outras agências (protegidas pelo FiltroTokenInterno). */
@RestController
public class ProtocoloController {

    public record PedidoPreparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
    }

    public record PedidoDecidir(String txId, String decisao, int[] vetorEnvio) {
    }

    private final EstadoDuravel estado;
    private final RelogioVetorial relogio;
    private final ParticipanteService participante;

    public ProtocoloController(EstadoDuravel estado, RelogioVetorial relogio, ParticipanteService participante) {
        this.estado = estado;
        this.relogio = relogio;
        this.participante = participante;
    }

    /** Fase 1: o coordenador pergunta se esta agência consegue aplicar a operação. */
    @PostMapping("/2pc/preparar")
    public ResponseEntity<?> preparar(@RequestBody PedidoPreparar pedido) {
        if (pedido.txId() == null || pedido.operacao() == null) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Informe txId e operacao."));
        }
        return ResponseEntity.ok(participante.preparar(pedido.txId(), pedido.operacao(), pedido.coordenador(), pedido.vetorEnvio()));
    }

    /** Fase 2: o coordenador comunica COMMIT ou ABORT. 409 se for um COMMIT de transação desconhecida. */
    @PostMapping("/2pc/decidir")
    public ResponseEntity<?> decidir(@RequestBody PedidoDecidir pedido) {
        Map<String, Object> r = participante.decidir(pedido.txId(), pedido.decisao(), pedido.vetorEnvio());
        return ResponseEntity.status(r.containsKey("erro") ? HttpStatus.CONFLICT : HttpStatus.OK).body(r);
    }

    /**
     * O participante em dúvida pergunta aqui qual foi a decisão. Por enquanto só responde o que estiver
     * gravado nas coordenações; a lógica do coordenador (e o aborto presumido) entra na Parte C.
     * Sem registro, decisao = null: o participante continua esperando.
     */
    @GetMapping("/2pc/status/{txId}")
    public Map<String, Object> status(@PathVariable String txId) {
        Map<String, Object> coordenacao = estado.getCoordenacoes().get(txId);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("txId", txId);
        r.put("decisao", coordenacao == null ? null : coordenacao.get("decisao"));
        return r;
    }

    /** Transações em que esta agência coordena ou participa, com o estado de cada uma. */
    @GetMapping("/2pc/transacoes")
    public Map<String, Object> transacoes() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("agencia", estado.getIdAgencia());
        r.put("coordenacoes", List.copyOf(estado.getCoordenacoes().values()));
        r.put("participacoes", List.copyOf(estado.getParticipacoes().values()));
        r.put("vetor", relogio.obterVetorAtual());
        return r;
    }
}
