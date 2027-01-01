package com.linlituan.saas.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.Map;

@Configuration
public class FlywayLocationStrategy {
    private static final Logger log = LoggerFactory.getLogger(FlywayLocationStrategy.class);

    @Bean
    static BeanFactoryPostProcessor flywayLocationSelector(ConfigurableEnvironment environment) {
        return new BeanFactoryPostProcessor() {
            @Override public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
                if (!environment.getProperty("spring.flyway.enabled", Boolean.class, true)) return;
                History history = inspect(environment);
                String locations = history == History.LEGACY
                        ? "classpath:db/migration/legacy,classpath:db/migration/current"
                        : "classpath:db/migration/consolidated,classpath:db/migration/current";
                Map<String, Object> properties = new java.util.HashMap<>();
                properties.put("spring.flyway.locations", locations);
                if (history == History.CONSOLIDATED) {
                    properties.put("spring.flyway.ignore-migration-patterns", "*:missing,*:ignored");
                }
                environment.getPropertySources().addFirst(new MapPropertySource("flywayHistory", properties));
                log.info("Flyway migration mode: {}", history);
            }
        };
    }

    private static History inspect(ConfigurableEnvironment environment) {
        String url = environment.getProperty("spring.datasource.url",
                "jdbc:mysql://127.0.0.1:3308/wechat_saas?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false");
        String username = environment.getProperty("spring.datasource.username", "root");
        String password = environment.getProperty("spring.datasource.password", "123456");
        String driver = environment.getProperty("spring.datasource.driver-class-name", "com.mysql.cj.jdbc.Driver");
        try {
            Class.forName(driver);
            try (var connection = DriverManager.getConnection(url, username, password)) {
                String catalog = connection.getCatalog();
                if (!hasTable(connection.getMetaData(), catalog, "flyway_schema_history")) return History.EMPTY;
                try (var statement = connection.createStatement();
                     ResultSet rows = statement.executeQuery(
                             "select version from flyway_schema_history where success = true")) {
                boolean hasLegacyFollowup = false;
                boolean hasV1 = false;
                while (rows.next()) {
                    String version = rows.getString(1);
                    hasV1 |= "1".equals(version);
                    hasLegacyFollowup |= version != null && (version.equals("2") || version.equals("6.1")
                            || version.equals("6.2") || version.equals("20") || version.equals("23"));
                }
                    if (hasLegacyFollowup) return History.LEGACY;
                    if (!hasV1) return History.EMPTY;
                    return hasTable(connection.getMetaData(), catalog, "saas_marketing_activities")
                            ? History.CONSOLIDATED : History.LEGACY;
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("无法检查 Flyway 迁移历史，已停止启动以避免重建业务表", ex);
        }
    }

    private static boolean hasTable(DatabaseMetaData metadata, String catalog, String table) throws Exception {
        for (String name : new String[]{table, table.toUpperCase()}) {
            try (ResultSet rows = metadata.getTables(catalog, null, name, new String[]{"TABLE"})) {
                if (rows.next()) return true;
            }
        }
        return false;
    }

    private enum History { EMPTY, CONSOLIDATED, LEGACY }

}
