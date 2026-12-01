package com.iceibank.agencia.controller;

import com.iceibank.agencia.persistencia.EstadoDuravel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Rotas internas do 2PC (protegidas pelo FiltroTokenInterno). */
@RestController
public class ProtocoloController {

    private final EstadoDuravel estado;

    public ProtocoloController(EstadoDuravel estado) {
        this.estado = estado;
    }

    /** Transações em que esta agência coordena ou participa, com o estado de cada uma. */
    @GetMapping("/2pc/transacoes")
    public Map<String, Object> transacoes() {
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("agencia", estado.getIdAgencia());
        resposta.put("coordenacoes", estado.getCoordenacoes());
        resposta.put("participacoes", estado.getParticipacoes());
        return resposta;
    }
}
