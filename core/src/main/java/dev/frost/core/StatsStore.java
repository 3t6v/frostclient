package dev.frost.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Locally observed payment history and the statistics derived from it.
 * Everything here comes from YOUR chat only. It is never server-wide data.
 */
public final class StatsStore {
    public enum Window { DAILY, WEEKLY, MONTHLY, ALL_TIME }
    public enum SortMode { RICHEST, BIGGEST_WINNERS, BIGGEST_LOSERS, MOST_ACTIVE }

    public record Entry(long epochMillis, String player, BigDecimal amount,
                        Direction direction, String category) {}

    public record Summary(BigDecimal received, BigDecimal sent, BigDecimal net,
                          int paymentsSent, int paymentsReceived) {
        /**
         * Payments received per payment sent. This is NOT a true win rate: the client cannot
         * see which wager a payout belongs to, so it is shown as an observed ratio only.
         */
        public double payoutRatio() { return paymentsSent == 0 ? 0 : (double) paymentsReceived / paymentsSent; }
    }

    public record Bucket(String label, BigDecimal received, BigDecimal sent) {
        public BigDecimal net() { return received.subtract(sent); }
    }

    public record LeaderboardRow(String player, BigDecimal received, BigDecimal sent,
                                 BigDecimal net, int count) {}

    private final List<Entry> entries = new ArrayList<>();
    private final ZoneId zone;

    public StatsStore(ZoneId zone) { this.zone = zone; }

    public synchronized void add(PaymentEvent e) {
        entries.add(new Entry(e.epochMillis(), e.player(), e.amount(), e.direction(), e.category()));
    }

    public synchronized int size() { return entries.size(); }

    private LocalDate dateOf(Entry e) { return Instant.ofEpochMilli(e.epochMillis()).atZone(zone).toLocalDate(); }

    /** Number of calendar days covered, ending today. ALL_TIME returns -1 (no limit). */
    private static int days(Window w) {
        switch (w) { case DAILY: return 1; case WEEKLY: return 7; case MONTHLY: return 30; default: return -1; }
    }

    private boolean inWindow(Entry e, Window w, LocalDate today) {
        int d = days(w);
        return d < 0 || !dateOf(e).isBefore(today.minusDays(d - 1L));
    }

    public synchronized Summary summary(Window w, LocalDate today) {
        BigDecimal in = BigDecimal.ZERO, out = BigDecimal.ZERO; int nIn = 0, nOut = 0;
        for (Entry e : entries) {
            if (!inWindow(e, w, today)) continue;
            if (e.direction() == Direction.INCOMING) { in = in.add(e.amount()); nIn++; }
            else { out = out.add(e.amount()); nOut++; }
        }
        return new Summary(in, out, in.subtract(out), nOut, nIn);
    }

    /** Chart data: DAILY=24 hourly buckets, WEEKLY=7 days, MONTHLY=30 days, ALL_TIME=per month. */
    public synchronized List<Bucket> series(Window w, LocalDate today) {
        Map<String, BigDecimal[]> map = new LinkedHashMap<>();
        if (w == Window.DAILY) {
            for (int h = 0; h < 24; h++) map.put(String.format("%02d:00", h), zeros());
        } else if (w != Window.ALL_TIME) {
            int d = days(w);
            for (int i = d - 1; i >= 0; i--) map.put(today.minusDays(i).toString(), zeros());
        }
        DateTimeFormatter month = DateTimeFormatter.ofPattern("yyyy-MM");
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(Entry::epochMillis));
        for (Entry e : sorted) {
            if (!inWindow(e, w, today)) continue;
            var zdt = Instant.ofEpochMilli(e.epochMillis()).atZone(zone);
            String key = w == Window.DAILY ? String.format("%02d:00", zdt.getHour())
                       : w == Window.ALL_TIME ? zdt.format(month)
                       : zdt.toLocalDate().toString();
            BigDecimal[] b = map.computeIfAbsent(key, k -> zeros());
            int idx = e.direction() == Direction.INCOMING ? 0 : 1;
            b[idx] = b[idx].add(e.amount());
        }
        List<Bucket> out = new ArrayList<>();
        map.forEach((k, v) -> out.add(new Bucket(k, v[0], v[1])));
        return out;
    }

    private static BigDecimal[] zeros() { return new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO }; }

    /** Per-player totals of what was exchanged WITH YOU. Not those players' overall gambling. */
    public synchronized List<LeaderboardRow> leaderboard(SortMode mode, Window w, LocalDate today) {
        Map<String, BigDecimal[]> agg = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        Map<String, String> display = new HashMap<>();
        for (Entry e : entries) {
            if (!inWindow(e, w, today)) continue;
            String k = e.player().toLowerCase();
            display.putIfAbsent(k, e.player());
            BigDecimal[] b = agg.computeIfAbsent(k, x -> zeros());
            int idx = e.direction() == Direction.INCOMING ? 0 : 1;
            b[idx] = b[idx].add(e.amount());
            counts.merge(k, 1, Integer::sum);
        }
        List<LeaderboardRow> rows = new ArrayList<>();
        agg.forEach((k, v) -> rows.add(new LeaderboardRow(display.get(k), v[0], v[1],
            v[0].subtract(v[1]), counts.get(k))));
        Comparator<LeaderboardRow> cmp;
        switch (mode) {
            case RICHEST:         cmp = Comparator.comparing(LeaderboardRow::net).reversed(); break;
            case BIGGEST_WINNERS: cmp = Comparator.comparing(LeaderboardRow::received).reversed(); break;
            case BIGGEST_LOSERS:  cmp = Comparator.comparing(LeaderboardRow::net); break;
            default:              cmp = Comparator.comparingInt(LeaderboardRow::count).reversed(); break;
        }
        rows.sort(cmp.thenComparing(LeaderboardRow::player));
        return rows;
    }

    // ---- persistence: tab-separated, one entry per line ----

    public synchronized void save(Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Entry e : entries)
            lines.add(e.epochMillis() + "\t" + e.player() + "\t" + e.amount().toPlainString()
                + "\t" + e.direction() + "\t" + e.category().replace('\t', ' '));
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, lines, StandardCharsets.UTF_8);
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /** Skips corrupt lines instead of failing, and returns how many were skipped. */
    public synchronized int load(Path file) throws IOException {
        entries.clear();
        if (!Files.exists(file)) return 0;
        int bad = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] p = line.split("\t", -1);
            try {
                entries.add(new Entry(Long.parseLong(p[0]), p[1], new BigDecimal(p[2]),
                    Direction.valueOf(p[3]), p[4]));
            } catch (RuntimeException ex) { bad++; }
        }
        return bad;
    }
}
