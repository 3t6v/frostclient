package dev.frost.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses synchronized lyrics in LRC format and finds the line for a playback position. */
public final class LrcParser {
    public record Line(long timeMillis, String text) {}

    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET = Pattern.compile("^\\s*\\[offset:\\s*([+-]?\\d+)\\s*]", Pattern.CASE_INSENSITIVE);

    public static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        if (lrc == null) return out;
        long offset = 0;
        for (String raw : lrc.split("\\R")) {
            Matcher om = OFFSET.matcher(raw);
            if (om.find()) { offset = Long.parseLong(om.group(1)); continue; }
            Matcher m = TIME.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long ms = Long.parseLong(m.group(1)) * 60_000L + Long.parseLong(m.group(2)) * 1000L;
                String frac = m.group(3);
                if (frac != null) ms += Long.parseLong((frac + "00").substring(0, 3));
                times.add(ms);
                end = m.end();
            }
            if (times.isEmpty()) continue;           // metadata like [ar:Artist] or plain text
            String text = raw.substring(end).trim();
            for (long t : times) out.add(new Line(t, text));
        }
        long off = offset;
        // LRC offset: positive value makes lyrics appear EARLIER
        List<Line> shifted = new ArrayList<>();
        for (Line l : out) shifted.add(new Line(Math.max(0, l.timeMillis() - off), l.text()));
        shifted.sort(Comparator.comparingLong(Line::timeMillis));
        return shifted;
    }

    /** Index of the line active at {@code positionMillis}, or -1 before the first line. */
    public static int currentIndex(List<Line> lines, long positionMillis) {
        int lo = 0, hi = lines.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMillis() <= positionMillis) { ans = mid; lo = mid + 1; } else hi = mid - 1;
        }
        return ans;
    }
}
