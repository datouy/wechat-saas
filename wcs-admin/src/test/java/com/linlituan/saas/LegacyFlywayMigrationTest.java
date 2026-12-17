package com.linlituan.saas;

import com.linlituan.saas.config.FlywayLocationStrategy;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.DriverManager;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class LegacyFlywayMigrationTest {
    @Test
    void legacyV1ThroughV23UpgradePreservesDataAndRevalidatesHistory() throws Exception {
        Path scripts = Files.createTempDirectory("wcs-legacy-migrations");
        copyLegacyScripts(scripts);
        String url = "jdbc:h2:mem:wechat_saas_legacy_upgrade;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
        Flyway old = Flyway.configure().dataSource(url, "sa", "")
                .locations("filesystem:" + scripts)
                .javaMigrations(new db.migration.V6_1__CartSkuUnique(),
                        new db.migration.V6_2__ProductFulltextIndex())
                .ignoreMigrationPatterns("*:pending").load();
        old.migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("insert into saas_tenants (code, name, status) values ('legacy-data', '历史租户', 'ACTIVE')");
        }
        Path current = scripts.resolve("current");
        Files.createDirectories(current);
        Path repositoryRoot = findRepositoryRoot();
        Files.copy(repositoryRoot.resolve("sql/V24__transaction_inventory_reliability.sql"),
                current.resolve("V24__transaction_inventory_reliability.sql"));
        Flyway.configure().dataSource(url, "sa", "")
                .locations("filesystem:" + scripts, "filesystem:" + current)
                .javaMigrations(new db.migration.V6_1__CartSkuUnique(),
                        new db.migration.V6_2__ProductFulltextIndex()).load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            assertTrue(statement.executeQuery("select count(*) from saas_tenants where code = 'legacy-data'").next());
            var migrated = statement.executeQuery(
                    "select count(*) from flyway_schema_history where version = '24' and success = true");
            assertTrue(migrated.next());
            assertEquals(1, migrated.getInt(1));
        }
    }

    @Test
    void emptyAndConsolidatedDatabasesStartWithProductionFlywaySettings() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", "jdbc:h2:mem:wechat_saas_migration_strategy;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        properties.put("spring.datasource.username", "sa");
        properties.put("spring.datasource.password", "");
        properties.put("spring.datasource.driver-class-name", "org.h2.Driver");
        properties.put("spring.flyway.enabled", "true");
        properties.put("spring.jpa.hibernate.ddl-auto", "validate");
        properties.put("app.seed.enabled", "false");
        properties.put("spring.profiles.active", "test");
        for (int run = 0; run < 2; run++) {
            SpringApplication application = new SpringApplication(WechatSaasApplication.class);
            application.setWebApplicationType(WebApplicationType.SERVLET);
            application.setDefaultProperties(properties);
            try (ConfigurableApplicationContext ignored = application.run("--server.port=0")) { }
        }
    }

    private void copyLegacyScripts(Path target) throws IOException {
        try (Stream<Path> files = Files.list(findRepositoryRoot().resolve("sql/legacy"))) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Files.copy(file, target.resolve(file.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private Path findRepositoryRoot() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (directory != null) {
            if (Files.isDirectory(directory.resolve("sql/legacy"))) return directory;
            directory = directory.getParent();
        }
        throw new IllegalStateException("无法定位仓库根目录下的 sql/legacy");
    }
}
