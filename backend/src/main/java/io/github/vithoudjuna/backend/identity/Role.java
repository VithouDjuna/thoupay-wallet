package io.github.vithoudjuna.backend.identity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum Role {
    AUDITOR,
    CUSTOMER,
    FINANCE_ADMIN,
    MERCHANT,
    OPS_ADMIN;

    private static final Map<String, Role> VALUES = Arrays.stream(values())
            .collect(Collectors.toMap(Enum::name, Function.identity()));

    public String getGrantAuthority() {
        return "ROLE_" + this.name();
    }

    public static Role getRole(String value) {
        return VALUES.get(value);
    }
}
