package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import com.mongodb.client.MongoCollection;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataBindingServiceTest {
    @Test
    void executesOnlyApprovedDatasetThroughGraalPy() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        MongoCollection<Document> collection = mock(MongoCollection.class);
        when(mongo.getCollection("approved_pricing_records")).thenReturn(collection);
        when(collection.countDocuments()).thenReturn(3L);
        when(mongo.find(any(Query.class), eq(Document.class), eq("approved_pricing_records")))
                .thenReturn(List.of(
                        new Document("sku", "SKU-100").append("basePrice", 100.0).append("demandScore", 0.4).append("approved", true),
                        new Document("sku", "SKU-200").append("basePrice", 250.0).append("demandScore", 0.8).append("approved", true)
                ));

        DataBindingService.DataBindingResult result =
                new DataBindingService(mongo).executeApprovedDataset("standard-pricing");

        assertThat(result.provider()).isEqualTo("in-process-graalpy");
        assertThat(result.sourceRows()).isEqualTo(2);
        assertThat(result.transformedRows()).extracting("adjustedPrice").containsExactly(102.0, 260.0);
    }
}
