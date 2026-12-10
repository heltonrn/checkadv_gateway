package volvet.checkadv_gateway.resolvedor.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;

import org.junit.jupiter.api.Test;

class CabecalhosProxyTest {

    private static final URI BASE = URI.create("http://instancia-g001:8080");
    private static final String TOKEN = "A1B2q8Zr0kT3vYw9LmNpXc4dEe";

    @Test
    void aceitaCaminhoDeLinkRelativoOuComABaseInterna() {
        assertThat(CabecalhosProxy.localSeguro("/v/" + TOKEN, BASE)).contains("/v/" + TOKEN);
        assertThat(CabecalhosProxy.localSeguro("/v/" + TOKEN + "/confirmar", BASE)).contains("/v/" + TOKEN + "/confirmar");
        assertThat(CabecalhosProxy.localSeguro("http://instancia-g001:8080/v/" + TOKEN, BASE)).contains("/v/" + TOKEN);
    }

    @Test
    void recusaQualquerOutroDestino() {
        assertThat(CabecalhosProxy.localSeguro(null, BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro(" ", BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("https://exemplo.invalid/v/" + TOKEN, BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("//exemplo.invalid/v/" + TOKEN, BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("http://instancia-g001:8080.exemplo.invalid/v/" + TOKEN, BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("/login", BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("/v/" + TOKEN + "?proximo=https://exemplo.invalid", BASE)).isEmpty();
        assertThat(CabecalhosProxy.localSeguro("/v/curto", BASE)).isEmpty();
    }
}
