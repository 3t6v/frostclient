package dev.frost.core;

import java.math.BigDecimal;
import java.util.Optional;

public record PaymentEvent(long epochMillis, String player, BigDecimal amount,
                           Direction direction, Optional<PaymentRule> rule) {
    public String category() { return rule.map(PaymentRule::category).orElse("Payment"); }
    public String itemId()   { return rule.map(PaymentRule::itemId).orElse("minecraft:paper"); }
}
