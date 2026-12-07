package com.iceibank.agencia.config;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class AgenciasConfig {

    public static final int OFFSET = 6;
    public static final int NUMERO_AGENCIAS = 3;
    public static final int PORTA_BASE = Integer.parseInt(env("PORTA_BASE", String.valueOf(4000 + OFFSET)));

    private static final String[] HOSTS = env("AGENCIAS_HOSTS", "localhost,localhost,localhost").split(",");

    public static final Path DATA_DIR = Paths.get(env("DATA_DIR", "data"));

    public static final String TOKEN_INTERNO = env("TOKEN_INTERNO", "");

    public static final String CABECALHO_TOKEN_INTERNO = "x-token-interno";

    private AgenciasConfig() {
    }

    public static int agenciaResponsavel(int idConta) {
        return idConta % NUMERO_AGENCIAS;
    }

    public static String urlAgencia(int id) {
        return env("AGENCIA_URL_" + id, "http://" + HOSTS[id].trim() + ":" + (PORTA_BASE + id));
    }

    private static String env(String nome, String padrao) {
        String valor = System.getenv(nome);
        return valor == null || valor.isBlank() ? padrao : valor;
    }
}
