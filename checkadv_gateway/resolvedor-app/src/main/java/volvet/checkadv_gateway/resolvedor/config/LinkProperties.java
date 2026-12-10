package volvet.checkadv_gateway.resolvedor.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param habilitado          liga as rotas /v/** e a leitura do roteamento
 * @param timeoutConexao      tempo máximo para conectar na instância
 * @param timeoutLeitura      tempo máximo de espera pela resposta da instância
 * @param intervaloRoteamento de quanto em quanto tempo o mapa prefixo → instância é relido
 * @param corpoMaximoBytes    maior corpo aceito no POST de confirmação
 * @param respostaMaximaBytes maior resposta aceita da instância (acima disso: "indisponível")
 */
@ConfigurationProperties("app.link")
public record LinkProperties(
        @DefaultValue("true") boolean habilitado,
        @DefaultValue("2s") Duration timeoutConexao,
        @DefaultValue("5s") Duration timeoutLeitura,
        @DefaultValue("45s") Duration intervaloRoteamento,
        @DefaultValue("2048") int corpoMaximoBytes,
        @DefaultValue("1048576") int respostaMaximaBytes) {
}
