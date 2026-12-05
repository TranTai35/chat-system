package com.chatsystem.net;

import java.io.Serializable;
import java.util.Optional;

/** {@link Optional} không gửi qua mạng được (không Serializable), nên bọc tạm bằng lớp này. */
public final class OptionalValue implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Serializable value;

    private OptionalValue(Serializable value) {
        this.value = value;
    }

    public static OptionalValue of(Optional<?> optional) {
        return new OptionalValue(optional.map(v -> (Serializable) v).orElse(null));
    }

    public Optional<Object> toOptional() {
        return Optional.ofNullable(value);
    }
}
