package com.kbagent.rag;

final class StreamEventSequence {
    private State state = State.NEW;

    synchronized void accept(StreamEvent event) {
        State next = null;
        if ("start".equals(event.type()) && state == State.NEW) next = State.STARTED;
        else if ("status".equals(event.type()) && state == State.STARTED && "RETRIEVING".equals(event.status())) next = State.RETRIEVING;
        else if ("status".equals(event.type()) && state == State.RETRIEVING && "GENERATING".equals(event.status())) next = State.GENERATING;
        else if ("delta".equals(event.type()) && state == State.GENERATING) next = State.GENERATING;
        else if ("citations".equals(event.type()) && (state == State.RETRIEVING || state == State.GENERATING)) next = State.CITATIONS;
        else if ("done".equals(event.type()) && state == State.CITATIONS) next = State.TERMINAL;
        else if (("error".equals(event.type()) || "cancelled".equals(event.type())) && state != State.NEW && state != State.TERMINAL) next = State.TERMINAL;
        if (next == null) throw new IllegalStateException("非法 SSE 事件顺序: " + state + " -> " + event.type());
        state = next;
    }

    private enum State { NEW, STARTED, RETRIEVING, GENERATING, CITATIONS, TERMINAL }
}
