package com.iceibank.agencia.twopc;

public class Participacao {

    public static final String PREPARADO = "PREPARADO";
    public static final String COMMITADO = "COMMITADO";
    public static final String ABORTADO = "ABORTADO";

    private String txId;
    private int coordenador;
    private Operacao operacao;
    private String estado;
    private String motivo;

    public Participacao() {
    }

    public Participacao(String txId, int coordenador, Operacao operacao, String estado, String motivo) {
        this.txId = txId;
        this.coordenador = coordenador;
        this.operacao = operacao;
        this.estado = estado;
        this.motivo = motivo;
    }

    public static String chave(String txId, String tipo) {
        return txId + ":" + tipo;
    }

    public String getTxId() {
        return txId;
    }

    public void setTxId(String txId) {
        this.txId = txId;
    }

    public int getCoordenador() {
        return coordenador;
    }

    public void setCoordenador(int coordenador) {
        this.coordenador = coordenador;
    }

    public Operacao getOperacao() {
        return operacao;
    }

    public void setOperacao(Operacao operacao) {
        this.operacao = operacao;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
