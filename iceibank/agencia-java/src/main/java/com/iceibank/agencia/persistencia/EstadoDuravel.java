package com.iceibank.agencia.persistencia;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iceibank.agencia.config.AgenciasConfig;
import com.iceibank.agencia.model.Conta;
import com.iceibank.agencia.twopc.Coordenacao;
import com.iceibank.agencia.twopc.Participacao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class EstadoDuravel {

    record Arquivo(List<Conta> contas, Map<String, Coordenacao> coordenacoes,
                   Map<String, Participacao> participacoes) {
    }

    private final int idAgencia;
    private final Path caminho;
    private final Path temporario;
    private final ObjectMapper json;

    private final Map<Integer, Conta> contas = new ConcurrentHashMap<>();
    private final Map<String, Coordenacao> coordenacoes = new ConcurrentHashMap<>();
    private final Map<String, Participacao> participacoes = new ConcurrentHashMap<>();

    public EstadoDuravel(@Value("${agencia.id}") int idAgencia, ObjectMapper json) throws IOException {
        this.idAgencia = idAgencia;
        this.json = json;
        Files.createDirectories(AgenciasConfig.DATA_DIR);
        this.caminho = AgenciasConfig.DATA_DIR.resolve("estado-agencia-" + idAgencia + ".json");
        this.temporario = AgenciasConfig.DATA_DIR.resolve("estado-agencia-" + idAgencia + ".json.tmp");
        carregar();
    }

    private void carregar() throws IOException {
        if (!Files.exists(caminho)) return;
        Arquivo arquivo = json.readValue(caminho.toFile(), new TypeReference<>() {
        });
        if (arquivo.contas() != null) arquivo.contas().forEach(c -> contas.put(c.getId(), c));
        if (arquivo.coordenacoes() != null) coordenacoes.putAll(arquivo.coordenacoes());
        if (arquivo.participacoes() != null) participacoes.putAll(arquivo.participacoes());
        System.out.println("[Agência " + idAgencia + "] estado carregado de " + caminho + ": " + contas.size() + " conta(s)");
    }

    public synchronized void salvar() {
        Arquivo arquivo = new Arquivo(List.copyOf(contas.values()), new LinkedHashMap<>(coordenacoes),
                new LinkedHashMap<>(participacoes));
        try {
            byte[] bytes = json.writeValueAsBytes(arquivo);
            try (FileChannel canal = FileChannel.open(temporario, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                canal.write(ByteBuffer.wrap(bytes));
                canal.force(true);
            }
            Files.move(temporario, caminho, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar o estado da agência", e);
        }
    }

    public int getIdAgencia() {
        return idAgencia;
    }

    public Map<Integer, Conta> getContas() {
        return contas;
    }

    public Map<String, Coordenacao> getCoordenacoes() {
        return coordenacoes;
    }

    public Map<String, Participacao> getParticipacoes() {
        return participacoes;
    }
}
