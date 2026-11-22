package com.bw.jAncestryChart.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;

/**
 * Back and forward through the charts shown, like a web browser: showing another chart makes the current one
 * reachable with {@link #back}, and going back makes it reachable again with {@link #forward}.
 *
 * @param <T> what describes a chart
 */
final class ChartHistory<T> {

    /** The oldest charts are forgotten beyond this many. */
    static final int LIMIT = 200;

    private final Deque<T> back = new ArrayDeque<>();
    private final Deque<T> forward = new ArrayDeque<>();

    /**
     * Another chart is shown instead of {@code current}: {@code current} can be gone back to, and the charts
     * that could be gone forward to are forgotten.
     */
    void leave(T current) {
        Objects.requireNonNull(current);
        if (!current.equals(back.peek())) {
            back.push(current);
            if (back.size() > LIMIT) {
                back.removeLast();
            }
        }
        forward.clear();
    }

    /** The previous chart, if there is one; {@code current} can then be gone forward to. */
    Optional<T> back(T current) {
        return step(back, forward, current);
    }

    /** The chart that was left by going back, if there is one; {@code current} can then be gone back to. */
    Optional<T> forward(T current) {
        return step(forward, back, current);
    }

    private static <T> Optional<T> step(Deque<T> from, Deque<T> to, T current) {
        Objects.requireNonNull(current);
        if (from.isEmpty()) {
            return Optional.empty();
        }
        to.push(current);
        return Optional.of(from.pop());
    }

    /** The chart {@link #back} would show, or {@code null}. */
    T previous() {
        return back.peek();
    }

    /** The chart {@link #forward} would show, or {@code null}. */
    T next() {
        return forward.peek();
    }

    /** Forgets everything (another file was opened). */
    void clear() {
        back.clear();
        forward.clear();
    }
}
