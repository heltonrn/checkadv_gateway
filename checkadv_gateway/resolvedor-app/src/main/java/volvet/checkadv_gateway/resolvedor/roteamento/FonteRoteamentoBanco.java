package volvet.checkadv_gateway.resolvedor.roteamento;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Lê a view {@code v_roteamento} do banco do Gateway. O usuário de banco do Resolvedor só
 * tem SELECT nessa view: é a única coisa que ele enxerga.
 */
@Component
public class FonteRoteamentoBanco implements FonteRoteamento {

    private final JdbcClient jdbc;

    public FonteRoteamentoBanco(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Linha> carregar() {
        return jdbc.sql("SELECT prefixo, base_url_interna, ativo FROM v_roteamento")
                .query((rs, n) -> new Linha(rs.getString(1), rs.getString(2), rs.getBoolean(3)))
                .list();
    }
}
