package com.iceibank.agencia.relogio;

import com.iceibank.agencia.config.AgenciasConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Relógio vetorial: uma posição por agência. A posição desta agência conta os eventos dela;
 * as outras guardam até qual evento de cada agência esta já "viu" (direta ou indiretamente).
 */
@Component
public class RelogioVetorial {
    private static final Pattern TIMESTAMP_NO_LOG = Pattern.compile("\"timestampVetorial\":\\[([0-9,]+)]");

    private final int eu;
    private final int[] vetor = new int[AgenciasConfig.NUMERO_AGENCIAS];
    private final Path arquivo;
    private final Path temporario;
    private final Path log;

    public RelogioVetorial(@Value("${agencia.id}") int idAgencia) {
        this.eu = idAgencia;
        this.arquivo = AgenciasConfig.DATA_DIR.resolve("relogio-agencia-" + idAgencia + ".txt");
        this.temporario = AgenciasConfig.DATA_DIR.resolve("relogio-agencia-" + idAgencia + ".txt.tmp");
        this.log = AgenciasConfig.DATA_DIR.resolve("eventos-agencia-" + idAgencia + ".jsonl");
        carregar();
    }

    private void carregar() {
        try {
            if (Files.exists(arquivo)) {
                juntar(Files.readString(arquivo).trim());
            } else if (Files.exists(log)) {
                for (String linha : Files.readAllLines(log, StandardCharsets.UTF_8)) {
                    Matcher m = TIMESTAMP_NO_LOG.matcher(linha);
                    if (m.find()) juntar(m.group(1));
                }
            } else {
                return;
            }
            System.out.println("[Agência " + eu + "] relógio vetorial retomado em " + Arrays.toString(vetor));
        } catch (IOException | NumberFormatException e) {
            System.err.println("[Agência " + eu + "] não consegui ler " + arquivo + "; o relógio recomeça do zero.");
        }
    }

    private void juntar(String valores) {
        String[] partes = valores.split(",");
        for (int k = 0; k < vetor.length && k < partes.length; k++) {
            vetor[k] = Math.max(vetor[k], Integer.parseInt(partes[k].trim()));
        }
    }

    private void salvar() {
        try {
            Files.createDirectories(arquivo.getParent());
            Files.writeString(temporario, Arrays.stream(vetor).mapToObj(String::valueOf).collect(Collectors.joining(",")));
            Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("[Agência " + eu + "] não consegui gravar o relógio vetorial: " + e.getMessage());
        }
    }

    /** Só lê o vetor, sem contar como evento (usado para o app guardar o "vetor conhecido"). */
    public synchronized int[] obterVetorAtual() {
        return vetor.clone();
    }

    public synchronized int[] eventoLocal() {
        vetor[eu] += 1;
        salvar();
        return vetor.clone();
    }

    public synchronized int[] aoEnviar() {
        vetor[eu] += 1;
        salvar();
        return vetor.clone();
    }

    public synchronized int[] aoReceber(int[] recebido) {
        for (int k = 0; k < vetor.length; k++) {
            vetor[k] = Math.max(vetor[k], recebido[k]);
        }
        vetor[eu] += 1;
        salvar();
        return vetor.clone();
    }

    /** -1 se a aconteceu antes de b, 1 se depois, 0 se são concorrentes (ou iguais). */
    public static int comparar(int[] a, int[] b) {
        boolean algumMenor = false;
        boolean algumMaior = false;
        for (int k = 0; k < a.length; k++) {
            if (a[k] < b[k]) algumMenor = true;
            if (a[k] > b[k]) algumMaior = true;
        }
        if (algumMenor && !algumMaior) return -1;
        if (algumMaior && !algumMenor) return 1;
        return 0;
    }
}
