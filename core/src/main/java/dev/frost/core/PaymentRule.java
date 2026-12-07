package dev.frost.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Maps a payment amount to a category and a Minecraft item id.
 * EXACT: the amount must equal {@code amount} (e.g. 10.1M).
 * FRACTION_SUFFIX: the fractional part of the amount in millions must equal {@code amount}
 * (amount=0.1 matches 2.1M, 10.1M, 55.1M ...), at or above {@code minValue}.
 */
public record PaymentRule(String id, String category, String itemId, Mode mode,
                          BigDecimal amount, BigDecimal minValue) {
    public enum Mode { EXACT, FRACTION_SUFFIX }

    public static PaymentRule exact(String id, String category, String itemId, String amountText) {
        return new PaymentRule(id, category, itemId, Mode.EXACT,
            Amounts.parse(amountText).orElseThrow(() -> new IllegalArgumentException(amountText)),
            BigDecimal.ZERO);
    }

    public static PaymentRule fractionSuffix(String id, String category, String itemId,
                                             String fractionOfAMillion, String minValueText) {
        return new PaymentRule(id, category, itemId, Mode.FRACTION_SUFFIX,
            new BigDecimal(fractionOfAMillion),
            Amounts.parse(minValueText).orElseThrow(() -> new IllegalArgumentException(minValueText)));
    }

    public boolean matches(BigDecimal value) {
        if (mode == Mode.EXACT) return value.compareTo(amount) == 0;
        if (value.compareTo(minValue) < 0) return false;
        BigDecimal inMillions = value.divide(Amounts.M, 6, RoundingMode.HALF_UP);
        BigDecimal frac = inMillions.subtract(new BigDecimal(inMillions.toBigInteger()));
        return frac.compareTo(amount) == 0;
    }
}
