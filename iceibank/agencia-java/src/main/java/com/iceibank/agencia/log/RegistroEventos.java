package com.iceibank.agencia.log;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iceibank.agencia.config.AgenciasConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class RegistroEventos {
    private static final Map<String, String> CAMPO_CONTA = Map.ofEntries(
            Map.entry("CRIAR_CONTA", "id"),
            Map.entry("DEPOSITO", "id"),
            Map.entry("SAQUE", "id"),
            Map.entry("SINCRONIZACAO_OFFLINE", "id"),
            Map.entry("RENDIMENTO_CDB", "id"),
            Map.entry("TRANSFERENCIA_DEBITO", "idOrigem"),
            Map.entry("TRANSFERENCIA_CREDITO", "idDestino"),
            Map.entry("TRANSFERENCIA_FALHOU", "idOrigem"),
            Map.entry("TRANSFERENCIA_CONFIRMADA", "idOrigem"),
            Map.entry("TRANSFERENCIA_ESTORNADA", "idOrigem"),
            Map.entry("TRANSFERENCIA_CREDITO_REMOTO", "idConta"),
            Map.entry("2PC_VOTO_SIM", "idConta"),
            Map.entry("2PC_VOTO_NAO", "idConta"),
            Map.entry("2PC_COMMIT_APLICADO", "idConta"),
            Map.entry("2PC_ABORT_APLICADO", "idConta")
    );

    private final String nomeAgencia;
    private final Path caminhoArquivo;
    private final List<Map<String, Object>> eventosEmMemoria = new ArrayList<>();

    public RegistroEventos(@Value("${agencia.id}") String idAgencia, ObjectMapper json) throws IOException {
        this.nomeAgencia = "agencia-" + idAgencia;
        Files.createDirectories(AgenciasConfig.DATA_DIR);
        this.caminhoArquivo = AgenciasConfig.DATA_DIR.resolve("eventos-" + nomeAgencia + ".jsonl");
        carregarEventosAnteriores(json);
    }

    /** Relê o log do disco, para o histórico das contas continuar disponível depois de um reinício. */
    private void carregarEventosAnteriores(ObjectMapper json) throws IOException {
        if (!Files.exists(caminhoArquivo)) return;
        for (String linha : Files.readAllLines(caminhoArquivo, StandardCharsets.UTF_8)) {
            if (linha.isBlank()) continue;
            try {
                eventosEmMemoria.add(json.readValue(linha, new TypeReference<Map<String, Object>>() {
                }));
            } catch (IOException e) {
                // Linha cortada por uma queda no meio da escrita: ignora só ela
            }
        }
    }

    public synchronized Map<String, Object> registrar(String tipo, int[] timestampVetorial, Map<String, Object> detalhes) {
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("agencia", nomeAgencia);
        evento.put("tipo", tipo);
        evento.put("timestampVetorial", Arrays.stream(timestampVetorial).boxed().toList());
        evento.put("horaParede", Instant.now().toString());
        evento.put("detalhes", detalhes);

        String linha = paraJson(evento);
        try (FileWriter writer = new FileWriter(caminhoArquivo.toFile(), StandardCharsets.UTF_8, true)) {
            writer.write(linha + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Falha ao gravar log de eventos", e);
        }
        eventosEmMemoria.add(evento);
        System.out.println("[Vetor " + Arrays.toString(timestampVetorial) + "] " + tipo + " " + detalhes);
        return evento;
    }

    public synchronized List<Map<String, Object>> eventosDaConta(int idConta, int limite) {
        List<Map<String, Object>> resultado = new ArrayList<>();
        for (int i = eventosEmMemoria.size() - 1; i >= 0 && resultado.size() < limite; i--) {
            Map<String, Object> evento = eventosEmMemoria.get(i);
            String campo = CAMPO_CONTA.get((String) evento.get("tipo"));
            Map<?, ?> detalhes = (Map<?, ?>) evento.get("detalhes");
            if (campo != null && Integer.valueOf(idConta).equals(detalhes.get(campo))) {
                resultado.add(evento);
            }
        }
        return resultado;
    }

    @SuppressWarnings("unchecked")
    private String paraJson(Object valor) {
        if (valor == null) {
            return "null";
        }
        if (valor instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            Map<String, Object> mapa = (Map<String, Object>) valor;
            boolean primeiro = true;
            for (Map.Entry<String, Object> entrada : mapa.entrySet()) {
                if (!primeiro) sb.append(",");
                sb.append("\"").append(entrada.getKey()).append("\":");
                sb.append(paraJson(entrada.getValue()));
                primeiro = false;
            }
            sb.append("}");
            return sb.toString();
        }
        if (valor instanceof List<?> lista) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < lista.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(paraJson(lista.get(i)));
            }
            return sb.append("]").toString();
        }
        if (valor instanceof Number) {
            return valor.toString();
        }
        String texto = valor.toString().replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + texto + "\"";
    }
}
