package dev.frost.core;

import java.util.Optional;

/** Glue: parse a chat line, drop duplicates, record stats. Returns the event to notify about. */
public final class PaymentService {
    private final PaymentParser parser;
    private final DedupCache dedup;
    private final StatsStore stats;

    public PaymentService(PaymentParser parser, DedupCache dedup, StatsStore stats) {
        this.parser = parser; this.dedup = dedup; this.stats = stats;
    }

    public Optional<PaymentEvent> onChatLine(String rawLine, long nowMillis) {
        Optional<PaymentEvent> ev = parser.parse(rawLine, nowMillis);
        if (ev.isEmpty() || !dedup.firstSighting(ev.get())) return Optional.empty();
        stats.add(ev.get());
        return ev;
    }
}
