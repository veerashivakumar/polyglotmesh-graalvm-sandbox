package com.infotactsolutions.polyglotmesh.execution;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class HashMapInteropServiceTest {
    @Test
    void graalpyMutatesTheJavaHashMapAndReturnsVerifiedValue() {
        HashMapInteropService.Demonstration result = new HashMapInteropService().demonstrate();

        assertThat(result.provider()).isEqualTo("in-process-graalpy");
        assertThat(result.sameJavaObjectObserved()).isTrue();
        assertThat(result.input()).containsEntry("price", 100.0);
        assertThat(result.result()).containsEntry("finalPrice", 90.0);
    }
}
