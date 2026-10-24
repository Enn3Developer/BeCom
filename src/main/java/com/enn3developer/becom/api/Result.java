package com.enn3developer.becom.api;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * What a synchronous call answered (docs/app-api.md §2): its value, or the reason the world said no. That's Lua's
 * {@code value} or {@code nil, code}. A failure is a value, never an exception.
 */
public final class Result<T> {

    private final T value;
    private final Reason reason;

    private Result(T value, Reason reason) {
        this.value = value;
        this.reason = reason;
    }

    public static <T> Result<T> ok(T value) {
        return new Result<>(value, null);
    }

    public static <T> Result<T> fail(Reason reason) {
        if (reason == null) throw new IllegalArgumentException("a failure needs its reason");
        return new Result<>(null, reason);
    }

    public boolean isOk() {
        return reason == null;
    }

    /** The value. @throws IllegalStateException when it failed */
    public T value() {
        if (reason != null) throw new IllegalStateException("it failed: " + reason.code());
        return value;
    }

    /** Why it failed; null when it didn't. */
    public Reason reason() {
        return reason;
    }

    /** Runs {@code action} with the value, when there is one. */
    public void ifOk(Consumer<? super T> action) {
        if (reason == null) action.accept(value);
    }

    /** The value, or {@code otherwise} when it failed. */
    public T orElse(T otherwise) {
        return reason == null ? value : otherwise;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Result<?>r && Objects.equals(value, r.value) && reason == r.reason;
    }

    @Override
    public int hashCode() {
        return Objects.hash(value, reason);
    }

    @Override
    public String toString() {
        return reason == null ? "ok(" + value + ")" : "fail(" + reason.code() + ")";
    }
}
