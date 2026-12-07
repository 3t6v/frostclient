package dev.frost.core;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.Optional;

/** Dependency-free tests. Run: see README. Exits non-zero on any failure. */
public class CoreSelfTest {
    static int fail = 0, pass = 0;
    static void check(String name, boolean ok) {
        if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }
    static BigDecimal bd(String s) { return new BigDecimal(s); }

    public static void main(String[] a) throws Exception {
        // --- amounts
        check("10M", Amounts.parse("10M").get().compareTo(bd("10000000")) == 0);
        check("10.1M", Amounts.parse("10.1M").get().compareTo(bd("10100000")) == 0);
        check("$1,250,000", Amounts.parse("$1,250,000").get().compareTo(bd("1250000")) == 0);
        check("2.5b lowercase", Amounts.parse("2.5b").get().compareTo(bd("2500000000")) == 0);
        check("garbage rejected", Amounts.parse("abc").isEmpty() && Amounts.parse("").isEmpty() && Amounts.parse(null).isEmpty());
        check("format 10.1M", Amounts.format(bd("10100000")).equals("10.1M"));
        check("format 10M", Amounts.format(bd("10000000")).equals("10M"));
        check("format 999", Amounts.format(bd("999")).equals("999"));

        // --- classification of the spec's example rules
        PaymentParser p = new PaymentParser(PaymentParser.defaultPatterns(), PaymentParser.defaultRules());
        check("10.0M paper", p.classify(bd("10000000")).get().category().equals("Paper"));
        check("10.1M arrow", p.classify(bd("10100000")).get().category().equals("Arrow"));
        check("10.2M blackjack", p.classify(bd("10200000")).get().category().equals("Blackjack"));
        check("10.15M unmatched", p.classify(bd("10150000")).isEmpty());
        check("250K below 1M: no category", p.classify(bd("250000")).isEmpty());
        check("any whole million is paper", p.classify(bd("3000000")).get().category().equals("Paper")
            && p.classify(bd("45000000")).get().category().equals("Paper")
            && p.classify(bd("100000000")).get().category().equals("Paper"));
        check("7.1M arrow, 7.2M blackjack, 130.1M arrow", p.classify(bd("7100000")).get().category().equals("Arrow")
            && p.classify(bd("7200000")).get().category().equals("Blackjack")
            && p.classify(bd("130100000")).get().category().equals("Arrow"));
        check("7.3M no rule", p.classify(bd("7300000")).isEmpty());

        // --- chat parsing, incl. color codes and several formats
        long t = 1_000_000L;
        Optional<PaymentEvent> e1 = p.parse("§aSteve §7paid you §2$10.1M", t);
        check("colored line parsed", e1.isPresent() && e1.get().player().equals("Steve")
            && e1.get().category().equals("Arrow") && e1.get().direction() == Direction.INCOMING
            && e1.get().itemId().equals("minecraft:arrow"));
        Optional<PaymentEvent> e2 = p.parse("You received $10M from Alex_99", t);
        check("received-from format", e2.isPresent() && e2.get().player().equals("Alex_99")
            && e2.get().category().equals("Paper"));
        Optional<PaymentEvent> e3 = p.parse("You paid Notch $10.2M", t);
        check("outgoing format", e3.isPresent() && e3.get().direction() == Direction.OUTGOING
            && e3.get().category().equals("Blackjack"));
        Optional<PaymentEvent> e4 = p.parse("MMG5L paid you $ 10M", t);
        check("real DonutSMP line: space after $", e4.isPresent() && e4.get().player().equals("MMG5L")
            && e4.get().category().equals("Paper") && e4.get().itemId().equals("minecraft:paper"));
        check("no-space variant still works", p.parse("MMG5L paid you $10M", t).isPresent());
        check("chat noise ignored", p.parse("<Steve> hello 10M", t).isEmpty());
        check("unmatched amount still gives a toast event with paper icon",
            p.parse("Bob paid you $250K", t).get().category().equals("Payment")
            && p.parse("Bob paid you $250K", t).get().itemId().equals("minecraft:paper")
            && p.parse("Bob paid you $ 7.3M", t).get().itemId().equals("minecraft:paper"));
        check("25M parses as paper", p.parse("MMG5L paid you $ 25M", t).get().category().equals("Paper"));

        // --- fraction-suffix rule: any N.1M, at least 1M
        PaymentParser fp = new PaymentParser(PaymentParser.defaultPatterns(),
            List.of(PaymentRule.fractionSuffix("arrowAny", "Arrow", "minecraft:arrow", "0.1", "1M")));
        check("suffix matches 55.1M", fp.classify(bd("55100000")).isPresent());
        check("suffix matches 2.1M", fp.classify(bd("2100000")).isPresent());
        check("suffix rejects 2.2M", fp.classify(bd("2200000")).isEmpty());
        check("suffix respects min", fp.classify(bd("100000")).isEmpty());

        // --- exact rule beats suffix rule
        PaymentParser both = new PaymentParser(PaymentParser.defaultPatterns(), List.of(
            PaymentRule.fractionSuffix("any", "Generic", "minecraft:stick", "0.1", "1M"),
            PaymentRule.exact("arrow", "Arrow", "minecraft:arrow", "10.1M")));
        check("exact priority", both.classify(bd("10100000")).get().category().equals("Arrow"));

        // --- dedup
        StatsStore stats = new StatsStore(ZoneId.of("UTC"));
        PaymentService svc = new PaymentService(p, new DedupCache(1500), stats);
        check("first accepted", svc.onChatLine("Steve paid you $10M", 10_000).isPresent());
        check("same line via 2nd event dropped", svc.onChatLine("Steve paid you $10M", 10_400).isEmpty());
        check("same payment after window accepted", svc.onChatLine("Steve paid you $10M", 12_000).isPresent());
        check("different amount accepted", svc.onChatLine("Steve paid you $10.1M", 12_100).isPresent());
        check("dedup case-insensitive on name", svc.onChatLine("STEVE paid you $10.1M", 12_200).isEmpty());
        check("only accepted events stored", stats.size() == 3);

        // --- stats windows and series
        LocalDate today = LocalDate.of(2026, 12, 6);
        long dayMs = 86_400_000L;
        long noon = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
        StatsStore s = new StatsStore(ZoneId.of("UTC"));
        s.add(new PaymentEvent(noon, "A", bd("10000000"), Direction.OUTGOING, Optional.empty()));
        s.add(new PaymentEvent(noon + 1000, "A", bd("25000000"), Direction.INCOMING, Optional.empty()));
        s.add(new PaymentEvent(noon - 3 * dayMs, "B", bd("5000000"), Direction.OUTGOING, Optional.empty()));
        s.add(new PaymentEvent(noon - 20 * dayMs, "B", bd("1000000"), Direction.OUTGOING, Optional.empty()));
        s.add(new PaymentEvent(noon - 90 * dayMs, "C", bd("2000000"), Direction.INCOMING, Optional.empty()));
        var d = s.summary(StatsStore.Window.DAILY, today);
        check("daily net +15M", d.net().compareTo(bd("15000000")) == 0 && d.paymentsSent() == 1);
        var w = s.summary(StatsStore.Window.WEEKLY, today);
        check("weekly net +10M", w.net().compareTo(bd("10000000")) == 0);
        var m = s.summary(StatsStore.Window.MONTHLY, today);
        check("monthly net +9M", m.net().compareTo(bd("9000000")) == 0);
        var all = s.summary(StatsStore.Window.ALL_TIME, today);
        check("all-time net +11M", all.net().compareTo(bd("11000000")) == 0);
        check("week boundary: day-7 excluded", s.summary(StatsStore.Window.WEEKLY, today.plusDays(4)).paymentsSent() == 1);
        check("series sizes", s.series(StatsStore.Window.DAILY, today).size() == 24
            && s.series(StatsStore.Window.WEEKLY, today).size() == 7
            && s.series(StatsStore.Window.MONTHLY, today).size() == 30);
        check("all-time series has 2 months", s.series(StatsStore.Window.ALL_TIME, today).size() >= 2);
        check("daily bucket 12:00 holds data", s.series(StatsStore.Window.DAILY, today).get(12).net()
            .compareTo(bd("15000000")) == 0);
        check("payout ratio", Math.abs(d.payoutRatio() - 1.0) < 1e-9);
        check("empty summary safe", new StatsStore(ZoneId.of("UTC")).summary(StatsStore.Window.ALL_TIME, today).payoutRatio() == 0);

        // --- leaderboard
        var rich = s.leaderboard(StatsStore.SortMode.RICHEST, StatsStore.Window.ALL_TIME, today);
        check("richest first is A (+15M)", rich.get(0).player().equals("A"));
        var losers = s.leaderboard(StatsStore.SortMode.BIGGEST_LOSERS, StatsStore.Window.ALL_TIME, today);
        check("biggest loser is B (-6M)", losers.get(0).player().equals("B"));
        var active = s.leaderboard(StatsStore.SortMode.MOST_ACTIVE, StatsStore.Window.ALL_TIME, today);
        check("most active ties broken by name", active.get(0).count() == 2);

        // --- persistence round trip + corrupt line tolerance
        Path f = Files.createTempFile("frost", ".tsv");
        s.save(f);
        Files.writeString(f, Files.readString(f) + "garbage line\n");
        StatsStore s2 = new StatsStore(ZoneId.of("UTC"));
        int bad = s2.load(f);
        check("reload count", s2.size() == 5);
        check("corrupt line skipped", bad == 1);
        check("reload preserves totals", s2.summary(StatsStore.Window.ALL_TIME, today).net().compareTo(bd("11000000")) == 0);
        Files.deleteIfExists(f);

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
