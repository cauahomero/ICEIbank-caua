package com.iceibank.agencia.twopc;

public record Operacao(String tipo, int idConta, double valor) {

    public static final String DEBITO = "DEBITO";
    public static final String CREDITO = "CREDITO";

    public boolean debito() {
        return DEBITO.equals(tipo);
    }
}
