package com.infotactsolutions.polyglotmesh.execution;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ExecutionRecordRepository extends MongoRepository<ExecutionRecord, String> { }
