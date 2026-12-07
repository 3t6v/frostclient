package dev.frost.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a raw chat line into a PaymentEvent. Pure logic, no Minecraft dependency. */
public final class PaymentParser {
    private static final Pattern FORMAT_CODES = Pattern.compile("(?i)[§&][0-9A-FK-OR]");

    private final List<PaymentPattern> patterns = new ArrayList<>();
    private final List<PaymentRule> rules = new ArrayList<>();

    public PaymentParser(List<PaymentPattern> patterns, List<PaymentRule> rules) {
        this.patterns.addAll(patterns);
        this.rules.addAll(rules);
    }

    /** EXAMPLE formats only. The real DonutSMP wording must be confirmed and edited. */
    public static List<PaymentPattern> defaultPatterns() {
        return List.of(
            PaymentPattern.of("received-paid-you",
                "^(?<player>\\w{3,16}) (?:paid|sent) you \\$?\\s*(?<amount>[0-9][0-9,.]*[KMBT]?)\\b",
                Direction.INCOMING),
            PaymentPattern.of("received-from",
                "received \\$?\\s*(?<amount>[0-9][0-9,.]*[KMBT]?) from (?<player>\\w{3,16})",
                Direction.INCOMING),
            PaymentPattern.of("sent-to",
                "^you (?:paid|sent) (?<player>\\w{3,16}) \\$?\\s*(?<amount>[0-9][0-9,.]*[KMBT]?)\\b",
                Direction.OUTGOING));
    }

    /**
     * Works for any amount of 1M or more, by the decimal ending in millions:
     * whole millions (10M, 25M, 100M) = Paper, x.1M = Arrow, x.2M = Blackjack.
     * Anything else (250K, 7.3M ...) still shows a toast, with the paper icon.
     */
    public static List<PaymentRule> defaultRules() {
        return List.of(
            PaymentRule.fractionSuffix("paper", "Paper", "minecraft:paper", "0", "1M"),
            PaymentRule.fractionSuffix("arrow", "Arrow", "minecraft:arrow", "0.1", "1M"),
            PaymentRule.fractionSuffix("blackjack", "Blackjack", "minecraft:diamond", "0.2", "1M"));
    }

    public Optional<PaymentEvent> parse(String rawLine, long nowMillis) {
        if (rawLine == null) return Optional.empty();
        String line = FORMAT_CODES.matcher(rawLine).replaceAll("").trim();
        for (PaymentPattern p : patterns) {
            Matcher m = p.regex().matcher(line);
            if (!m.find()) continue;
            Optional<BigDecimal> amount = Amounts.parse(m.group("amount"));
            if (amount.isEmpty()) continue;
            return Optional.of(new PaymentEvent(nowMillis, m.group("player"), amount.get(),
                p.direction(), classify(amount.get())));
        }
        return Optional.empty();
    }

    /** EXACT rules win over FRACTION_SUFFIX rules; otherwise first match in list order. */
    public Optional<PaymentRule> classify(BigDecimal amount) {
        for (PaymentRule r : rules)
            if (r.mode() == PaymentRule.Mode.EXACT && r.matches(amount)) return Optional.of(r);
        for (PaymentRule r : rules)
            if (r.mode() == PaymentRule.Mode.FRACTION_SUFFIX && r.matches(amount)) return Optional.of(r);
        return Optional.empty();
    }
}
