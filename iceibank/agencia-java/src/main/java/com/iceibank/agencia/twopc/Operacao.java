package com.iceibank.agencia.twopc;

/** O que um participante precisa fazer numa transação: DEBITO na conta de origem ou CREDITO na de destino. */
public record Operacao(String tipo, int idConta, double valor) {

    public static final String DEBITO = "DEBITO";
    public static final String CREDITO = "CREDITO";

    public boolean debito() {
        return DEBITO.equals(tipo);
    }
}
