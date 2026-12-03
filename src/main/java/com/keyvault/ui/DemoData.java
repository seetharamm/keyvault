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

    static void seed(KeyStore s) {
        try {
            s.create("prod.db.password", "Xk9#mQ2$vL7pRt4Z", "Database", "Primary Postgres cluster", true, null);
            s.create("staging.db.password", "hunter2", "Database", "", false, Duration.ofDays(7));
            s.create("aws.access.key", "AKIAIOSFODNN7EXAMPLE", "Cloud", "Deploy role", true, null);
            s.create("aws.secret.key", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "Cloud", "", false, Duration.ofHours(20));
            s.create("github.token", "demo-github-token-0000", "API", "CI pipeline", false, Duration.ofDays(30));
            s.create("stripe.api.key", "demo-stripe-key-0000", "API", "Test mode", true, null);
            s.create("smtp.password", "correct-horse-battery", "Email", "", false, Duration.ofMinutes(5));
            s.create("wifi.office", "Welcome2Office!", "General", "Guest network", false, null);
            s.update(s.all().get(0).id(), s.all().get(0).key(), "Zq8!nB3#wE6tYu1P", "API", "Rotated", true, null, true);
        } catch (KeyStore.StoreException e) {
            throw new IllegalStateException(e);
        }
    }
}
