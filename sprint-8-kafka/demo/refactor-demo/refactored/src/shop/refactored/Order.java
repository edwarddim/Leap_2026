package shop.refactored;

import java.math.BigDecimal;

/** A typed, immutable order instead of a "1,ada@example.com,108.0" string. */
public record Order(int id, String email, BigDecimal total) {
}
