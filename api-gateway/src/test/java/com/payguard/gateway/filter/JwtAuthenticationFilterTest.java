package com.payguard.gateway.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String SECRET = "payguard-test-secret-key-long-enough-for-hs256-signing";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    @Mock
    private GatewayFilterChain chain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        // Builds the filter under test and lets the chain complete without a downstream call.
        filter = new JwtAuthenticationFilter(SECRET);
        lenient().when(chain.filter(any())).thenReturn(Mono.empty());
    }

    @Test
    void filter_shouldSkipAuthenticationForPublicPaths() {
        // Sends a login request without any Authorization header.
        MockServerWebExchange exchange = exchange("/api/v1/auth/login", null);

        // Passes the request straight down the chain.
        filter.filter(exchange, chain).block();

        // Verifies the untouched exchange was forwarded and no error was written.
        verify(chain).filter(exchange);
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void filter_shouldRejectMissingAuthorizationHeader() {
        // Sends a protected request without credentials.
        MockServerWebExchange exchange = exchange("/api/v1/payments", null);

        // Expects the gateway to answer with 401 before routing.
        filter.filter(exchange, chain).block();

        assertError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization header");
        verifyNoInteractions(chain);
    }

    @Test
    void filter_shouldRejectNonBearerAuthorizationHeader() {
        // Sends a protected request with a non-Bearer scheme.
        MockServerWebExchange exchange = exchange("/api/v1/payments", "Basic dXNlcjpwYXNz");

        // Expects the gateway to reject the unsupported scheme.
        filter.filter(exchange, chain).block();

        assertError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization header");
        verifyNoInteractions(chain);
    }

    @Test
    void filter_shouldForwardIdentityHeadersForValidToken() {
        // Creates a signed token for a known merchant.
        String token = token("user-123", "MERCHANT", Instant.now().plusSeconds(300));

        // Sends a protected request carrying the token.
        MockServerWebExchange exchange = exchange("/api/v1/payments", "Bearer " + token);

        // Expects the request to be routed with trusted identity headers.
        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());

        HttpHeaders headers = captor.getValue().getRequest().getHeaders();
        assertThat(headers.getFirst("X-User-Id")).isEqualTo("user-123");
        assertThat(headers.getFirst("X-User-Role")).isEqualTo("MERCHANT");
        assertThat(headers.getFirst("X-Correlation-Id"))
                .startsWith("corr_")
                .hasSize(17);
    }

    @Test
    void filter_shouldRejectExpiredToken() {
        // Creates an already-expired token.
        String token = token("user-123", "MERCHANT", Instant.now().minusSeconds(60));

        // Expects the gateway to report the expiry separately from other failures.
        MockServerWebExchange exchange = exchange("/api/v1/payments", "Bearer " + token);
        filter.filter(exchange, chain).block();

        assertError(exchange, HttpStatus.UNAUTHORIZED, "Token has expired");
        verifyNoInteractions(chain);
    }

    @Test
    void filter_shouldRejectTokenSignedWithAnotherKey() {
        // Creates a well-formed token that was signed with a different secret.
        SecretKey otherKey = Keys.hmacShaKeyFor(
                "another-payguard-secret-key-long-enough-for-hs256".getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject("user-123")
                .claim("role", "MERCHANT")
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(otherKey)
                .compact();

        // Expects the gateway to reject the forged signature.
        MockServerWebExchange exchange = exchange("/api/v1/payments", "Bearer " + token);
        filter.filter(exchange, chain).block();

        assertError(exchange, HttpStatus.UNAUTHORIZED, "Invalid token");
        verifyNoInteractions(chain);
    }

    @Test
    void filter_shouldRunBeforeRouteFilters() {
        // Verifies the ordering contract relied on by downstream identity headers.
        assertThat(filter.getOrder()).isNegative();
    }

    private MockServerWebExchange exchange(String path, String authorization) {
        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get(path);
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return MockServerWebExchange.from(request.build());
    }

    private String token(String subject, String role, Instant expiration) {
        return Jwts.builder()
                .subject(subject)
                .claim("role", role)
                .expiration(Date.from(expiration))
                .signWith(KEY)
                .compact();
    }

    private void assertError(MockServerWebExchange exchange, HttpStatus status, String message) {
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(status);
        assertThat(exchange.getResponse().getBodyAsString().block())
                .contains("\"status\":" + status.value())
                .contains("\"message\":\"" + message + "\"");
    }
}
