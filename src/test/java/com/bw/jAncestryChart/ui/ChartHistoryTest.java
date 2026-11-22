package com.bw.jAncestryChart.ui;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChartHistoryTest {

    @Test
    void goesBackAndForwardLikeABrowser() {
        ChartHistory<String> history = new ChartHistory<>();
        assertNull(history.previous());
        assertTrue(history.back("A").isEmpty(), "nothing to go back to yet");

        history.leave("A");             // A -> B
        history.leave("B");             // B -> C
        assertEquals("B", history.previous());
        assertNull(history.next());

        assertEquals(Optional.of("B"), history.back("C"));
        assertEquals(Optional.of("A"), history.back("B"));
        assertTrue(history.back("A").isEmpty(), "A was the first chart");
        assertEquals("B", history.next());

        assertEquals(Optional.of("B"), history.forward("A"));
        assertEquals(Optional.of("C"), history.forward("B"));
        assertTrue(history.forward("C").isEmpty());
        assertEquals("B", history.previous());
    }

    @Test
    void showingAnotherChartForgetsTheWayForward() {
        ChartHistory<String> history = new ChartHistory<>();
        history.leave("A");
        assertEquals(Optional.of("A"), history.back("B"));
        assertEquals("B", history.next());
        history.leave("A");             // from A to D instead of B
        assertNull(history.next(), "B can no longer be gone forward to");
        assertEquals(Optional.of("A"), history.back("D"));
    }

    @Test
    void theSameChartIsNotRememberedTwiceInARow() {
        ChartHistory<String> history = new ChartHistory<>();
        history.leave("A");
        history.leave("A");
        assertEquals(Optional.of("A"), history.back("B"));
        assertTrue(history.back("A").isEmpty());
    }

    @Test
    void forgetsTheOldestChartsBeyondTheLimit() {
        ChartHistory<Integer> history = new ChartHistory<>();
        for (int i = 0; i < ChartHistory.LIMIT + 10; i++) {
            history.leave(i);
        }
        int steps = 0;
        Integer current = -1;
        for (Optional<Integer> back = history.back(current); back.isPresent(); back = history.back(current)) {
            current = back.get();
            steps++;
        }
        assertEquals(ChartHistory.LIMIT, steps);
        assertEquals(10, current, "the oldest ten are forgotten");
    }

    @Test
    void clearForgetsEverything() {
        ChartHistory<String> history = new ChartHistory<>();
        history.leave("A");
        history.leave("B");
        history.back("C");
        history.clear();
        assertNull(history.previous());
        assertNull(history.next());
    }
}
