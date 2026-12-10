package volvet.checkadv_gateway.resolvedor.proxy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

/** Faz o papel da instância do CheckADV atrás do Resolvedor (servidor HTTP do JDK). */
class InstanciaFalsa {

    record Recebido(String metodo, String caminho, Map<String, String> headers, byte[] corpo) {
        String header(String nome) {
            return headers.get(nome.toLowerCase());
        }

        String corpoTexto() {
            return new String(corpo, StandardCharsets.UTF_8);
        }
    }

    private final HttpServer servidor;
    private final List<Recebido> recebidos = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile Map<String, String> cabecalhos = Map.of("Content-Type", "text/html;charset=UTF-8");
    private volatile byte[] corpo = "<p>pagina da instancia</p>".getBytes(StandardCharsets.UTF_8);
    private volatile long atrasoMs;

    InstanciaFalsa() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            byte[] recebido = troca.getRequestBody().readAllBytes();
            Map<String, String> headers = new HashMap<>();
            troca.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(), v.get(0)));
            recebidos.add(new Recebido(troca.getRequestMethod(), troca.getRequestURI().getRawPath(), headers, recebido));
            if (atrasoMs > 0) {
                try {
                    Thread.sleep(atrasoMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            cabecalhos.forEach((k, v) -> troca.getResponseHeaders().set(k, v));
            byte[] resposta = corpo;
            if (resposta.length == 0) {
                troca.sendResponseHeaders(status, -1);
            } else {
                troca.sendResponseHeaders(status, resposta.length);
                try (OutputStream saida = troca.getResponseBody()) {
                    saida.write(resposta);
                }
            }
            troca.close();
        });
        servidor.start();
    }

    /** Base no formato que a tabela de roteamento guarda: esquema + host + porta. */
    String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    void responder(int status, Map<String, String> cabecalhos, String corpo) {
        this.status = status;
        this.cabecalhos = Map.copyOf(cabecalhos);
        this.corpo = corpo.getBytes(StandardCharsets.UTF_8);
    }

    void atrasar(long ms) {
        this.atrasoMs = ms;
    }

    List<Recebido> recebidos() {
        return recebidos;
    }

    void parar() {
        servidor.stop(0);
    }
}
