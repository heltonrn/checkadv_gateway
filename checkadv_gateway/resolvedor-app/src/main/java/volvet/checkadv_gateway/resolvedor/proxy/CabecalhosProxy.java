package volvet.checkadv_gateway.resolvedor.proxy;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * O que passa pelo proxy. Lista de permissão, não de bloqueio: o que não está aqui não
 * passa. Cookies, {@code Authorization}, {@code Set-Cookie} e cabeçalhos hop-by-hop ficam
 * de fora por construção.
 */
public final class CabecalhosProxy {

    /** Do navegador para a instância. */
    public static final List<String> DE_ENTRADA = List.of("Accept", "Accept-Language", "User-Agent");

    /** Da instância para o navegador ({@code Location} é tratado à parte). */
    public static final List<String> DE_SAIDA = List.of("Content-Type", "Content-Language");

    public static final String FORWARDED_FOR = "X-Forwarded-For";
    public static final String FORWARDED_PROTO = "X-Forwarded-Proto";

    private static final Pattern CAMINHO_LINK = Pattern.compile("^/v/[A-Za-z0-9_-]{26}(/confirmar)?$");

    private CabecalhosProxy() {
    }

    /**
     * {@code Location} devolvido ao navegador: só um caminho de link ({@code /v/...}).
     * Se a instância mandar a URL interna completa, a parte do host é removida; qualquer
     * outro destino é descartado, para não expor a URL interna nem redirecionar para fora.
     */
    public static Optional<String> localSeguro(String location, URI base) {
        if (location == null || location.isBlank()) {
            return Optional.empty();
        }
        String valor = location.trim();
        String inicio = base.toString();
        if (valor.regionMatches(true, 0, inicio, 0, inicio.length())) {
            valor = valor.substring(inicio.length());
        }
        return CAMINHO_LINK.matcher(valor).matches() ? Optional.of(valor) : Optional.empty();
    }
}
