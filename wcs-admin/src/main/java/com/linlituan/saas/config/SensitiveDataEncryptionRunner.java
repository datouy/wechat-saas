package com.linlituan.saas.config;

import com.linlituan.saas.security.SensitiveFieldCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Encrypts legacy plaintext personal fields in place. Safe to run after every restart. */
@Component
@Order(20)
public class SensitiveDataEncryptionRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SensitiveDataEncryptionRunner.class);
    private static final Map<String, List<String>> COLUMNS = Map.of(
            "saas_members", List.of("phone"),
            "saas_member_addresses", List.of("receiver_name", "phone", "detail"),
            "saas_orders", List.of("receiver_name", "receiver_phone", "delivery_address", "remark"),
            "saas_leader_withdrawals", List.of("account_name", "account_no", "bank_name"),
            "saas_after_sales", List.of("reason", "handle_note")
    );
    private final JdbcTemplate jdbc;

    public SensitiveDataEncryptionRunner(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int encrypted = 0;
        for (Map.Entry<String, List<String>> table : COLUMNS.entrySet()) {
            for (String column : table.getValue()) {
                encrypted += encryptColumn(table.getKey(), column);
            }
        }
        if (encrypted > 0) log.info("Encrypted {} legacy sensitive personal fields", encrypted);
    }

    private int encryptColumn(String table, String column) {
        int changed = 0;
        long afterId = 0L;
        String sql = "select id, " + column + " as field_value from " + table
                + " where id > ? and " + column + " is not null and " + column + " <> '' "
                + "and " + column + " not like 'pii:v1:%' order by id limit 500";
        while (true) {
            List<Map<String, Object>> rows = jdbc.queryForList(sql, afterId);
            if (rows.isEmpty()) break;
            for (Map<String, Object> row : rows) {
                Object value = row.get("field_value");
                if (!(value instanceof String text) || text.isBlank()) continue;
                changed += jdbc.update("update " + table + " set " + column + " = ? where id = ?",
                        SensitiveFieldCipher.encrypt(text), row.get("id"));
            }
            afterId = ((Number) rows.get(rows.size() - 1).get("id")).longValue();
            if (rows.size() < 500) break;
        }
        return changed;
    }
}
