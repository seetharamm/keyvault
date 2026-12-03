package com.keyvault.ui;

import com.keyvault.core.KeyStore;
import com.keyvault.core.Workspace;
import java.time.Duration;

/** Sample data for KEYVAULT_DEMO=1. */
final class DemoData {

    private DemoData() {}

    static void seed(Workspace ws) {
        seed(ws.active());
        try {
            KeyStore t = ws.create("test");
            t.create("test.db.url", "jdbc:postgresql://test-db:5432/app", "Database", "Test Postgres", false, null);
            t.create("test.db.user", "app_test", "Database", "", false, null);
            t.create("test.db.password", "test-pass-1", "Database", "", true, null);
            t.create("test.redis.password", "r3dis-T3st!", "Cache", "", false, null);
            t.create("test.api.key", "tst_1a2b3c4d5e6f7a8b", "API", "Sandbox key", true, null);
            t.create("test.jwt.secret", "dGVzdC1qd3Qtc2VjcmV0LXZhbHVl", "Auth", "Signing secret", false, null);
            t.create("test.s3.access", "AKIATESTEXAMPLE1234", "Cloud", "", false, Duration.ofDays(14));
            t.create("test.smtp.password", "mailtrap-demo-pw", "Email", "Mailtrap", false, Duration.ofHours(6));
            ws.create("stage").create("stage.api.key", "stg_9f8e7d6c5b4a", "API", "", true, null);
        } catch (KeyStore.StoreException e) {
            throw new IllegalStateException(e);
        }
    }

    static int seed(KeyStore s) {
        int[] n = {0};
        Adder a = (k, v, c, note, fav, ttl) -> {
            try { s.create(k, v, c, note, fav, ttl); n[0]++; } catch (KeyStore.StoreException ignored) { /* already present */ }
        };
        {
            a.add("prod.db.password", "Xk9#mQ2$vL7pRt4Z", "Database", "Primary Postgres cluster", true, null);
            a.add("staging.db.password", "hunter2", "Database", "", false, Duration.ofDays(7));
            a.add("aws.access.key", "AKIAIOSFODNN7EXAMPLE", "Cloud", "Deploy role", true, null);
            a.add("aws.secret.key", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "Cloud", "", false, Duration.ofHours(20));
            a.add("github.token", "demo-github-token-0000", "API", "CI pipeline", false, Duration.ofDays(30));
            a.add("stripe.api.key", "demo-stripe-key-0000", "API", "Test mode", true, null);
            a.add("smtp.password", "correct-horse-battery", "Email", "", false, Duration.ofMinutes(5));
            a.add("wifi.office", "Welcome2Office!", "General", "Guest network", false, null);
            a.add("dev.db.url", "jdbc:postgresql://localhost:5432/app_dev", "Database", "Local Postgres", false, null);
            a.add("dev.db.user", "app_dev", "Database", "", false, null);
            a.add("dev.db.password", "dev-pass-123", "Database", "", true, null);
            a.add("dev.mongo.uri", "mongodb://dev:dev@localhost:27017/app", "Database", "", false, null);
            a.add("dev.redis.password", "r3dis-D3v!", "Cache", "", false, null);
            a.add("dev.kafka.password", "kfk-dev-secret", "Messaging", "", false, null);
            a.add("dev.api.key", "dev_8c7b6a5d4e3f2a1b", "API", "Internal API", true, null);
            a.add("dev.jwt.secret", "ZGV2LWp3dC1zZWNyZXQtdmFsdWU=", "Auth", "Signing secret", false, null);
            a.add("dev.oauth.client.secret", "oauth-dev-9f8e7d6c", "Auth", "", false, null);
            a.add("dev.s3.access.key", "AKIADEVEXAMPLE12345", "Cloud", "", false, Duration.ofDays(30));
            a.add("dev.s3.secret.key", "devSecretKeyExample/abcdEFGH1234", "Cloud", "", false, Duration.ofDays(30));
            a.add("dev.sendgrid.key", "sendgrid-dev-example-key", "Email", "", false, Duration.ofHours(12));
            a.add("dev.slack.webhook", "https://chat.example.com/hooks/dev-alerts", "General", "Alerts", false, null);
            a.add("dev.sentry.dsn", "https://abc123@o0.ingest.sentry.io/1", "General", "", false, null);
            a.add("dev.vpn.password", "Vpn-Dev#2026", "General", "", false, Duration.ofDays(3));
        }
        return n[0];
    }

    @FunctionalInterface
    private interface Adder {
        void add(String k, String v, String c, String note, boolean fav, Duration ttl);
    }
}
