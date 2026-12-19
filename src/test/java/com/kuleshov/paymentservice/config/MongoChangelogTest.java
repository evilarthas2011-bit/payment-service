package com.kuleshov.paymentservice.config;

import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.resource.ClassLoaderResourceAccessor;
import liquibase.resource.ResourceAccessor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MongoDB Liquibase changelog parsing tests")
class MongoChangelogTest {

    @Test
    @DisplayName("master changelog includes collection and index changesets")
    void shouldParseMasterChangelog() throws Exception {
        ResourceAccessor accessor = new ClassLoaderResourceAccessor();
        String changeLogFile = "db/changelog/db.changelog-master.yaml";

        DatabaseChangeLog changeLog = ChangeLogParserFactory.getInstance()
                .getParser(changeLogFile, accessor)
                .parse(changeLogFile, new ChangeLogParameters(), accessor);

        assertThat(changeLog.getChangeSets()).hasSize(2);

        ChangeSet collectionChangeSet = changeLog.getChangeSets().get(0);
        assertThat(collectionChangeSet.getId()).isEqualTo("001-create-payments-collection");
        assertThat(collectionChangeSet.getChanges()).hasSize(1);
        assertThat(collectionChangeSet.getChanges().get(0).getClass().getSimpleName())
                .isEqualTo("CreateCollectionChange");

        ChangeSet indexChangeSet = changeLog.getChangeSets().get(1);
        assertThat(indexChangeSet.getId()).isEqualTo("002-create-payments-indexes");
        assertThat(indexChangeSet.getChanges()).hasSize(6);
        assertThat(indexChangeSet.getChanges())
                .allSatisfy(change -> assertThat(change.getClass().getSimpleName())
                        .isEqualTo("CreateIndexChange"));
    }
}
