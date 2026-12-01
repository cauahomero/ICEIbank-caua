package com.iceibank.agencia.config;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuração vinda de variáveis de ambiente, com padrões que mantêm o jeito antigo de rodar
 * (tudo em localhost, portas 4006-4008). Em containers, o docker-compose.yml define cada uma.
 */
public final class AgenciasConfig {

    public static final int OFFSET = 6;
    public static final int NUMERO_AGENCIAS = 3;
    public static final int PORTA_BASE = Integer.parseInt(env("PORTA_BASE", String.valueOf(4000 + OFFSET)));

    // Em containers as agências se enxergam pelo nome do serviço (agencia-1), não por localhost
    private static final String[] HOSTS = env("AGENCIAS_HOSTS", "localhost,localhost,localhost").split(",");

    /** Onde ficam o estado e os logs, que precisam sobreviver a um reinício. Em containers, um volume. */
    public static final Path DATA_DIR = Paths.get(env("DATA_DIR", "data"));

    /** Segredo compartilhado entre as agências para as rotas internas (Bully e 2PC). */
    public static final String TOKEN_INTERNO = env("TOKEN_INTERNO", "");

    public static final String CABECALHO_TOKEN_INTERNO = "x-token-interno";

    private AgenciasConfig() {
    }

    public static int agenciaResponsavel(int idConta) {
        return idConta % NUMERO_AGENCIAS;
    }

    /** AGENCIA_URL_<id> sobrescreve a URL inteira (útil se cada agência tiver uma URL pública própria). */
    public static String urlAgencia(int id) {
        return env("AGENCIA_URL_" + id, "http://" + HOSTS[id].trim() + ":" + (PORTA_BASE + id));
    }

    private static String env(String nome, String padrao) {
        String valor = System.getenv(nome);
        return valor == null || valor.isBlank() ? padrao : valor;
    }
}
