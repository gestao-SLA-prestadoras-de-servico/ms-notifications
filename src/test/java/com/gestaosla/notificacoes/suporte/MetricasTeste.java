package com.gestaosla.notificacoes.suporte;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Token do client flowsla-metrics para os testes que sobem o jar em container e leem /actuator/prometheus.
 * O JWKS é servido no próprio container pelo jdk.httpserver do JRE, sem Keycloak nem container extra.
 */
public final class MetricasTeste {
    private static final String ISSUER = "http://keycloak-teste/realms/flowsla";
    private final RSAKey chave;
    private final Path jwks;

    public MetricasTeste() throws Exception {
        chave = new RSAKeyGenerator(2048).keyID("metricas-teste").generate();
        jwks = Files.createTempFile("jwks", ".json");
        Files.writeString(jwks, new JWKSet(chave.toPublicJWK()).toString(), StandardCharsets.UTF_8);
    }

    /** Copia o JWKS, aponta o emissor e inicia o servidor de chaves antes do comando da aplicação. */
    public GenericContainer<?> aplicar(GenericContainer<?> app, String... comando) {
        return app.withCopyFileToContainer(MountableFile.forHostPath(jwks), "/jwks/jwks.json")
                .withEnv("KEYCLOAK_ISSUER_URI", ISSUER)
                .withEnv("KEYCLOAK_JWK_SET_URI", "http://127.0.0.1:8000/jwks.json")
                .withCommand("sh", "-c", "java -m jdk.httpserver -b 127.0.0.1 -p 8000 -d /jwks >/dev/null 2>&1 & exec "
                        + String.join(" ", comando));
    }

    public String bearer() throws Exception {
        var agora = Instant.now();
        var claims = new JWTClaimsSet.Builder().issuer(ISSUER).subject("service-account-flowsla-metrics")
                .audience("ms-notificacoes").issueTime(Date.from(agora))
                .expirationTime(Date.from(agora.plus(6, ChronoUnit.HOURS)))
                .claim("resource_access", Map.of("flowsla-metrics", Map.of("roles", List.of("metrics.read")))).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(chave.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(chave));
        return "Bearer " + jwt.serialize();
    }
}
