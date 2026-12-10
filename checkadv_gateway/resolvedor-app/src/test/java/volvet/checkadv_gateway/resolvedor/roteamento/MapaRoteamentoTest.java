package volvet.checkadv_gateway.resolvedor.roteamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import volvet.checkadv_gateway.resolvedor.config.LinkProperties;
import volvet.checkadv_gateway.resolvedor.roteamento.FonteRoteamento.Linha;

/** Sem Spring: validação das linhas e preservação do mapa quando a fonte falha. */
class MapaRoteamentoTest {

    private static final LinkProperties PROPS = new LinkProperties(true, Duration.ofSeconds(2),
            Duration.ofSeconds(5), Duration.ofSeconds(45), 2048, 1_048_576);

    @Test
    void aceitaSoEsquemaHostEPorta() {
        assertThat(Rota.de(new Linha("A1B2", "http://instancia-g001:8080", true)))
                .hasValueSatisfying(r -> assertThat(r.base()).hasToString("http://instancia-g001:8080"));
        assertThat(Rota.de(new Linha("A1B2", "HTTPS://instancia.interna/", true)))
                .hasValueSatisfying(r -> assertThat(r.base()).hasToString("https://instancia.interna"));

        assertThat(Rota.de(new Linha("A1B2", "ftp://instancia", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "http://instancia/caminho", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "http://usuario:senha@instancia", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "http://instancia?x=1", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "http://instancia#x", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "instancia:8080", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", "não é url", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2", null, true))).isEmpty();
        assertThat(Rota.de(new Linha("A1", "http://instancia", true))).isEmpty();
        assertThat(Rota.de(new Linha("A1B2C", "http://instancia", true))).isEmpty();
    }

    @Test
    void ignoraLinhasInvalidasEGuardaAsDemais() {
        MapaRoteamento mapa = new MapaRoteamento(() -> List.of(
                new Linha("A1B2", "http://instancia-g001:8080", true),
                new Linha("C3D4", "http://instancia-g002:8080", false),
                new Linha("E5F6", "http://instancia/caminho", true)), PROPS);

        assertThat(mapa.carregado()).isFalse();
        mapa.atualizar();

        assertThat(mapa.carregado()).isTrue();
        assertThat(mapa.buscar("A1B2")).hasValueSatisfying(r -> assertThat(r.ativo()).isTrue());
        assertThat(mapa.buscar("C3D4")).hasValueSatisfying(r -> assertThat(r.ativo()).isFalse());
        assertThat(mapa.buscar("E5F6")).isEmpty();
        assertThat(mapa.buscar("a1b2")).isEmpty();
    }

    @Test
    void mantemOUltimoMapaQuandoAFonteFalha() {
        AtomicReference<List<Linha>> linhas = new AtomicReference<>(
                List.of(new Linha("A1B2", "http://instancia-g001:8080", true)));
        MapaRoteamento mapa = new MapaRoteamento(() -> {
            List<Linha> atual = linhas.get();
            if (atual == null) {
                throw new IllegalStateException("banco fora do ar");
            }
            return atual;
        }, PROPS);
        mapa.atualizar();

        linhas.set(null);
        mapa.atualizar();
        assertThat(mapa.buscar("A1B2")).isPresent();

        linhas.set(List.of(new Linha("C3D4", "http://instancia-g002:8080", true)));
        mapa.atualizar();
        assertThat(mapa.buscar("A1B2")).isEmpty();
        assertThat(mapa.buscar("C3D4")).isPresent();
    }

    @Test
    void semCargaNenhumPrefixoEConhecido() {
        MapaRoteamento mapa = new MapaRoteamento(() -> {
            throw new IllegalStateException("banco fora do ar");
        }, PROPS);
        mapa.atualizar();

        assertThat(mapa.carregado()).isFalse();
        assertThat(mapa.buscar("A1B2")).isEmpty();
    }
}
