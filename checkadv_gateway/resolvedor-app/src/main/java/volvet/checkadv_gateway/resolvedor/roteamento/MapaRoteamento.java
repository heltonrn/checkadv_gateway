package volvet.checkadv_gateway.resolvedor.roteamento;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import volvet.checkadv_gateway.resolvedor.config.LinkProperties;

/**
 * Mapa prefixo → instância, em memória. É relido da fonte a cada
 * {@code app.link.intervalo-roteamento}; se a leitura falhar, o último mapa continua valendo,
 * para o Resolvedor seguir atendendo com o banco fora do ar.
 */
@Component
public class MapaRoteamento {

    private static final Logger log = LoggerFactory.getLogger(MapaRoteamento.class);

    private final FonteRoteamento fonte;
    private final LinkProperties props;

    private volatile Map<String, Rota> rotas = Map.of();
    private volatile boolean carregado;
    private ScheduledExecutorService agendador;

    public MapaRoteamento(FonteRoteamento fonte, LinkProperties props) {
        this.fonte = fonte;
        this.props = props;
    }

    @PostConstruct
    void iniciar() {
        if (!props.habilitado()) {
            return;
        }
        agendador = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "roteamento");
            t.setDaemon(true);
            return t;
        });
        long intervalo = Math.max(1000, props.intervaloRoteamento().toMillis());
        // Primeira carga em segundo plano: banco fora do ar não impede a aplicação de subir.
        agendador.scheduleWithFixedDelay(this::atualizar, 0, intervalo, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void encerrar() {
        if (agendador != null) {
            agendador.shutdownNow();
        }
    }

    /** Relê a fonte. Nunca lança: em caso de falha, mantém o mapa atual. */
    public synchronized void atualizar() {
        try {
            Map<String, Rota> novo = new HashMap<>();
            int ignoradas = 0;
            for (FonteRoteamento.Linha linha : fonte.carregar()) {
                Optional<Rota> rota = Rota.de(linha);
                if (rota.isPresent()) {
                    novo.put(rota.get().prefixo(), rota.get());
                } else {
                    ignoradas++;
                }
            }
            if (ignoradas > 0) {
                log.warn("Roteamento: {} linha(s) ignorada(s) por prefixo ou URL interna inválidos", ignoradas);
            }
            if (!carregado || novo.size() != rotas.size()) {
                log.info("Roteamento carregado: {} grupo(s)", novo.size());
            }
            rotas = Map.copyOf(novo);
            carregado = true;
        } catch (RuntimeException e) {
            log.warn("Falha ao ler o roteamento; mantendo o último mapa ({} grupo(s)): {}", rotas.size(), e.toString());
        }
    }

    /** Rota do prefixo, ativa ou não; vazio se o prefixo é desconhecido. */
    public Optional<Rota> buscar(String prefixo) {
        return Optional.ofNullable(rotas.get(prefixo));
    }

    /** Verdadeiro depois da primeira leitura bem-sucedida da fonte. */
    public boolean carregado() {
        return carregado;
    }
}
