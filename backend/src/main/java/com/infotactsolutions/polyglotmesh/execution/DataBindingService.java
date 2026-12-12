package com.infotactsolutions.polyglotmesh.execution;

import com.mongodb.client.MongoCollection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DataBindingService {
    private static final String COLLECTION = "approved_pricing_records";
    private final MongoTemplate mongoTemplate;

    public DataBindingService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public List<String> approvedDatasets() {
        ensureSampleData();
        return List.of("standard-pricing");
    }

    public DataBindingResult executeApprovedDataset(String dataset) {
        if (!"standard-pricing".equals(dataset)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only the approved standard-pricing dataset is available.");
        }
        ensureSampleData();
        List<Document> rows = mongoTemplate.find(
                Query.query(Criteria.where("approved").is(true)).limit(100),
                Document.class, COLLECTION);
        List<HashMap<String, Object>> hostRows = rows.stream()
                .map(row -> new HashMap<String, Object>(Map.of(
                        "sku", row.getString("sku"),
                        "basePrice", ((Number) row.get("basePrice")).doubleValue(),
                        "demandScore", ((Number) row.get("demandScore")).doubleValue()
                )))
                .toList();

        try (Context context = Context.newBuilder("python")
                .allowHostAccess(HostAccess.ALL)
                .allowHostClassLookup(name -> false)
                .allowIO(IOAccess.NONE)
                .allowEnvironmentAccess(org.graalvm.polyglot.EnvironmentAccess.NONE)
                .allowNativeAccess(false)
                .allowCreateThread(false)
                .allowCreateProcess(false)
                .allowValueSharing(true)
                .build()) {
            context.getBindings("python").putMember("pricing_rows", hostRows);
            context.eval("python",
                    "transformed = [{\"sku\": row[\"sku\"], \"adjustedPrice\": round(row[\"basePrice\"] * (1 + row[\"demandScore\"] * 0.05), 2)} for row in pricing_rows]");
            Value transformed = context.getBindings("python").getMember("transformed");
            List<Map<String, Object>> output = new ArrayList<>();
            if (transformed != null && transformed.hasArrayElements()) {
                for (long i = 0; i < transformed.getArraySize(); i++) {
                    Value row = transformed.getArrayElement(i);
                    Map<String, Object> item = new LinkedHashMap<>();
                    Map<?, ?> pythonRow = row.as(Map.class);
                    item.put("sku", String.valueOf(pythonRow.get("sku")));
                    item.put("adjustedPrice", ((Number) pythonRow.get("adjustedPrice")).doubleValue());
                    output.add(item);
                }
            }
            if (output.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "GraalPy did not produce transformed MongoDB rows.");
            }
            return new DataBindingResult(dataset, "in-process-graalpy", hostRows.size(), output);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException | LinkageError exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Same-JVM Python data transformation is unavailable.", exception);
        }
    }

    private void ensureSampleData() {
        MongoCollection<Document> collection = mongoTemplate.getCollection(COLLECTION);
        if (collection.countDocuments() == 0) {
            List<Document> seed = List.of(
                    new Document("sku", "SKU-100").append("basePrice", 100.0).append("demandScore", 0.4).append("approved", true),
                    new Document("sku", "SKU-200").append("basePrice", 250.0).append("demandScore", 0.8).append("approved", true),
                    new Document("sku", "SKU-300").append("basePrice", 75.0).append("demandScore", 0.2).append("approved", true)
            );
            collection.insertMany(seed);
        }
    }

    public record DataBindingResult(String dataset, String provider, int sourceRows,
                                    List<Map<String, Object>> transformedRows) {}
}
