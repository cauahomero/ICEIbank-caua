package com.iceibank.agencia.twopc;

import com.iceibank.agencia.config.AgenciasConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

@Component
public class Falhas {

    private final int idAgencia;
    private final String pontoConfigurado = System.getenv().getOrDefault("FALHA_2PC", "");

    public Falhas(@Value("${agencia.id}") int idAgencia) {
        this.idAgencia = idAgencia;
    }

    public void falhar(String ponto) {
        if (!ponto.equals(pontoConfigurado)) return;
        Path marcador = AgenciasConfig.DATA_DIR.resolve("falha-" + idAgencia + "-" + ponto + ".consumida");
        if (Files.exists(marcador)) return;
        try {
            Files.writeString(marcador, Instant.now().toString());
        } catch (IOException e) {
            System.err.println("[FALHA INJETADA] não consegui gravar o marcador " + marcador + "; a queda não será repetida só nesta execução.");
        }
        System.err.println("[FALHA INJETADA] " + ponto + ": derrubando a agência " + idAgencia + " agora");
        Runtime.getRuntime().halt(1);
    }
}
