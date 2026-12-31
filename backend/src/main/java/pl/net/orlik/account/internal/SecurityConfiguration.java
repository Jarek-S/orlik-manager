package pl.net.orlik.account.internal;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless resource server: every request except the health check and {@code /graphql} needs a Keycloak access
 * token ({@code /graphql} decides per field, see {@code @anonymous}); a token must have a valid
 * signature, issuer and audience {@code orlik-api} ({@code spring.security.oauth2.resourceserver.jwt}), issued to
 * one of the allowed clients ({@code azp}). Browsers may call the API only from the allowed origins (CORS).
 * All of {@code orlik.security} is in {@link ApiAccessProperties}.
 * Authorization (who may do what in a group) is not here — it is the platform's own rules.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({OperatorProperties.class, ApiAccessProperties.class})
class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccountAuthenticationConverter accountConverter) {
        return http
                // CORS before authentication: a browser's preflight (OPTIONS, no token) is answered here
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        // Also without a token: fields without @anonymous are refused inside GraphQL
                        // (common.graphql.AnonymousAccessInstrumentation); a token, when sent, is still validated
                        .requestMatchers(HttpMethod.POST, "/graphql").permitAll()
                        // Link previews of quick lists for messenger bots (quicklist.web.QuickListPreviewController)
                        // and the manifest of a list added to a home screen (QuickListManifestController)
                        .requestMatchers(HttpMethod.GET, "/m/*", "/m/*/manifest.webmanifest").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(accountConverter))
                        .authenticationEntryPoint(new ApiAuthenticationEntryPoint()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No CSRF token: the only cookie (orlik_browser, quick list) is SameSite=Lax, /graphql accepts only
                // application/json, and CORS refuses other origins — another site cannot send a request with it
                .csrf(csrf -> csrf.disable())
                .build();
    }

    /** Spring Boot adds this to its token validators (signature, iss, aud, exp); a token without azp fails. */
    @Bean
    OAuth2TokenValidator<Jwt> allowedClientValidator(ApiAccessProperties access) {
        return new JwtClaimValidator<String>("azp", access.allowedClients()::contains);
    }

    /**
     * Only the GraphQL endpoint is open to the allowed origins; a request from any other origin gets 403 and the
     * browser does not hand the response to the page. No cookies (the token is in a header), so no credentials.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(ApiAccessProperties access) {
        CorsConfiguration graphQl = new CorsConfiguration();
        graphQl.setAllowedOrigins(access.allowedOrigins());
        graphQl.setAllowedMethods(List.of(HttpMethod.POST.name()));
        graphQl.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT,
                HttpHeaders.ACCEPT_LANGUAGE));
        graphQl.setAllowCredentials(false);
        graphQl.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/graphql", graphQl);
        return source;
    }
}
