package org.sc.shipmentservice.config;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.conf.RenderNameCase;
import org.jooq.conf.RenderQuotedNames;
import org.jooq.conf.Settings;
import org.jooq.impl.DataSourceConnectionProvider;
import org.jooq.impl.DefaultConfiguration;
import org.jooq.impl.DefaultDSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

import javax.sql.DataSource;

/**
 * Overrides the auto-configured DSLContext with one that renders all identifiers
 * as lowercase and unquoted, matching PostgreSQL's lowercase table names.
 *
 * DefaultConfigurationCustomizer / spring.jooq.render-* properties are not
 * reliably applied, so we own the DSLContext construction here.
 *
 * TransactionAwareDataSourceProxy ensures Spring @Transactional methods still
 * participate in the correct JDBC connection/transaction.
 */
@Configuration
public class JooqConfig {

    @Bean
    @Primary
    public DSLContext dslContext(DataSource dataSource) {
        DataSourceConnectionProvider connectionProvider =
                new DataSourceConnectionProvider(new TransactionAwareDataSourceProxy(dataSource));

        DefaultConfiguration configuration = new DefaultConfiguration();
        configuration.set(connectionProvider);
        configuration.set(SQLDialect.POSTGRES);
        configuration.setSettings(new Settings()
                .withRenderNameCase(RenderNameCase.LOWER)
                .withRenderQuotedNames(RenderQuotedNames.NEVER));

        return new DefaultDSLContext(configuration);
    }
}
