package dev.frost.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Suppresses duplicates (same direction + player + amount) inside a time window.
 * Needed because Minecraft can deliver one chat line through several client events.
 * Trade-off: two genuinely identical payments within the window count as one.
 */
public final class DedupCache {
    private final Map<String, Long> seen = new HashMap<>();
    private long windowMillis;

    public DedupCache(long windowMillis) { this.windowMillis = windowMillis; }
    public void setWindowMillis(long w) { this.windowMillis = w; }

    /** @return true if this event is new and should be processed. */
    public synchronized boolean firstSighting(PaymentEvent e) {
        long now = e.epochMillis();
        for (Iterator<Long> it = seen.values().iterator(); it.hasNext(); )
            if (now - it.next() > windowMillis) it.remove();
        String key = e.direction() + "|" + e.player().toLowerCase() + "|" + e.amount().stripTrailingZeros();
        Long prev = seen.get(key);
        if (prev != null && now - prev <= windowMillis) return false;
        seen.put(key, now);
        return true;
    }
}
