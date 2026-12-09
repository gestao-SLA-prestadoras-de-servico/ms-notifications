package com.gestaosla.notificacoes.config;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import jakarta.servlet.DispatcherType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig {
    // Permissão do client flowsla-metrics, a mesma conta de serviço que o Prometheus usa no backend.
    static final String METRICAS = "metrics.read";
    private static final String CLIENT_METRICAS = "flowsla-metrics";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::papeis);
        return http
                // API autenticada exclusivamente pelo Bearer do header, sem sessão/cookie de login.
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(authorize -> authorize
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/actuator/prometheus").hasAuthority(METRICAS)
                .requestMatchers("/notificacoes", "/notificacoes/**").hasAnyRole("TECNICO", "GESTOR")
                .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new BearerTokenAuthenticationEntryPoint())
                        .accessDeniedHandler(new BearerTokenAccessDeniedHandler()))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${notificacoes.seguranca.audience}") String audience) {
        if (!StringUtils.hasText(issuer) || !StringUtils.hasText(jwkSetUri) || !StringUtils.hasText(audience)) {
            throw new IllegalArgumentException("Emissor, JWKS e audiência JWT são obrigatórios");
        }
        // Chaves só são buscadas ao validar um token; inicialização/consumidores não dependem do IdP.
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(audience)),
                new JwtClaimValidator<String>("sub", StringUtils::hasText),
                new JwtClaimValidator<Instant>("exp", Objects::nonNull)));
        return decoder;
    }

    private static Collection<GrantedAuthority> papeis(Jwt jwt) {
        var autoridades = new ArrayList<GrantedAuthority>();
        // Papéis do realm, conforme o contrato do backend; client roles/scopes não concedem acesso à API.
        if (jwt.getClaims().get("realm_access") instanceof Map<?, ?> realm && realm.get("roles") instanceof Collection<?> roles) {
            List.of("TECNICO", "GESTOR").stream().filter(roles::contains)
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role)).forEach(autoridades::add);
        }
        // Única role de client aceita, e só libera /actuator/prometheus.
        if (jwt.getClaims().get("resource_access") instanceof Map<?, ?> clientes
                && clientes.get(CLIENT_METRICAS) instanceof Map<?, ?> cliente
                && cliente.get("roles") instanceof Collection<?> roles && roles.contains(METRICAS)) {
            autoridades.add(new SimpleGrantedAuthority(METRICAS));
        }
        return autoridades;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${notificacoes.seguranca.cors-origins}") List<String> origins) {
        if (origins.stream().anyMatch(origin -> origin.contains("*") || origin.equals("null"))) {
            throw new IllegalArgumentException("CORS exige origens explícitas");
        }
        var config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "PATCH"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);
        config.setMaxAge(600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/notificacoes", config);
        source.registerCorsConfiguration("/notificacoes/**", config);
        return source;
    }
}
