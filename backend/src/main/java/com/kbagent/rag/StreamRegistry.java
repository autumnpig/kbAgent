package com.kbagent.rag;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class StreamRegistry {
    private final ConcurrentHashMap<String, RunningStream> streams = new ConcurrentHashMap<>();

    public RunningStream register(String messageId) {
        RunningStream stream = new RunningStream();
        RunningStream existing = streams.putIfAbsent(messageId, stream);
        return existing == null ? stream : existing;
    }

    public boolean cancel(String messageId) {
        RunningStream stream = streams.get(messageId);
        return stream != null && stream.cancel();
    }

    public String partialContent(String messageId) {
        RunningStream stream = streams.get(messageId);
        return stream == null ? "" : stream.partialContent();
    }

    public void remove(String messageId, RunningStream stream) {
        streams.remove(messageId, stream);
    }

    public static final class RunningStream {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private volatile Thread thread;
        private final StringBuffer partialContent = new StringBuffer();

        public void bind(Thread thread) {
            this.thread = thread;
            if (cancelled.get()) thread.interrupt();
        }
        public boolean cancel() {
            if (!cancelled.compareAndSet(false, true)) return false;
            Thread active = thread;
            if (active != null) active.interrupt();
            return true;
        }
        public boolean cancelled() { return cancelled.get() || Thread.currentThread().isInterrupted(); }
        public void check() { if (cancelled()) throw new StreamCancelledException(); }
        public void append(String token) { partialContent.append(token); }
        public String partialContent() { return partialContent.toString(); }
    }
}
