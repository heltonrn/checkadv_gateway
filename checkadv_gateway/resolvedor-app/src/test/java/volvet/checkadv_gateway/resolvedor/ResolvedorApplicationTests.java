package volvet.checkadv_gateway.resolvedor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import volvet.checkadv_gateway.resolvedor.roteamento.FonteRoteamento;

/**
 * Sem banco nem segredo: o contexto precisa subir sozinho. A fonte do roteamento é
 * simulada para o teste não tentar abrir conexão com o banco do Gateway.
 */
@SpringBootTest(properties = "app.link.intervalo-roteamento=1h")
class ResolvedorApplicationTests {

    @MockitoBean
    FonteRoteamento fonte;

    @Test
    void contextoSobe() {
    }
}
