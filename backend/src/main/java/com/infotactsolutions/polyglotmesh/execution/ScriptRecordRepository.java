package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ScriptRecordRepository extends MongoRepository<ScriptRecord, String> {
    List<ScriptRecord> findAllByOrderByUpdatedAtDesc();
}
