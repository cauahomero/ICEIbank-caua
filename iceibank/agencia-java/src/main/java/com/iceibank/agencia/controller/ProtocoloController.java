package com.iceibank.agencia.controller;

import com.iceibank.agencia.persistencia.EstadoDuravel;
import com.iceibank.agencia.relogio.RelogioVetorial;
import com.iceibank.agencia.twopc.CoordenadorService;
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

@RestController
public class ProtocoloController {

    public record PedidoPreparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
    }

    public record PedidoDecidir(String txId, String decisao, int[] vetorEnvio) {
    }

    private final EstadoDuravel estado;
    private final RelogioVetorial relogio;
    private final ParticipanteService participante;
    private final CoordenadorService coordenador;

    public ProtocoloController(EstadoDuravel estado, RelogioVetorial relogio, ParticipanteService participante,
                               CoordenadorService coordenador) {
        this.estado = estado;
        this.relogio = relogio;
        this.participante = participante;
        this.coordenador = coordenador;
    }

    @PostMapping("/2pc/preparar")
    public ResponseEntity<?> preparar(@RequestBody PedidoPreparar pedido) {
        if (pedido.txId() == null || pedido.operacao() == null) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Informe txId e operacao."));
        }
        return ResponseEntity.ok(participante.preparar(pedido.txId(), pedido.operacao(), pedido.coordenador(), pedido.vetorEnvio()));
    }

    @PostMapping("/2pc/decidir")
    public ResponseEntity<?> decidir(@RequestBody PedidoDecidir pedido) {
        Map<String, Object> r = participante.decidir(pedido.txId(), pedido.decisao(), pedido.vetorEnvio());
        return ResponseEntity.status(r.containsKey("erro") ? HttpStatus.CONFLICT : HttpStatus.OK).body(r);
    }

    @GetMapping("/2pc/status/{txId}")
    public Map<String, Object> status(@PathVariable String txId) {
        return coordenador.statusDe(txId);
    }

    @GetMapping("/2pc/resultado/{id}")
    public ResponseEntity<?> resultado(@PathVariable String id) {
        Map<String, Object> r = coordenador.resultadoLocal(id);
        return r == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(r);
    }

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
