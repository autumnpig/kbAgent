package com.kbagent.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StreamEventSequenceTest {
    @Test
    void acceptsGeneratingSequenceAndSingleTerminal() {
        StreamEventSequence sequence = new StreamEventSequence();
        sequence.accept(StreamEvent.start("r", "u", "a"));
        sequence.accept(StreamEvent.status("r", "u", "a", "RETRIEVING"));
        sequence.accept(StreamEvent.status("r", "u", "a", "GENERATING"));
        sequence.accept(StreamEvent.delta("r", "u", "a", "第一个"));
        sequence.accept(StreamEvent.delta("r", "u", "a", "第二个"));
        sequence.accept(StreamEvent.citations("r", "u", "a", List.of()));
        sequence.accept(new StreamEvent("done", "r", "u", "a", null, null, false, List.of(), null, null, null, null));
        assertThatThrownBy(() -> sequence.accept(StreamEvent.terminal("error", "r", "u", "a", "E", "错")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsRefusalWithoutGeneratingOrDelta() {
        StreamEventSequence sequence = new StreamEventSequence();
        sequence.accept(StreamEvent.start("r", "u", "a"));
        sequence.accept(StreamEvent.status("r", "u", "a", "RETRIEVING"));
        sequence.accept(StreamEvent.citations("r", "u", "a", List.of()));
        sequence.accept(new StreamEvent("done", "r", "u", "a", null, null, true, List.of(), null, null, null, null));
    }

    @Test
    void rejectsDeltaBeforeGenerating() {
        StreamEventSequence sequence = new StreamEventSequence();
        sequence.accept(StreamEvent.start("r", "u", "a"));
        assertThatThrownBy(() -> sequence.accept(StreamEvent.delta("r", "u", "a", "非法")))
                .isInstanceOf(IllegalStateException.class);
    }
}
