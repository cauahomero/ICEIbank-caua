package com.iceibank.agencia.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Conta {
    private final int id;
    private final String nomeAluno;
    private double saldo;
    private double reservado;

    public Conta(int id, String nomeAluno, double saldo) {
        this(id, nomeAluno, saldo, 0);
    }

    @JsonCreator
    public Conta(@JsonProperty("id") int id, @JsonProperty("nomeAluno") String nomeAluno,
                 @JsonProperty("saldo") double saldo, @JsonProperty("reservado") double reservado) {
        this.id = id;
        this.nomeAluno = nomeAluno;
        this.saldo = saldo;
        this.reservado = reservado;
    }

    public int getId() {
        return id;
    }

    public String getNomeAluno() {
        return nomeAluno;
    }

    public synchronized double getSaldo() {
        return saldo;
    }

    public synchronized double getReservado() {
        return reservado;
    }

    public synchronized double getDisponivel() {
        return saldo - reservado;
    }

    public synchronized void creditar(double valor) {
        this.saldo += valor;
    }

    public synchronized void debitar(double valor) {
        this.saldo -= valor;
    }

    public synchronized boolean reservar(double valor) {
        if (saldo - reservado < valor) return false;
        reservado += valor;
        return true;
    }

    public synchronized void efetivarReserva(double valor) {
        saldo -= valor;
        reservado -= valor;
    }

    public synchronized void liberarReserva(double valor) {
        reservado -= valor;
    }

    public synchronized boolean debitarSeDisponivel(double valor) {
        if (saldo - reservado < valor) return false;
        saldo -= valor;
        return true;
    }
}
