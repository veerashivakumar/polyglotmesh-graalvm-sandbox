package com.infotactsolutions.polyglotmesh.execution;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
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
    private final String pythonWorkerImage;
    private final String rubyWorkerImage;

    @Autowired
    public ContainerExecutionProvider(ObjectMapper mapper,
                                      @Value("${polyglotmesh.execution.worker-image}") String workerImage,
                                      @Value("${polyglotmesh.execution.python-worker-image}") String pythonWorkerImage,
                                      @Value("${polyglotmesh.execution.ruby-worker-image}") String rubyWorkerImage) {
        this(mapper, ContainerExecutionProvider::launch, workerImage, pythonWorkerImage, rubyWorkerImage,
                ContainerExecutionProvider::removeContainer);
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher) {
        this(mapper, launcher, "polyglotmesh-js-worker:day5", "polyglotmesh-python-worker:day19",
                "polyglotmesh-ruby-worker:day20", ContainerExecutionProvider::removeContainer);
    }

    ContainerExecutionProvider(ObjectMapper mapper, String workerImage) {
        this(mapper, workerImage, "polyglotmesh-python-worker:day19", "polyglotmesh-ruby-worker:day20");
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher,
                               String workerImage, Consumer<String> containerRemover) {
        this(mapper, launcher, workerImage, "polyglotmesh-python-worker:day19",
                "polyglotmesh-ruby-worker:day20", containerRemover);
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher,
                               String workerImage, String pythonWorkerImage, Consumer<String> containerRemover) {
        this(mapper, launcher, workerImage, pythonWorkerImage, "polyglotmesh-ruby-worker:day20",
                containerRemover);
    }

    ContainerExecutionProvider(ObjectMapper mapper, Function<String[], Process> launcher,
                               String workerImage, String pythonWorkerImage, String rubyWorkerImage,
                               Consumer<String> containerRemover) {
        if (workerImage == null || workerImage.isBlank() || pythonWorkerImage == null || pythonWorkerImage.isBlank()
                || rubyWorkerImage == null || rubyWorkerImage.isBlank())
            throw new IllegalArgumentException("All worker images must be configured.");
        this.mapper = mapper;
        this.launcher = launcher;
        this.workerImage = workerImage;
        this.pythonWorkerImage = pythonWorkerImage;
        this.rubyWorkerImage = rubyWorkerImage;
        this.containerRemover = containerRemover;
    }

    @Override
    public ExecutionResponse execute(String language, String code) {
        String id = java.util.UUID.randomUUID().toString();
        String containerName = "polyglotmesh-worker-" + id;
        boolean python = "python".equals(language);
        boolean ruby = "ruby".equals(language);
        String image = python ? pythonWorkerImage : ruby ? rubyWorkerImage : workerImage;
        var dockerArguments = new ArrayList<String>();
        Collections.addAll(dockerArguments, "docker", "run", "--rm", "-i", "--name=" + containerName,
                "--network=none", "--read-only", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                "--memory=128m", "--cpus=0.50", "--pids-limit=32", "--user=65534:65534",
                "--tmpfs=/tmp:rw,noexec,nosuid,size=16m");
        if ("javascript".equals(language) || "js".equals(language)) {
            dockerArguments.add("--tmpfs=/graal-cache:rw,exec,nosuid,nodev,size=32m,uid=65534,gid=65534,mode=0700");
        }
        dockerArguments.add(image);
        Process process;
        try {
            process = launcher.apply(dockerArguments.toArray(String[]::new));
        } catch (UnavailableException exception) {
            throw unavailable();
        }

        boolean cleanupRequested = false;
        CompletableFuture.runAsync(() -> discard(process.getErrorStream()));
        CompletableFuture<byte[]> workerOutput = CompletableFuture.supplyAsync(
                () -> readResponse(process.getInputStream()));
        try {
            byte[] input = mapper.writeValueAsBytes(new WorkerRequest(id, language, code));
            try (OutputStream workerInput = process.getOutputStream()) {
                workerInput.write(input);
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                containerRemover.accept(containerName);
                cleanupRequested = true;
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                        languageName(language) + " execution exceeded the worker time limit.");
            }
            if (process.exitValue() != 0) {
                if (!cleanupRequested) {
                    containerRemover.accept(containerName);
                    cleanupRequested = true;
                }
                throw workerFailed();
            }
            byte[] response = workerOutput.join();
            if (response.length > MAX_WORKER_RESPONSE) {
                if (!cleanupRequested) {
                    containerRemover.accept(containerName);
                    cleanupRequested = true;
                }
                throw workerFailed();
            }
            ExecutionResponse executionResponse = mapper.readValue(response, ExecutionResponse.class);
            if (!isValidWorkerResponse(executionResponse, language)) {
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

    private static boolean isValidWorkerResponse(ExecutionResponse response, String language) {
        return response != null
                && response.executionId() != null
                && !response.executionId().isBlank()
                && language.equals(response.language())
                && response.status() != null
                && response.output() != null
                && (response.stderr() == null || response.stderr().length() <= ExecutionService.MAX_OUTPUT_BYTES + 64)
                && response.executionTimeMs() >= 0;
    }

    private static String languageName(String language) {
        if ("python".equals(language)) return "Python";
        if ("ruby".equals(language)) return "Ruby";
        return "JavaScript";
    }

    private static void discard(InputStream stream) {
        try (stream) {
            stream.transferTo(OutputStream.nullOutputStream());
        } catch (IOException exception) {
            LOGGER.debug("Could not drain worker launcher diagnostics.");
        }
    }

    private static byte[] readResponse(InputStream stream) {
        try (stream; var response = new ByteArrayOutputStream(MAX_WORKER_RESPONSE)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                int remaining = MAX_WORKER_RESPONSE + 1 - response.size();
                if (remaining > 0) {
                    response.write(buffer, 0, Math.min(count, remaining));
                }
            }
            return response.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the worker response.", exception);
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

    private static Process launch(String[] arguments) {
        try {
            return new ProcessBuilder(arguments).start();
        } catch (IOException exception) {
            throw new UnavailableException();
        }
    }

    static final class UnavailableException extends RuntimeException { }

    private record WorkerRequest(String executionId, String language, String code) { }
}
