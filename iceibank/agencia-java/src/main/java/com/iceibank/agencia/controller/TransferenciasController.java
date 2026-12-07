package com.iceibank.agencia.controller;

import com.iceibank.agencia.bully.BullyService;
import com.iceibank.agencia.config.AgenciasConfig;
import com.iceibank.agencia.config.ClienteInterno;
import com.iceibank.agencia.dto.TransferenciaRequest;
import com.iceibank.agencia.mensageria.Transferencia;
import com.iceibank.agencia.mensageria.TransferenciasRegistro;
import com.iceibank.agencia.twopc.CoordenadorService;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class TransferenciasController {

    private static final int TIMEOUT_ENCAMINHAMENTO_MS = 15000;

    private final BullyService bully;
    private final CoordenadorService coordenador;
    private final TransferenciasRegistro transferencias;
    private final RestClient http = ClienteInterno.criar(TIMEOUT_ENCAMINHAMENTO_MS);

    public TransferenciasController(BullyService bully, CoordenadorService coordenador, TransferenciasRegistro transferencias) {
        this.bully = bully;
        this.coordenador = coordenador;
        this.transferencias = transferencias;
    }

    @PostMapping("/transferencias")
    public ResponseEntity<?> transferir(@RequestBody TransferenciaRequest req) {
        if (req.getValor() <= 0) return erro(HttpStatus.BAD_REQUEST, "Informe idOrigem, idDestino e valor (> 0).");
        if (req.getIdOrigem() == req.getIdDestino()) return erro(HttpStatus.BAD_REQUEST, "Origem e destino devem ser diferentes.");

        Integer lider = bully.obterLiderAtual();
        if (lider == null) return erro(HttpStatus.SERVICE_UNAVAILABLE, "Sem líder eleito no momento. Tente novamente.");
        if (lider == bully.getIdAgencia()) return resultado(coordenador.coordenar(req.getIdOrigem(), req.getIdDestino(), req.getValor()));

        try {
            ResponseEntity<Map<String, Object>> resp = http.post()
                    .uri(AgenciasConfig.urlAgencia(lider) + "/2pc/coordenar")
                    .body(Map.of("idOrigem", req.getIdOrigem(), "idDestino", req.getIdDestino(), "valor", req.getValor()))
                    .retrieve()
                    .onStatus(status -> true, (pedido, resposta) -> {
                    })
                    .toEntity(new ParameterizedTypeReference<>() {
                    });
            return ResponseEntity.status(resp.getStatusCode()).body(resp.getBody());
        } catch (Exception e) {
            if (naoChegouNaLider(e)) {
                return erro(HttpStatus.SERVICE_UNAVAILABLE, "Coordenador indisponível. Nada foi aplicado; tente novamente.");
            }
            Map<String, Object> incerto = new LinkedHashMap<>();
            incerto.put("resultado", "INDETERMINADO");
            incerto.put("coordenador", lider);
            incerto.put("erro", "A agência " + lider + " (coordenadora) parou de responder no meio da transferência. "
                    + "Ela pode ter sido concluída: confira o saldo e o extrato antes de tentar de novo.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(incerto);
        }
    }

    private static boolean naoChegouNaLider(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof UnknownHostException || t instanceof NoRouteToHostException) {
                return true;
            }
            if (t instanceof SocketTimeoutException && String.valueOf(t.getMessage()).toLowerCase().contains("connect")) {
                return true;
            }
        }
        return false;
    }

    @PostMapping("/2pc/coordenar")
    public ResponseEntity<?> coordenarARequisicao(@RequestBody TransferenciaRequest req) {
        if (!Integer.valueOf(bully.getIdAgencia()).equals(bully.obterLiderAtual())) {
            return erro(HttpStatus.CONFLICT, "Esta agência não é a líder.");
        }
        return resultado(coordenador.coordenar(req.getIdOrigem(), req.getIdDestino(), req.getValor()));
    }

    @GetMapping("/transferencias/{id}")
    public ResponseEntity<?> consultar(@PathVariable String id) {
        Transferencia t = transferencias.buscar(id);
        if (t == null) return erro(HttpStatus.NOT_FOUND, "Transferência não encontrada nesta agência.");
        return ResponseEntity.ok(t);
    }

    private static ResponseEntity<Map<String, Object>> resultado(Map<String, Object> r) {
        return ResponseEntity.status("COMMIT".equals(r.get("resultado")) ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_ENTITY).body(r);
    }

    private static ResponseEntity<Map<String, String>> erro(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).body(Map.of("erro", mensagem));
    }
}
