package dev.frost.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tiny JSON reader/writer (no dependencies). Objects -> LinkedHashMap, arrays -> ArrayList, numbers -> Double. */
public final class Json {
    private Json() {}

    // ------------------------------------------------------------------ parse
    public static Object parse(String s) {
        if (s == null) throw new IllegalArgumentException("null json");
        P p = new P(s);
        Object v = p.value();
        p.ws();
        if (p.i != s.length()) throw new IllegalArgumentException("trailing data at " + p.i);
        return v;
    }

    private static final class P {
        final String s; int i = 0;
        P(String s) { this.s = s; }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        char peek() { if (i >= s.length()) throw new IllegalArgumentException("unexpected end"); return s.charAt(i); }
        void expect(char c) { if (peek() != c) throw new IllegalArgumentException("expected '" + c + "' at " + i); i++; }

        Object value() {
            ws();
            char c = peek();
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }

        Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            expect('{'); ws();
            if (peek() == '}') { i++; return m; }
            while (true) {
                ws(); String k = string(); ws(); expect(':');
                m.put(k, value()); ws();
                if (peek() == ',') { i++; continue; }
                expect('}'); return m;
            }
        }

        List<Object> array() {
            List<Object> l = new ArrayList<>();
            expect('['); ws();
            if (peek() == ']') { i++; return l; }
            while (true) {
                l.add(value()); ws();
                if (peek() == ',') { i++; continue; }
                expect(']'); return l;
            }
        }

        String string() {
            expect('"');
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = peek(); i++;
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                char e = peek(); i++;
                switch (e) {
                    case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r');
                    case 'b' -> b.append('\b'); case 'f' -> b.append('\f');
                    case '"', '\\', '/' -> b.append(e);
                    case 'u' -> {
                        if (i + 4 > s.length()) throw new IllegalArgumentException("bad unicode escape");
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4;
                    }
                    default -> throw new IllegalArgumentException("bad escape \\" + e);
                }
            }
        }

        Double number() {
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw new IllegalArgumentException("unexpected character '" + s.charAt(i) + "' at " + i);
            return Double.valueOf(s.substring(st, i));
        }
    }

    // ------------------------------------------------------------------ safe accessors
    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object o) { return o instanceof Map ? (Map<String, Object>) o : null; }
    @SuppressWarnings("unchecked")
    public static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : null; }
    public static String str(Map<String, Object> m, String k) { Object v = m == null ? null : m.get(k); return v instanceof String ? (String) v : null; }
    public static long num(Map<String, Object> m, String k, long def) { Object v = m == null ? null : m.get(k); return v instanceof Number ? ((Number) v).longValue() : def; }
    public static boolean bool(Map<String, Object> m, String k, boolean def) { Object v = m == null ? null : m.get(k); return v instanceof Boolean ? (Boolean) v : def; }
    public static Map<String, Object> obj(Map<String, Object> m, String k) { return m == null ? null : obj(m.get(k)); }
    public static List<Object> list(Map<String, Object> m, String k) { return m == null ? null : list(m.get(k)); }

    // ------------------------------------------------------------------ write
    public static String write(Object o) { StringBuilder b = new StringBuilder(); write(o, b); return b.toString(); }

    private static void write(Object o, StringBuilder b) {
        if (o == null) b.append("null");
        else if (o instanceof String s) quote(s, b);
        else if (o instanceof Boolean) b.append(o);
        else if (o instanceof Number n) {
            double d = n.doubleValue();
            if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 1e15) b.append((long) d); else b.append(d);
        } else if (o instanceof Map<?, ?> m) {
            b.append('{'); boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) b.append(','); first = false;
                quote(String.valueOf(e.getKey()), b); b.append(':'); write(e.getValue(), b);
            }
            b.append('}');
        } else if (o instanceof List<?> l) {
            b.append('['); boolean first = true;
            for (Object x : l) { if (!first) b.append(','); first = false; write(x, b); }
            b.append(']');
        } else quote(String.valueOf(o), b);
    }

    private static void quote(String s, StringBuilder b) {
        b.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n"); case '\r' -> b.append("\\r"); case '\t' -> b.append("\\t");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        b.append('"');
    }
}
