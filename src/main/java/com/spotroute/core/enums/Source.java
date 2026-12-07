package com.spotroute.core.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum Source {
    SocialMedia,
    Friends,
    Ads;

    @JsonCreator
    public static Source fromValue(String value) {
        if ("social".equalsIgnoreCase(value)) {
            return SocialMedia;
        }
        for (Source source : values()) {
            if (source.name().equalsIgnoreCase(value)) {
                return source;
            }
        }
        throw new IllegalArgumentException("Unsupported referral source");
    }
}
