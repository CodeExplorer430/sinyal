package io.github.codeexplorer430.sinyal.domain;

/** Either a validated value or a user-facing error message (never both). */
public record ValidationResult<T>(T value, String error) {

    public static <T> ValidationResult<T> ok(T value) {
        return new ValidationResult<>(value, null);
    }

    public static <T> ValidationResult<T> fail(String error) {
        return new ValidationResult<>(null, error);
    }

    public boolean isValid() {
        return error == null;
    }
}
