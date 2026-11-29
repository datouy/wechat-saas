package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Statement;

public class V6_2__ProductFulltextIndex extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        String product = context.getConnection().getMetaData().getDatabaseProductName().toLowerCase();
        if (!product.contains("mysql")) return;
        try (Statement statement = context.getConnection().createStatement()) {
            statement.execute("ALTER TABLE saas_products ADD FULLTEXT INDEX ft_products_search "
                    + "(search_text) WITH PARSER ngram");
        }
    }
}
