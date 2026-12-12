package com.infotactsolutions.polyglotmesh.execution;

import java.util.HashMap;
import java.util.Map;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class HashMapInteropService {
    public record Demonstration(Map<String, Object> input, Map<String, Object> result,
                               boolean sameJavaObjectObserved, String provider) {}

    public Demonstration demonstrate() {
        HashMap<String, Object> values = new HashMap<>();
        values.put("price", 100.0);
        values.put("discountPercent", 10.0);
        values.put("finalPrice", 0.0);
        Map<String, Object> initial = new HashMap<>(values);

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
            context.getBindings("python").putMember("java_pricing", values);
            Value result = context.eval("python",
                    "java_pricing['finalPrice'] = java_pricing['price'] * (1 - java_pricing['discountPercent'] / 100)");
            Object finalPrice = values.get("finalPrice");
            if (result == null || finalPrice == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "GraalPy did not return the expected Java object result.");
            }
            Map<String, Object> resultCopy = new HashMap<>(values);
            return new Demonstration(initial,
                    resultCopy, Double.compare((Double) finalPrice, 90.0) == 0, "in-process-graalpy");
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException | LinkageError exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Same-JVM GraalPy interoperability is unavailable.", exception);
        }
    }
}
