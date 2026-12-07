package dev.frost.core;

import java.util.ArrayDeque;

/** Clicks per second over a sliding one-second window. */
public final class CpsCounter {
    private final ArrayDeque<Long> clicks = new ArrayDeque<>();
    public synchronized void click(long nowMillis) { clicks.addLast(nowMillis); }
    public synchronized int cps(long nowMillis) {
        while (!clicks.isEmpty() && nowMillis - clicks.peekFirst() >= 1000) clicks.pollFirst();
        return clicks.size();
    }
}
