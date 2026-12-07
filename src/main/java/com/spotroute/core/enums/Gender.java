package com.spotroute.core.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum Gender {
    Male,
    Female;

    @JsonCreator
    public static Gender fromValue(String value) {
        for (Gender gender : values()) {
            if (gender.name().equalsIgnoreCase(value)) {
                return gender;
            }
        }
        throw new IllegalArgumentException("Unsupported gender");
    }
}
