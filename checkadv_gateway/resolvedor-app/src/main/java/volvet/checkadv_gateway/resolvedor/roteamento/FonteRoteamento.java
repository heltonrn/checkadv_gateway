package volvet.checkadv_gateway.resolvedor.roteamento;

import java.util.List;

/**
 * De onde vem a tabela prefixo → instância. Hoje é a view {@code v_roteamento} do banco do
 * Gateway; a interface existe para trocar a fonte (ex.: uma rota interna do Gateway) sem
 * mexer no restante.
 */
public interface FonteRoteamento {

    /** Todas as linhas, ativas ou não. Falha de leitura sai como exceção. */
    List<Linha> carregar();

    /** Linha crua, ainda sem validação. */
    record Linha(String prefixo, String baseUrlInterna, boolean ativo) {
    }
}
