package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Statement;

public class V6_1__CartSkuUnique extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        String product = context.getConnection().getMetaData().getDatabaseProductName().toLowerCase();
        try (Statement statement = context.getConnection().createStatement()) {
            statement.execute("CREATE INDEX idx_cart_tenant_product ON saas_cart_items (tenant_id, product_id)");
            statement.execute("CREATE INDEX idx_cart_member ON saas_cart_items (member_id)");
            if (product.contains("mysql")) {
                statement.execute("ALTER TABLE saas_cart_items DROP INDEX uk_cart_member_product");
            } else {
                statement.execute("ALTER TABLE saas_cart_items DROP CONSTRAINT uk_cart_member_product");
            }
            statement.execute("CREATE UNIQUE INDEX uk_cart_member_sku "
                    + "ON saas_cart_items (tenant_id, member_id, sku_id)");
        }
    }
}
