package com.linlituan.saas;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_saas_migration_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false"
})
@ActiveProfiles("test")
class FlywayMigrationTest {
    @Autowired private JdbcTemplate jdbc;

    @Test
    void allMigrationsApplyFromAnEmptyDatabase() {
        assertEquals(0, jdbc.queryForObject("select count(*) from saas_orders", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from saas_tenant_wechat_configs", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from saas_communities", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from saas_after_sales", Integer.class));
    }
}
