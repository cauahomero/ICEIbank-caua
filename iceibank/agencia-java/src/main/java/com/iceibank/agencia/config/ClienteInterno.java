package com.iceibank.agencia.config;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public final class ClienteInterno {

    private ClienteInterno() {
    }

    public static RestClient criar(int timeoutMs) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(timeoutMs);
        fabrica.setReadTimeout(timeoutMs);
        return RestClient.builder()
                .requestFactory(fabrica)
                .defaultHeader(AgenciasConfig.CABECALHO_TOKEN_INTERNO, AgenciasConfig.TOKEN_INTERNO)
                .build();
    }
}
