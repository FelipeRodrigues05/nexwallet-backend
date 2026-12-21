package dev.labs.nexwallet.auth.security;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_CLIENT = "ROLE_CLIENT";
    public static final String ROLE_BACKOFFICE = "ROLE_BACKOFFICE";

    private final JwtTokenProvider jwtTokenProvider;

    @Value("${app.client.backoffice.id:nexwallet-backoffice}")
    private String backofficeClientId;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                DecodedJWT jwt = jwtTokenProvider.validate(token);
                NexPrincipal principal = principalOf(jwt);
                UsernamePasswordAuthenticationToken auth =
                        new UsernamePasswordAuthenticationToken(principal, null, authoritiesOf(principal));
                SecurityContextHolder.getContext().setAuthentication(auth);
                log.debug("Authenticated {} on {} {}", principal.getName(), request.getMethod(), request.getRequestURI());
            } catch (JWTVerificationException | NumberFormatException e) {
                log.warn("Invalid JWT on {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            }
        } else {
            log.debug("No Bearer token on {} {}", request.getMethod(), request.getRequestURI());
        }

        chain.doFilter(request, response);
    }

    /** User tokens carry type=user and the user's id as subject (JwtTokenProvider). */
    private static NexPrincipal principalOf(DecodedJWT jwt) {
        if ("user".equals(jwt.getClaim("type").asString())) {
            return NexPrincipal.user(Long.parseLong(jwt.getSubject()));
        }
        return NexPrincipal.client(jwt.getSubject());
    }

    private List<SimpleGrantedAuthority> authoritiesOf(NexPrincipal principal) {
        if (principal.isUser()) return List.of(new SimpleGrantedAuthority(ROLE_USER));
        if (principal.subject().equals(backofficeClientId)) {
            return List.of(new SimpleGrantedAuthority(ROLE_CLIENT), new SimpleGrantedAuthority(ROLE_BACKOFFICE));
        }
        return List.of(new SimpleGrantedAuthority(ROLE_CLIENT));
    }
}
