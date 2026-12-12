package com.infotactsolutions.polyglotmesh.execution;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.HashMap;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.io.IOAccess;

class HashMapInteropServiceTest {
    @Test
    void graalpyMutatesTheJavaHashMapAndReturnsVerifiedValue() {
        HashMapInteropService.Demonstration result = new HashMapInteropService().demonstrate();

        assertThat(result.provider()).isEqualTo("in-process-graalpy");
        assertThat(result.sameJavaObjectObserved()).isTrue();
        assertThat(result.input()).containsEntry("price", 100.0);
        assertThat(result.result()).containsEntry("finalPrice", 90.0);
    }

    @Test
    void graalpyMutatesTheOriginalBoundHashMapWithoutSerialization() {
        HashMap<String, Object> original = new HashMap<>();
        original.put("finalPrice", 0.0);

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
            context.getBindings("python").putMember("java_pricing", original);
            context.eval("python", "java_pricing['finalPrice'] = 90.0");
        }

        assertThat(original).containsEntry("finalPrice", 90.0);
    }
}
