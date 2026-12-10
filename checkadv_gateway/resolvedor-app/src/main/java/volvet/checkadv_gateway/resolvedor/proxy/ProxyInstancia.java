package volvet.checkadv_gateway.resolvedor.proxy;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;

import org.springframework.stereotype.Component;

import volvet.checkadv_gateway.resolvedor.config.LinkProperties;
import volvet.checkadv_gateway.resolvedor.roteamento.Rota;

/**
 * Chamada à instância do grupo com o {@code HttpClient} do JDK. Não segue redirects, não
 * guarda cookies e só envia os cabeçalhos que recebe prontos de quem chama.
 */
@Component
public class ProxyInstancia {

    /**
     * @param caminho     caminho já montado pelo Resolvedor ({@code /v/{token}[/confirmar]})
     * @param cabecalhos  cabeçalhos a enviar, já filtrados
     * @param contentType só no POST
     * @param corpo       só no POST
     */
    public record Pedido(String metodo, String caminho, Map<String, String> cabecalhos, String contentType, byte[] corpo) {
    }

    /** @param location já saneado por {@link CabecalhosProxy#localSeguro} */
    public record Resposta(int status, Map<String, String> cabecalhos, Optional<String> location, byte[] corpo) {
    }

    /** A instância não respondeu, demorou demais ou respondeu algo que não dá para repassar. */
    public static class InstanciaIndisponivelException extends Exception {
        private static final long serialVersionUID = 1L;

        public InstanciaIndisponivelException(String motivo) {
            super(motivo);
        }
    }

    private static final long MARGEM_MS = 500;

    private final LinkProperties props;
    private final HttpClient cliente;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public ProxyInstancia(LinkProperties props) {
        this.props = props;
        this.cliente = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(props.timeoutConexao())
                .build();
    }

    @PreDestroy
    void encerrar() {
        executor.shutdownNow();
        cliente.shutdownNow();
    }

    public Resposta repassar(Rota rota, Pedido pedido) throws InstanciaIndisponivelException {
        HttpRequest requisicao = montar(rota, pedido);
        // O timeout do HttpRequest cobre até os cabeçalhos da resposta; o limite total abaixo
        // cobre também a leitura do corpo.
        long limite = props.timeoutConexao().toMillis() + props.timeoutLeitura().toMillis() + MARGEM_MS;
        Future<Resposta> futuro = executor.submit(() -> chamar(rota, requisicao));
        try {
            return futuro.get(limite, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            futuro.cancel(true);
            throw new InstanciaIndisponivelException("tempo esgotado");
        } catch (ExecutionException e) {
            Throwable causa = e.getCause() == null ? e : e.getCause();
            throw new InstanciaIndisponivelException(causa.getClass().getSimpleName());
        } catch (InterruptedException e) {
            futuro.cancel(true);
            Thread.currentThread().interrupt();
            throw new InstanciaIndisponivelException("interrompido");
        }
    }

    private HttpRequest montar(Rota rota, Pedido pedido) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(rota.base() + pedido.caminho()))
                .timeout(props.timeoutLeitura());
        pedido.cabecalhos().forEach((nome, valor) -> {
            try {
                b.header(nome, valor);
            } catch (IllegalArgumentException e) {
                // valor que o cliente HTTP não aceita: fica de fora
            }
        });
        if ("POST".equals(pedido.metodo())) {
            b.header("Content-Type", pedido.contentType());
            b.POST(HttpRequest.BodyPublishers.ofByteArray(pedido.corpo() == null ? new byte[0] : pedido.corpo()));
        } else {
            b.GET();
        }
        return b.build();
    }

    private Resposta chamar(Rota rota, HttpRequest requisicao) throws IOException, InterruptedException {
        HttpResponse<InputStream> r = cliente.send(requisicao, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = r.body()) {
            int maximo = props.respostaMaximaBytes();
            byte[] corpo = in.readNBytes(maximo + 1);
            if (corpo.length > maximo) {
                throw new IOException("resposta acima do limite");
            }
            Map<String, String> cabecalhos = new LinkedHashMap<>();
            for (String nome : CabecalhosProxy.DE_SAIDA) {
                r.headers().firstValue(nome).ifPresent(v -> cabecalhos.put(nome, v));
            }
            Optional<String> location = r.headers().firstValue("Location")
                    .flatMap(v -> CabecalhosProxy.localSeguro(v, rota.base()));
            return new Resposta(r.statusCode(), cabecalhos, location, corpo);
        }
    }
}
