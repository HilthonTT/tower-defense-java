package com.hilthongames.towerdefense.backend.common;

/** An amount of one game currency. Game money is always a whole number. */
public record Money(String currency, long amount) {
    /** The largest whole number that Lua and JavaScript store exactly. */
    public static final long MAX = 9_007_199_254_740_991L;

    public Money {
        if (amount > MAX || amount < -MAX) {
            throw new IllegalArgumentException("Amount out of range: " + amount);
        }
    }

    public Result<Money> times(final int factor) {
        long high = Math.multiplyHigh(amount, factor);
        long product = amount * factor;
        boolean fits = high == product >> 63 && product <= MAX && product >= -MAX;
        return fits ? Result.ok(new Money(currency, product))
                : Result.fail(ApiError.conflict("amount_limit", "The amount is too large."));
    }

    public Money negated() {
        return new Money(currency, -amount);
    }
}
