package dev.frost.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses and formats money strings like "10M", "10.1M", "$1,250,000", "2.5B". */
public final class Amounts {
    private Amounts() {}

    private static final Pattern AMOUNT =
        Pattern.compile("^\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([KkMmBbTt])?$");

    public static final BigDecimal K = new BigDecimal("1000");
    public static final BigDecimal M = new BigDecimal("1000000");
    public static final BigDecimal B = new BigDecimal("1000000000");
    public static final BigDecimal T = new BigDecimal("1000000000000");

    /** Returns the value in whole currency units, or empty if the text is not an amount. */
    public static Optional<BigDecimal> parse(String text) {
        if (text == null) return Optional.empty();
        Matcher m = AMOUNT.matcher(text.trim());
        if (!m.matches()) return Optional.empty();
        try {
            BigDecimal v = new BigDecimal(m.group(1).replace(",", ""));
            String unit = m.group(2);
            if (unit != null) v = v.multiply(unitValue(unit.charAt(0)));
            return Optional.of(v);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static BigDecimal unitValue(char c) {
        switch (Character.toUpperCase(c)) {
            case 'K': return K;
            case 'M': return M;
            case 'B': return B;
            default:  return T;
        }
    }

    /** Short display form, e.g. 10100000 -> "10.1M". */
    public static String format(BigDecimal v) {
        BigDecimal abs = v.abs();
        BigDecimal div; String suffix;
        if (abs.compareTo(T) >= 0)      { div = T; suffix = "T"; }
        else if (abs.compareTo(B) >= 0) { div = B; suffix = "B"; }
        else if (abs.compareTo(M) >= 0) { div = M; suffix = "M"; }
        else if (abs.compareTo(K) >= 0) { div = K; suffix = "K"; }
        else { return v.setScale(0, RoundingMode.HALF_UP).toPlainString(); }
        return v.divide(div, 6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + suffix;
    }
}
