package volvet.checkadv_gateway.resolvedor.roteamento;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;

import volvet.checkadv_gateway.contrato.link.FormatoTokenLink;

/**
 * Destino de um grupo: {@code base} é só esquema + host + porta, já validado.
 */
public record Rota(String prefixo, URI base, boolean ativo) {

    /**
     * Valida uma linha da fonte. Só aceita prefixo no formato do contrato e URL
     * {@code http(s)://host[:porta]}, sem usuário, caminho, query ou fragmento: o caminho
     * quem monta é o Resolvedor, nunca a tabela nem a requisição.
     */
    public static Optional<Rota> de(FonteRoteamento.Linha linha) {
        if (linha == null || !FormatoTokenLink.prefixoValido(linha.prefixo()) || linha.baseUrlInterna() == null) {
            return Optional.empty();
        }
        try {
            URI u = new URI(linha.baseUrlInterna().trim());
            String esquema = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            boolean esquemaOk = esquema.equals("http") || esquema.equals("https");
            boolean caminhoOk = u.getRawPath() == null || u.getRawPath().isEmpty() || u.getRawPath().equals("/");
            if (!esquemaOk || u.getHost() == null || u.getRawUserInfo() != null || u.getRawQuery() != null
                    || u.getRawFragment() != null || !caminhoOk) {
                return Optional.empty();
            }
            URI base = new URI(esquema, null, u.getHost(), u.getPort(), null, null, null);
            return Optional.of(new Rota(linha.prefixo(), base, linha.ativo()));
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }
}
