package volvet.checkadv_gateway.resolvedor.proxy;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import volvet.checkadv_gateway.contrato.link.FormatoTokenLink;
import volvet.checkadv_gateway.resolvedor.config.LinkProperties;
import volvet.checkadv_gateway.resolvedor.proxy.ProxyInstancia.InstanciaIndisponivelException;
import volvet.checkadv_gateway.resolvedor.proxy.ProxyInstancia.Pedido;
import volvet.checkadv_gateway.resolvedor.proxy.ProxyInstancia.Resposta;
import volvet.checkadv_gateway.resolvedor.roteamento.MapaRoteamento;
import volvet.checkadv_gateway.resolvedor.roteamento.Rota;
import volvet.checkadv_gateway.resolvedor.web.PaginasFixas;

/**
 * As duas únicas rotas de negócio do Resolvedor. Não há lógica de verificação aqui: o
 * Resolvedor confere o formato, acha o grupo pelos 4 primeiros caracteres e repassa à
 * instância, que é quem conhece a comunicação.
 *
 * O token é credencial: nunca vai para o log. Registra-se só o prefixo (que não é
 * segredo) e o resultado.
 */
@RestController
@ConditionalOnProperty(name = "app.link.habilitado", havingValue = "true", matchIfMissing = true)
public class LinkController {

    private static final Logger log = LoggerFactory.getLogger(LinkController.class);
    private static final String FORMULARIO = "application/x-www-form-urlencoded";

    private final MapaRoteamento mapa;
    private final ProxyInstancia proxy;
    private final LinkProperties props;

    public LinkController(MapaRoteamento mapa, ProxyInstancia proxy, LinkProperties props) {
        this.mapa = mapa;
        this.proxy = proxy;
        this.props = props;
    }

    /** Página de verificação. Só exibe: leitores de link e pré-visualizações também chegam aqui. */
    @GetMapping("/v/{token}")
    public ResponseEntity<byte[]> ver(@PathVariable String token, HttpServletRequest request) {
        return encaminhar(token, "GET", "", null, null, request);
    }

    /** Confirmação explícita do cliente (formulário da página de verificação). */
    @PostMapping("/v/{token}/confirmar")
    public ResponseEntity<byte[]> confirmar(@PathVariable String token, HttpServletRequest request) throws IOException {
        String tipo = request.getContentType();
        if (tipo == null || !tipo.toLowerCase(Locale.ROOT).startsWith(FORMULARIO)) {
            return ResponseEntity.status(415).build();
        }
        int maximo = props.corpoMaximoBytes();
        if (request.getContentLengthLong() > maximo) {
            return ResponseEntity.status(413).build();
        }
        byte[] corpo = request.getInputStream().readNBytes(maximo + 1);
        if (corpo.length > maximo) {
            return ResponseEntity.status(413).build();
        }
        return encaminhar(token, "POST", "/confirmar", FORMULARIO, corpo, request);
    }

    private ResponseEntity<byte[]> encaminhar(String token, String metodo, String sufixo, String contentType,
                                              byte[] corpo, HttpServletRequest request) {
        Optional<String> prefixo = FormatoTokenLink.prefixoDe(token);
        if (prefixo.isEmpty()) {
            log.info("link resultado=FORMATO_INVALIDO");
            return PaginasFixas.invalido();
        }
        Optional<Rota> rota = mapa.buscar(prefixo.get());
        if (rota.isEmpty()) {
            log.info("link prefixo={} resultado=PREFIXO_DESCONHECIDO", prefixo.get());
            return PaginasFixas.invalido();
        }
        if (!rota.get().ativo()) {
            log.info("link prefixo={} resultado=GRUPO_INATIVO", prefixo.get());
            return PaginasFixas.invalido();
        }

        // Token já validado pelo formato: só letras, dígitos, "-" e "_".
        Pedido pedido = new Pedido(metodo, "/v/" + token + sufixo, cabecalhosParaInstancia(request), contentType, corpo);
        Resposta resposta;
        try {
            resposta = proxy.repassar(rota.get(), pedido);
        } catch (InstanciaIndisponivelException e) {
            log.warn("link prefixo={} resultado=INSTANCIA_INDISPONIVEL motivo={}", prefixo.get(), e.getMessage());
            return PaginasFixas.indisponivel();
        }

        int status = resposta.status();
        if (status >= 500) {
            log.warn("link prefixo={} resultado=ERRO_DA_INSTANCIA status={}", prefixo.get(), status);
            return PaginasFixas.indisponivel();
        }
        if (status >= 300 && status < 400 && status != 304 && resposta.location().isEmpty()) {
            log.warn("link prefixo={} resultado=REDIRECT_RECUSADO status={}", prefixo.get(), status);
            return PaginasFixas.indisponivel();
        }

        HttpHeaders cabecalhos = new HttpHeaders();
        resposta.cabecalhos().forEach(cabecalhos::set);
        resposta.location().ifPresent(l -> cabecalhos.set(HttpHeaders.LOCATION, l));
        log.info("link prefixo={} resultado=REPASSADO metodo={} status={}", prefixo.get(), metodo, status);
        return ResponseEntity.status(status).headers(cabecalhos).body(resposta.corpo());
    }

    /** Só a lista de permissão, mais o IP e o esquema vistos pelo Resolvedor (nunca os enviados pelo cliente). */
    private static Map<String, String> cabecalhosParaInstancia(HttpServletRequest request) {
        Map<String, String> cabecalhos = new LinkedHashMap<>();
        for (String nome : CabecalhosProxy.DE_ENTRADA) {
            String valor = request.getHeader(nome);
            if (valor != null && !valor.isBlank()) {
                cabecalhos.put(nome, valor);
            }
        }
        cabecalhos.put(CabecalhosProxy.FORWARDED_FOR, request.getRemoteAddr());
        cabecalhos.put(CabecalhosProxy.FORWARDED_PROTO, request.getScheme());
        return cabecalhos;
    }
}
