package com.iceibank.agencia.twopc;

import java.util.ArrayList;
import java.util.List;

public class Coordenacao {

    public static final String PREPARANDO = "PREPARANDO";
    public static final String DECIDIDA = "DECIDIDA";
    public static final String CONCLUIDA = "CONCLUIDA";

    public static class Participante {
        public int agencia;
        public Operacao operacao;
        public String voto;
        public String motivo;
        public boolean confirmou;

        public Participante() {
        }

        public Participante(int agencia, Operacao operacao) {
            this.agencia = agencia;
            this.operacao = operacao;
        }
    }

    public String txId;
    public String chave;
    public String estado;
    public String decisao;
    public int idOrigem;
    public int idDestino;
    public double valor;
    public List<Participante> participantes = new ArrayList<>();

    public Coordenacao() {
    }

    public Coordenacao(String txId, int idOrigem, int idDestino, double valor, List<Participante> participantes) {
        this.txId = txId;
        this.estado = PREPARANDO;
        this.idOrigem = idOrigem;
        this.idDestino = idDestino;
        this.valor = valor;
        this.participantes = participantes;
    }
}
