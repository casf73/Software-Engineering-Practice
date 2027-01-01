package cn.codelyy.store.config;

import java.sql.*;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Runs before Hibernate reads removed enum values; safe for a new database and repeated starts. */
@Configuration
public class LegacyRetirementMigration {
    @Bean
    static BeanFactoryPostProcessor retirementBeforeJpa() {
        return factory -> {
            if (factory.containsBeanDefinition("entityManagerFactory")) {
                var definition = factory.getBeanDefinition("entityManagerFactory");
                var dependencies = new java.util.ArrayList<String>();
                if (definition.getDependsOn() != null) dependencies.addAll(java.util.List.of(definition.getDependsOn()));
                dependencies.add("legacyRetirementData");
                definition.setDependsOn(dependencies.toArray(String[]::new));
            }
        };
    }

    @Bean(initMethod = "migrate")
    RetirementData legacyRetirementData(DataSource dataSource) { return new RetirementData(dataSource); }

    public static class RetirementData {
        private final DataSource dataSource;
        public RetirementData(DataSource dataSource) { this.dataSource = dataSource; }

        public void migrate() throws SQLException {
            try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
                // An ambiguous partial/manual migration must never silently discard either table.
                boolean old = hasTable(connection, "PURCHASE_INTENTS");
                if (old && hasTable(connection, "PURCHASE_INTENTS_ARCHIVE")) {
                    throw new SQLException("旧表与归档表同时存在，请先备份并人工核对数据后再启动");
                }
                if (hasTable(connection, "PRODUCTS")) {
                    sql.executeUpdate("UPDATE products SET status = CASE WHEN stock > 0 THEN 'ON_SALE' ELSE 'DELISTED' END WHERE CAST(status AS VARCHAR) IN ('IN_TRADE', 'MANUALLY_FROZEN')");
                    // H2 native enum constraints must also stop accepting the retired states.
                    sql.execute("ALTER TABLE products ALTER COLUMN status ENUM('ON_SALE', 'DELISTED')");
                    sql.execute("ALTER TABLE products DROP COLUMN IF EXISTS active_slot");
                }
                if (old) sql.execute("ALTER TABLE purchase_intents RENAME TO purchase_intents_archive");
                if (hasColumn(connection, "CUSTOMER_ACCOUNTS", "DEFAULT_LOCATION")) {
                    // Keep historical values, remove NOT NULL so new registrations do not need this retired field.
                    sql.execute("ALTER TABLE customer_accounts ALTER COLUMN default_location SET NULL");
                }
            }
        }

        private static boolean hasTable(Connection connection, String table) throws SQLException {
            try (ResultSet rows = connection.getMetaData().getTables(null, "PUBLIC", table, new String[]{"TABLE"})) {
                return rows.next();
            }
        }
        private static boolean hasColumn(Connection connection, String table, String column) throws SQLException {
            try (ResultSet rows = connection.getMetaData().getColumns(null, "PUBLIC", table, column)) {
                return rows.next();
            }
        }
    }
}
