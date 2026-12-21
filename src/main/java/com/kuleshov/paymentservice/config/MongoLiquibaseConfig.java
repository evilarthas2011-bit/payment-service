package com.kuleshov.paymentservice.config;

import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.exception.LiquibaseException;
import liquibase.ext.mongodb.database.MongoConnection;
import liquibase.ext.mongodb.database.MongoLiquibaseDatabase;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "app.liquibase", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MongoLiquibaseConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoLiquibaseConfig.class);

    @Bean
    public Liquibase liquibase(MongoClient mongoClient,
                               MongoLiquibaseProperties properties,
                               @Value("${spring.data.mongodb.uri}") String mongoUri,
                               @Value("${spring.data.mongodb.database}") String databaseName) {
        MongoConnection connection = new MongoConnection();
        connection.setConnectionString(new ConnectionString(mongoUri));
        connection.setMongoClient(mongoClient);
        connection.setMongoDatabase(mongoClient.getDatabase(databaseName));

        MongoLiquibaseDatabase database = new MongoLiquibaseDatabase();
        database.setConnection(connection);
        database.setDefaultCatalogName(databaseName);
        database.setDefaultSchemaName(databaseName);

        String changeLog = properties.changeLog().replace("classpath:", "");
        Liquibase liquibase = new Liquibase(changeLog, new ClassLoaderResourceAccessor(), database);

        try {
            liquibase.update(new Contexts());
            log.info("MongoDB Liquibase migration completed: database={}, changelog={}", databaseName, changeLog);
        } catch (LiquibaseException ex) {
            throw new IllegalStateException("MongoDB Liquibase migration failed", ex);
        }

        return liquibase;
    }
}
