package com.kbagent.rag;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class StreamRegistryTest {
    @Test
    void cancellationInterruptsBoundWorkerAndIsIdempotent() throws Exception {
        StreamRegistry registry = new StreamRegistry();
        StreamRegistry.RunningStream stream = registry.register("message");
        CountDownLatch interrupted = new CountDownLatch(1);
        Thread worker = Thread.ofVirtual().start(() -> {
            stream.bind(Thread.currentThread());
            try { Thread.sleep(10_000); } catch (InterruptedException exception) { interrupted.countDown(); }
        });

        assertThat(registry.cancel("message")).isTrue();
        assertThat(registry.cancel("message")).isFalse();
        assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();
        registry.remove("message", stream);
        worker.join();
    }
}
