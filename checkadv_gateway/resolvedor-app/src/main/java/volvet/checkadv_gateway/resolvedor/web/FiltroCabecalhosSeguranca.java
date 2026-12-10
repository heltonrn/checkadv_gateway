package volvet.checkadv_gateway.resolvedor.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Cabeçalhos de segurança em toda resposta, inclusive erros. A página de verificação tem
 * dados de uma comunicação jurídica: não pode ficar em cache, vazar no Referer, ser
 * embutida em outro site nem carregar nada de fora.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroCabecalhosSeguranca extends OncePerRequestFilter {

    /** A página da instância é autocontida: CSS embutido, sem script e sem recurso externo. */
    public static final String CSP = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; "
            + "form-action 'self'; base-uri 'none'; frame-ancestors 'none'";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Content-Security-Policy", CSP);
        chain.doFilter(request, response);
    }
}
