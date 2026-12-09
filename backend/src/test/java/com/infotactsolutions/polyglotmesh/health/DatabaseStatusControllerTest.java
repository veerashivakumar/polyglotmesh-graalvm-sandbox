package com.infotactsolutions.polyglotmesh.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

class DatabaseStatusControllerTest {
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final MongoDatabase database = mock(MongoDatabase.class);
    private final DatabaseStatusController controller = new DatabaseStatusController(mongoTemplate);

    @Test
    void reportsPingConnectivityWithoutClaimingHistoryWritesWereVerified() {
        when(mongoTemplate.getDb()).thenReturn(database);
        when(database.getName()).thenReturn("polyglotmesh");
        when(database.runCommand(any(Document.class))).thenReturn(new Document("ok", 1));

        var status = controller.status().block();

        assertThat(status).isNotNull();
        assertThat(status.status()).isEqualTo("CONNECTED");
        assertThat(status.database()).isEqualTo("polyglotmesh");
        assertThat(status.historyPersistenceEnabled()).isNull();
    }

    @Test
    void reportsMongoUnavailableWhenPingFails() {
        when(mongoTemplate.getDb()).thenReturn(database);
        when(database.runCommand(any(Document.class))).thenThrow(new IllegalStateException("offline"));

        var status = controller.status().block();

        assertThat(status).isNotNull();
        assertThat(status.status()).isEqualTo("DISCONNECTED");
        assertThat(status.historyPersistenceEnabled()).isFalse();
    }
}
