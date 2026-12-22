package com.hilthongames.towerdefense.backend;

import com.hilthongames.towerdefense.backend.common.web.TrustedProxies;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Settings from environment variables. Missing or weak values stop the start-up
 * with a clear message.
 *
 * @param oidc      null when staff sign in with a password
 * @param rabbitMq  null when events stay inside the process
 * @param telemetry null when nothing is exported
 */
public record Config(int port, Database database, String adminApiKey, byte[] tokenSecret, Oidc oidc,
        RabbitMq rabbitMq, int eventWorkers, Telemetry telemetry, TrustedProxies trustedProxies,
        int loginAttemptsPerMinute, Set<String> corsOrigins) {

    public record Database(String url, String user, String password, int poolSize) {
        @Override
        public String toString() {
            return "Database[url=" + url + ", user=" + user + ", password=***, poolSize=" + poolSize + "]";
        }
    }

    public record Oidc(String issuer, String audience, String jwksUrl) {
    }

    public record RabbitMq(String url, String exchange) {
    }

    public record Telemetry(String endpoint, String serviceName, Duration metricInterval) {
    }

    public Config {
        tokenSecret = tokenSecret.clone();
    }

    /** A copy, so nobody can change the key everyone else signs with. */
    @Override
    public byte[] tokenSecret() {
        return tokenSecret.clone();
    }

    /** Safe to log: the secrets are left out. */
    @Override
    public String toString() {
        return "Config[port=" + port + ", database=" + database + ", adminApiKey=***, tokenSecret=***, oidc=" + oidc
                + ", rabbitMq=" + (rabbitMq == null ? null : rabbitMq.exchange()) + ", eventWorkers=" + eventWorkers
                + ", telemetry=" + telemetry + ", loginAttemptsPerMinute=" + loginAttemptsPerMinute
                + ", corsOrigins=" + corsOrigins + "]";
    }

    private static final int MIN_ADMIN_KEY = 32;
    private static final int MIN_TOKEN_SECRET = 64;

    public static Config from(Map<String, String> env) {
        String adminKey = Env.required(env, "ADMIN_API_KEY");
        if (adminKey.length() < MIN_ADMIN_KEY) {
            throw new IllegalArgumentException("ADMIN_API_KEY must be at least " + MIN_ADMIN_KEY
                    + " characters. Create one with: openssl rand -hex 32");
        }
        return new Config(Env.number(env, "PORT", 8080, 0, 65_535),
                new Database(Env.required(env, "DATABASE_URL"), Env.required(env, "DATABASE_USER"),
                        Env.required(env, "DATABASE_PASSWORD"), Env.number(env, "DATABASE_POOL_SIZE", 20, 2, 500)),
                adminKey, tokenSecret(env, adminKey), oidc(env), rabbitMq(env),
                Env.number(env, "EVENT_WORKERS", 2, 1, 32), telemetry(env),
                new TrustedProxies(Env.text(env, "TRUSTED_PROXIES", "")),
                Env.number(env, "LOGIN_ATTEMPTS_PER_MINUTE", 10, 1, 100_000),
                Arrays.stream(Env.text(env, "CORS_ALLOWED_ORIGINS", "").split(","))
                        .map(String::strip).filter(o -> !o.isEmpty()).collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * Without TOKEN_SECRET the signing key follows from the admin key, so there is
     * one secret less to manage.
     */
    private static byte[] tokenSecret(Map<String, String> env, String adminKey) {
        String secret = Env.text(env, "TOKEN_SECRET", null);
        if (secret != null) {
            byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_TOKEN_SECRET) {
                throw new IllegalArgumentException("TOKEN_SECRET must be at least " + MIN_TOKEN_SECRET
                        + " characters. Create one with: openssl rand -hex 32");
            }
            return bytes;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(adminKey.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return mac.doFinal("tower-defense tokens v1".getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Oidc oidc(Map<String, String> env) {
        String issuer = Env.text(env, "OIDC_ISSUER", null);
        if (issuer == null) {
            return null;
        }
        Oidc oidc = new Oidc(issuer, Env.required(env, "OIDC_AUDIENCE"), Env.required(env, "OIDC_JWKS_URL"));
        URI jwks = URI.create(oidc.jwksUrl());
        boolean thisComputer = Set.of("localhost", "127.0.0.1", "[::1]").contains(String.valueOf(jwks.getHost()));
        if (!"https".equals(jwks.getScheme()) && !thisComputer) {
            throw new IllegalArgumentException("OIDC_JWKS_URL must start with https://");
        }
        return oidc;
    }

    private static RabbitMq rabbitMq(Map<String, String> env) {
        String url = Env.text(env, "RABBITMQ_URL", null);
        return url == null ? null : new RabbitMq(url, Env.text(env, "RABBITMQ_EXCHANGE", "tower-defense.events"));
    }

    private static Telemetry telemetry(Map<String, String> env) {
        String endpoint = Env.text(env, "OTEL_EXPORTER_OTLP_ENDPOINT", null);
        if (endpoint != null && !endpoint.matches("(?i)https?://[^/].*")) {
            throw new IllegalArgumentException("OTEL_EXPORTER_OTLP_ENDPOINT must start with http:// or https://");
        }
        return endpoint == null ? null
                : new Telemetry(endpoint, Env.text(env, "OTEL_SERVICE_NAME", "tower-defense"),
                        Duration.ofMillis(Env.number(env, "OTEL_METRIC_EXPORT_INTERVAL", 60_000, 100, 3_600_000)));
    }
}
