package com.docuforge.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for every test that needs the application context.
 *
 * <p>Uses the singleton-container pattern deliberately: one PostgreSQL starts for the whole build
 * and is shared, instead of one per test class. Starting a container per class turns a 20-second
 * build into a two-minute one, and a test suite people avoid running is worse than a slower gate.
 *
 * <p>The container is never stopped. Ryuk, Testcontainers' reaper, removes it when the JVM exits.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgresIntegrationTest {

    private static final PostgreSQLContainer<?> POSTGRES;

    static {
        POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("docuforge")
                .withUsername("docuforge")
                .withPassword("docuforge")
                .withReuse(false);
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** For tests that need to open their own connection, bypassing JPA. */
    protected static String jdbcUrl() {
        return POSTGRES.getJdbcUrl();
    }

    protected static String dbUsername() {
        return POSTGRES.getUsername();
    }

    protected static String dbPassword() {
        return POSTGRES.getPassword();
    }
}
