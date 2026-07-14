package com.payguard.user.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // Reads the Bearer token provided by the client.
        String token = extractToken(request);

        // Populates Spring Security context when the token is valid.
        if (StringUtils.hasText(token) && jwtTokenProvider.validateToken(token)) {

            UUID userId = jwtTokenProvider.getUserIdFromToken(token);
            String role = jwtTokenProvider.getRoleFromToken(token);

            // Represents the authenticated user and role for authorization checks.
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userId,                                          // Principal used by controllers as the user identity.
                            null,                                            // Credentials omitted because the JWT was already verified.
                            List.of(new SimpleGrantedAuthority("ROLE_" + role)) // Authorities used by role-based access checks.
                    );

            // Makes the authenticated user available to downstream filters/controllers.
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        // Continues request processing whether authenticated or still anonymous.
        filterChain.doFilter(request, response);
    }

    /**
     * Extracts the JWT payload used by this filter from an Authorization Bearer header.
     */
    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
