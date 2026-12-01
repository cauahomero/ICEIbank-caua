package com.iceibank.agencia.auth;

import com.iceibank.agencia.config.AgenciasConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Protege as rotas que só outras agências deveriam chamar (Bully e 2PC) com o segredo compartilhado
 * no cabeçalho x-token-interno. Essas rotas não usam o JWT dos clientes (ver JwtFiltro).
 * GET /bully/lider continua público: o app Flutter consulta essa rota para mostrar a líder.
 */
@Component
public class FiltroTokenInterno extends OncePerRequestFilter {

    private static final byte[] ESPERADO = AgenciasConfig.TOKEN_INTERNO.getBytes(StandardCharsets.UTF_8);

    public static boolean rotaInterna(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri.startsWith("/2pc/")) return true;
        return uri.startsWith("/bully/") && !(uri.equals("/bully/lider") && "GET".equalsIgnoreCase(request.getMethod()));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !rotaInterna(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String recebido = request.getHeader(AgenciasConfig.CABECALHO_TOKEN_INTERNO);
        // isEqual compara em tempo constante: o tempo de resposta não revela quantos caracteres acertaram
        if (recebido == null || !MessageDigest.isEqual(recebido.getBytes(StandardCharsets.UTF_8), ESPERADO)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"erro\":\"Token interno ausente ou inválido.\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
