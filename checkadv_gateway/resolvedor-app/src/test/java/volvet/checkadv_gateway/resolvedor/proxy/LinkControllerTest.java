package volvet.checkadv_gateway.resolvedor.proxy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import volvet.checkadv_gateway.resolvedor.config.ResolvedorConfig;
import volvet.checkadv_gateway.resolvedor.proxy.InstanciaFalsa.Recebido;
import volvet.checkadv_gateway.resolvedor.roteamento.FonteRoteamento;
import volvet.checkadv_gateway.resolvedor.roteamento.FonteRoteamento.Linha;
import volvet.checkadv_gateway.resolvedor.roteamento.MapaRoteamento;
import volvet.checkadv_gateway.resolvedor.web.FiltroCabecalhosSeguranca;

/**
 * Resolvedor de ponta a ponta, sem banco: a fonte do roteamento é simulada e a instância
 * do grupo é um servidor HTTP local de verdade, para o proxy fazer chamadas reais.
 */
@WebMvcTest(controllers = LinkController.class, properties = {
        "app.link.timeout-conexao=500ms",
        "app.link.timeout-leitura=500ms",
        "app.link.intervalo-roteamento=1h"})
@Import({ResolvedorConfig.class, MapaRoteamento.class, ProxyInstancia.class})
class LinkControllerTest {

    private static final String SEGREDO = "q8Zr0kT3vYw9LmNpXc4dEe";
    private static final String TOKEN = "A1B2" + SEGREDO;

    @Autowired
    MockMvc mvc;
    @Autowired
    MapaRoteamento mapa;
    @MockitoBean
    FonteRoteamento fonte;

    InstanciaFalsa instancia;

    @BeforeEach
    void preparar() throws IOException {
        instancia = new InstanciaFalsa();
        rotear(new Linha("A1B2", instancia.url(), true), new Linha("C3D4", instancia.url(), false));
    }

    @AfterEach
    void encerrar() {
        instancia.parar();
    }

    private void rotear(Linha... linhas) {
        when(fonte.carregar()).thenReturn(List.of(linhas));
        mapa.atualizar();
    }

    @Test
    void tokenValidoChegaNaInstanciaDoGrupo() throws Exception {
        mvc.perform(get("/v/" + TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string("<p>pagina da instancia</p>"));

        assertThat(instancia.recebidos()).hasSize(1);
        Recebido r = instancia.recebidos().get(0);
        assertThat(r.metodo()).isEqualTo("GET");
        assertThat(r.caminho()).isEqualTo("/v/" + TOKEN);
    }

    @Test
    void confirmacaoRepassaCorpoEDevolveORedirect() throws Exception {
        instancia.responder(303, Map.of("Location", "/v/" + TOKEN), "");

        mvc.perform(post("/v/" + TOKEN + "/confirmar")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("confirmar=sim"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/v/" + TOKEN));

        Recebido r = instancia.recebidos().get(0);
        assertThat(r.metodo()).isEqualTo("POST");
        assertThat(r.caminho()).isEqualTo("/v/" + TOKEN + "/confirmar");
        assertThat(r.corpoTexto()).isEqualTo("confirmar=sim");
        assertThat(r.header("Content-Type")).startsWith("application/x-www-form-urlencoded");
    }

    @Test
    void formatoInvalidoPrefixoDesconhecidoEGrupoInativoRespondemIgual() throws Exception {
        MockHttpServletResponse formato = mvc.perform(get("/v/curto")).andReturn().getResponse();
        MockHttpServletResponse desconhecido = mvc.perform(get("/v/ZZZZ" + SEGREDO)).andReturn().getResponse();
        MockHttpServletResponse inativo = mvc.perform(get("/v/C3D4" + SEGREDO)).andReturn().getResponse();

        assertThat(formato.getStatus()).isEqualTo(404);
        assertThat(formato.getContentAsString(StandardCharsets.UTF_8)).contains("Código de verificação inválido");
        for (MockHttpServletResponse outra : List.of(desconhecido, inativo)) {
            assertThat(outra.getStatus()).isEqualTo(formato.getStatus());
            assertThat(outra.getContentType()).isEqualTo(formato.getContentType());
            assertThat(outra.getContentAsByteArray()).isEqualTo(formato.getContentAsByteArray());
        }
        assertThat(instancia.recebidos()).isEmpty();
    }

    @Test
    void instanciaForaDoArMostraIndisponivel() throws Exception {
        int portaFechada;
        try (ServerSocket s = new ServerSocket(0)) {
            portaFechada = s.getLocalPort();
        }
        rotear(new Linha("A1B2", "http://127.0.0.1:" + portaFechada, true));

        MockHttpServletResponse r = mvc.perform(get("/v/" + TOKEN)).andReturn().getResponse();

        assertThat(r.getStatus()).isEqualTo(503);
        assertThat(r.getContentAsString(StandardCharsets.UTF_8)).contains("Verificação indisponível");
    }

    @Test
    void instanciaLentaMostraIndisponivel() throws Exception {
        instancia.atrasar(2500);

        mvc.perform(get("/v/" + TOKEN)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void erroInternoDaInstanciaNaoVaza() throws Exception {
        instancia.responder(500, Map.of("Content-Type", "text/html"), "stack trace interno");

        MockHttpServletResponse r = mvc.perform(get("/v/" + TOKEN)).andReturn().getResponse();

        assertThat(r.getStatus()).isEqualTo(503);
        assertThat(r.getContentAsString(StandardCharsets.UTF_8))
                .contains("Verificação indisponível")
                .doesNotContain("stack trace");
    }

    @Test
    void cabecalhosSensiveisNaoPassamEOsDeSegurancaVoltam() throws Exception {
        instancia.responder(200, Map.of("Content-Type", "text/html", "Set-Cookie", "sessao=1"), "ok");

        mvc.perform(get("/v/" + TOKEN)
                        .header("Cookie", "a=b")
                        .header("Authorization", "Bearer x")
                        .header("X-Forwarded-For", "1.2.3.4")
                        .header("Accept-Language", "pt-BR"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", FiltroCabecalhosSeguranca.CSP));

        Recebido r = instancia.recebidos().get(0);
        assertThat(r.header("Cookie")).isNull();
        assertThat(r.header("Authorization")).isNull();
        assertThat(r.header("Accept-Language")).isEqualTo("pt-BR");
        assertThat(r.header("X-Forwarded-For")).isEqualTo("127.0.0.1");
        assertThat(r.header("X-Forwarded-Proto")).isEqualTo("http");
    }

    @Test
    void mapaContinuaValendoQuandoALeituraFalha() throws Exception {
        when(fonte.carregar()).thenThrow(new IllegalStateException("banco fora do ar"));
        mapa.atualizar();

        mvc.perform(get("/v/" + TOKEN)).andExpect(status().isOk());
    }

    @Test
    void outrosCaminhosEMetodosRespondem404SemCorpo() throws Exception {
        mvc.perform(get("/")).andExpect(status().isNotFound()).andExpect(content().string(""));
        mvc.perform(get("/v")).andExpect(status().isNotFound()).andExpect(content().string(""));
        mvc.perform(get("/v/" + TOKEN + "/outro")).andExpect(status().isNotFound()).andExpect(content().string(""));
        mvc.perform(get("/v/" + TOKEN + "/confirmar")).andExpect(status().isNotFound()).andExpect(content().string(""));
        mvc.perform(post("/v/" + TOKEN)).andExpect(status().isNotFound()).andExpect(content().string(""));
        mvc.perform(delete("/v/" + TOKEN)).andExpect(status().isNotFound()).andExpect(content().string(""));

        assertThat(instancia.recebidos()).isEmpty();
    }

    @Test
    void confirmacaoGrandeOuDeOutroTipoERecusada() throws Exception {
        mvc.perform(post("/v/" + TOKEN + "/confirmar")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("a=" + "x".repeat(3000)))
                .andExpect(status().is(413));
        mvc.perform(post("/v/" + TOKEN + "/confirmar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is(415));

        assertThat(instancia.recebidos()).isEmpty();
    }

    @Test
    void redirectComUrlInternaViraCaminhoEParaForaERecusado() throws Exception {
        instancia.responder(303, Map.of("Location", instancia.url() + "/v/" + TOKEN), "");
        mvc.perform(post("/v/" + TOKEN + "/confirmar")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("confirmar=sim"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/v/" + TOKEN));

        instancia.responder(302, Map.of("Location", "https://exemplo.invalid/golpe"), "");
        mvc.perform(get("/v/" + TOKEN))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    void tokenNuncaApareceNoLog() throws Exception {
        Logger raiz = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> capturados = new ListAppender<>();
        capturados.start();
        raiz.addAppender(capturados);
        try {
            mvc.perform(get("/v/" + TOKEN));
            mvc.perform(get("/v/ZZZZ" + SEGREDO));
            mvc.perform(get("/v/C3D4" + SEGREDO));
            mvc.perform(get("/v/" + SEGREDO));
        } finally {
            raiz.detachAppender(capturados);
        }

        assertThat(capturados.list).isNotEmpty();
        assertThat(capturados.list).allSatisfy(e -> assertThat(e.getFormattedMessage()).doesNotContain(SEGREDO));
    }
}
