package com.iceibank.agencia.nuvem;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iceibank.agencia.log.RegistroEventos;
import com.iceibank.agencia.relogio.RelogioVetorial;
import com.iceibank.agencia.twopc.Coordenacao;
import com.iceibank.agencia.twopc.Operacao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.SnsClientBuilder;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class EventosNuvem {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final int idAgencia;
    private final RelogioVetorial relogio;
    private final RegistroEventos registro;
    private final ObjectMapper json;
    private final String topico = variavel("SNS_TOPIC_ARN", "");
    private final SnsClient cliente;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "eventos-nuvem");
        t.setDaemon(true);
        return t;
    });

    public EventosNuvem(@Value("${agencia.id}") int idAgencia, RelogioVetorial relogio, RegistroEventos registro,
                        ObjectMapper json) {
        this.idAgencia = idAgencia;
        this.relogio = relogio;
        this.registro = registro;
        this.json = json;
        this.cliente = topico.isBlank() ? null : criarCliente();
        if (cliente != null) System.out.println("[Agência " + idAgencia + "] publicando decisões do 2PC em " + topico);
    }

    private static SnsClient criarCliente() {
        SnsClientBuilder builder = SnsClient.builder()
                .httpClient(UrlConnectionHttpClient.builder()
                        .connectionTimeout(TIMEOUT)
                        .socketTimeout(TIMEOUT)
                        .build())
                .overrideConfiguration(c -> c.apiCallTimeout(TIMEOUT))
                .region(Region.of(variavel("AWS_REGION", "us-east-1")))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(
                        variavel("AWS_ACCESS_KEY_ID", "test"), variavel("AWS_SECRET_ACCESS_KEY", "test"))));
        String endpoint = variavel("AWS_ENDPOINT_URL", "");
        if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        return builder.build();
    }

    public void publicarDecisao(Coordenacao coord) {
        if (cliente == null) return;
        Operacao debito = operacao(coord, Operacao.DEBITO);
        Operacao credito = operacao(coord, Operacao.CREDITO);
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("txId", coord.txId);
        evento.put("resultado", coord.decisao);
        evento.put("idOrigem", debito.idConta());
        evento.put("idDestino", credito.idConta());
        evento.put("valor", debito.valor());
        evento.put("coordenador", idAgencia);
        evento.put("decididaEm", Instant.now().toString());
        executor.submit(() -> publicar(coord.txId, evento));
    }

    private void publicar(String txId, Map<String, Object> evento) {
        try {
            cliente.publish(p -> p.topicArn(topico).message(escrever(evento)));
            registro.registrar("NUVEM_EVENTO_PUBLICADO", relogio.eventoLocal(), Map.of("txId", txId));
        } catch (Exception e) {
            registro.registrar("NUVEM_PUBLICACAO_FALHOU", relogio.eventoLocal(),
                    Map.of("txId", txId, "erro", e.getClass().getSimpleName()));
        }
    }

    private String escrever(Map<String, Object> evento) {
        try {
            return json.writeValueAsString(evento);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Operacao operacao(Coordenacao coord, String tipo) {
        return coord.participantes.stream()
                .map(p -> p.operacao)
                .filter(o -> tipo.equals(o.tipo()))
                .findFirst()
                .orElseThrow();
    }

    private static String variavel(String nome, String padrao) {
        String valor = System.getenv(nome);
        return valor == null || valor.isBlank() ? padrao : valor.trim();
    }
}
