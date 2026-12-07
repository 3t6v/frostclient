package dev.frost.core;

import java.util.regex.Pattern;

/**
 * A chat-line format. The regex must define named groups {@code player} and {@code amount}.
 * The defaults in {@link PaymentParser#defaultPatterns()} are EXAMPLES: verify them against
 * the real server chat and edit them in the GUI.
 */
public record PaymentPattern(String name, Pattern regex, Direction direction) {
    public static PaymentPattern of(String name, String regex, Direction dir) {
        return new PaymentPattern(name, Pattern.compile(regex, Pattern.CASE_INSENSITIVE), dir);
    }
}
