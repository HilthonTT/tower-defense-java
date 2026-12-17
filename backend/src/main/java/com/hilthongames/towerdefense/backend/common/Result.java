package com.hilthongames.towerdefense.backend.common;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * What an operation that may be refused returns: its value, or the reason it
 * was refused. Anything a caller can
 * cause and act on is a {@link Failure}. Exceptions are only for what nobody
 * expects, such as a lost database
 * connection or a bug.
 *
 * <p>
 * A transaction that returns a failure is rolled back; see {@code Db.tx}.
 */
public sealed interface Result<T> {
    record Success<T>(T value) implements Result<T> {
    }

    record Failure<T>(ApiError error) implements Result<T> {
    }

    /**
     * A step that may throw X, so that steps inside a transaction can use the
     * database.
     */
    @FunctionalInterface
    interface Step<T, R, X extends Exception> {
        R apply(T value) throws X;
    }

    static <T> Result<T> ok(T value) {
        return new Success<>(value);
    }

    static <T> Result<T> fail(ApiError error) {
        return new Failure<>(error);
    }

    static <T> Result<T> of(Optional<T> value, Supplier<ApiError> whenEmpty) {
        return value.map(Result::ok).orElseGet(() -> fail(whenEmpty.get()));
    }

    /** Changes the value; a failure passes through. */
    default <R, X extends Exception> Result<R> map(Step<? super T, ? extends R, X> step) throws X {
        return switch (this) {
            case Success<T>(T value) -> ok(step.apply(value));
            case Failure<T>(ApiError error) -> fail(error);
        };
    }

    /**
     * Continues with a step that may itself be refused; a failure passes through.
     */
    default <R, X extends Exception> Result<R> flatMap(Step<? super T, Result<R>, X> step) throws X {
        return switch (this) {
            case Success<T>(T value) -> step.apply(value);
            case Failure<T>(ApiError error) -> fail(error);
        };
    }

    /**
     * For event subscribers, which have nobody to answer: a refusal there must undo
     * the transaction and make the
     * event bus try again.
     */
    default T orThrow() {
        return switch (this) {
            case Success<T>(T value) -> value;
            case Failure<T>(ApiError error) ->
                throw new IllegalStateException(error.code() + ": " + error.message());
        };
    }
}
