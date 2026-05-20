package com.seibox.minibox;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class EmbeddedPostgresTestSupport {

    private static final AtomicReference<EmbeddedPostgres> EMBEDDED_POSTGRES = new AtomicReference<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(EmbeddedPostgresTestSupport::shutdown));
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        EmbeddedPostgres postgres = embeddedPostgres();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.datasource.driver-class-name", () -> org.postgresql.Driver.class.getName());
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.baseline-on-migrate", () -> "true");
    }

    public static void shutdown() {
        EmbeddedPostgres postgres = EMBEDDED_POSTGRES.getAndSet(null);
        if (postgres != null) {
            try {
                postgres.close();
            } catch (IOException ignored) {
                // 测试收尾阶段，关闭失败不应影响测试结果判断
            }
        }
    }

    private static EmbeddedPostgres embeddedPostgres() {
        EmbeddedPostgres existing = EMBEDDED_POSTGRES.get();
        if (existing != null) {
            return existing;
        }

        synchronized (EMBEDDED_POSTGRES) {
            existing = EMBEDDED_POSTGRES.get();
            if (existing != null) {
                return existing;
            }
            try {
                EmbeddedPostgres created = EmbeddedPostgres.builder().start();
                EMBEDDED_POSTGRES.set(created);
                return created;
            } catch (IOException e) {
                throw new IllegalStateException("failed to start embedded postgres", e);
            }
        }
    }
}
