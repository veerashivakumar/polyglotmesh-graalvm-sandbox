package com.infotactsolutions.polyglotmesh.execution;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@ConditionalOnProperty(name = "polyglotmesh.execution.provider", havingValue = "docker", matchIfMissing = true)
public class ContainerExecutionProvider implements ExecutionProvider {
    private static final Logger LOGGER = LoggerFactory.getLogger(ContainerExecutionProvider.class);
    private static final int MAX_WORKER_RESPONSE = 128_000;
    private static final long TIMEOUT_SECONDS = 20;
    private final ObjectMapper mapper;
    private final Function<String[], Process> launcher;
    private final Consumer<String> containerRemover;
    private final String workerImage;

    @Autowired
    public ContainerExecutionProvider(ObjectMapper mapper,
                                      @Value("${polyglotmesh.execution.worker-image}") String workerImage) {
        this(mapper, args -> {
            try {
                return new ProcessBuilder(args).start();
            } catch (IOException exception) {
                throw new UnavailableException();
            }
        }, workerImage, ContainerExecutionProvider::removeContainer);
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher) {
        this(mapper, launcher, "polyglotmesh-js-worker:day5", ContainerExecutionProvider::removeContainer);
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher,
                               String workerImage, Consumer<String> containerRemover) {
        if (workerImage == null || workerImage.isBlank()) {
            throw new IllegalArgumentException("The worker image must be configured.");
        }
        this.mapper = mapper;
        this.launcher = launcher;
        this.workerImage = workerImage;
        this.containerRemover = containerRemover;
    }

    @Override
    public ExecutionResponse execute(String code) {
        String id = java.util.UUID.randomUUID().toString();
        String containerName = "polyglotmesh-worker-" + id;
        Process process;
        try {
            process = launcher.apply(new String[] {
                    "docker", "run", "--rm", "-i", "--name=" + containerName,
                    "--network=none", "--read-only", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                    "--memory=128m", "--cpus=0.50", "--pids-limit=32", "--user=65534:65534",
                    "--tmpfs=/tmp:rw,noexec,nosuid,size=16m",
                    "--tmpfs=/graal-cache:rw,exec,nosuid,nodev,size=32m,uid=65534,gid=65534,mode=0700",
                    workerImage
            });
        } catch (UnavailableException exception) {
            throw unavailable();
        }

        boolean cleanupRequested = false;
        CompletableFuture.runAsync(() -> discard(process.getErrorStream()));
        try {
            byte[] input = mapper.writeValueAsBytes(new WorkerRequest(id, "javascript", code));
            try (OutputStream workerInput = process.getOutputStream()) {
                workerInput.write(input);
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                containerRemover.accept(containerName);
                cleanupRequested = true;
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                        "JavaScript execution exceeded the worker time limit.");
            }
            byte[] response = process.getInputStream().readNBytes(MAX_WORKER_RESPONSE + 1);
            if (process.exitValue() != 0 || response.length > MAX_WORKER_RESPONSE) {
                if (!cleanupRequested) {
                    containerRemover.accept(containerName);
                    cleanupRequested = true;
                }
                throw workerFailed();
            }
            ExecutionResponse executionResponse = mapper.readValue(response, ExecutionResponse.class);
            if (!isValidWorkerResponse(executionResponse)) {
                if (!cleanupRequested) {
                    containerRemover.accept(containerName);
                    cleanupRequested = true;
                }
                throw workerFailed();
            }
            return executionResponse;
        } catch (InterruptedException exception) {
            process.destroyForcibly();
            if (!cleanupRequested) {
                containerRemover.accept(containerName);
                cleanupRequested = true;
            }
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Execution was interrupted; worker cleanup was requested.");
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            if (!cleanupRequested) {
                containerRemover.accept(containerName);
                cleanupRequested = true;
            }
            throw workerFailed();
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                if (!cleanupRequested) {
                    containerRemover.accept(containerName);
                    cleanupRequested = true;
                }
            }
            closeQuietly(process.getOutputStream());
            closeQuietly(process.getInputStream());
            closeQuietly(process.getErrorStream());
        }
    }

    private static boolean isValidWorkerResponse(ExecutionResponse response) {
        return response != null
                && response.executionId() != null
                && !response.executionId().isBlank()
                && "javascript".equals(response.language())
                && response.status() != null
                && response.output() != null
                && response.executionTimeMs() >= 0;
    }

    private static void discard(InputStream stream) {
        try (stream) {
            stream.transferTo(OutputStream.nullOutputStream());
        } catch (IOException exception) {
            LOGGER.debug("Could not drain worker launcher diagnostics.");
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception exception) {
            LOGGER.debug("Could not close a worker process stream.");
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Isolated execution worker is unavailable. Build the worker image and ensure Docker is running.");
    }

    private static ResponseStatusException workerFailed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Execution worker failed to start or exited unexpectedly.");
    }

    private static void removeContainer(String name) {
        Process cleanup = null;
        try {
            cleanup = new ProcessBuilder("docker", "rm", "--force", name)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!cleanup.waitFor(3, TimeUnit.SECONDS)) {
                cleanup.destroyForcibly();
                LOGGER.warn("Could not confirm cleanup of worker container {} before the cleanup deadline.", name);
            } else if (cleanup.exitValue() != 0) {
                LOGGER.warn("Docker did not confirm cleanup of worker container {}.", name);
            }
        } catch (InterruptedException exception) {
            if (cleanup != null) {
                cleanup.destroyForcibly();
            }
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while requesting cleanup of worker container {}.", name);
        } catch (IOException exception) {
            LOGGER.warn("Could not request cleanup of worker container {}.", name);
        }
    }

    static final class UnavailableException extends RuntimeException { }

    private record WorkerRequest(String executionId, String language, String code) { }
}
