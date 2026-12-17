package com.hilthongames.towerdefense.backend;

import java.util.Map;

/** Reads environment variables; blank counts as missing, and bad values stop the start-up. */
final class Env {
    private Env() {
    }

    static String text(Map<String, String> env, String name, String fallback) {
        String value = env.get(name);
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    static String required(Map<String, String> env, String name) {
        String value = text(env, name, null);
        if (value == null) {
            throw new IllegalArgumentException("The environment variable " + name + " is required.");
        }
        return value;
    }

    static int number(Map<String, String> env, String name, int fallback, int min, int max) {
        String value = text(env, name, null);
        if (value == null) {
            return fallback;
        }
        try {
            int number = Integer.parseInt(value);
            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException e) {
            // Falls through to the error below.
        }
        throw new IllegalArgumentException(name + " must be a whole number from " + min + " to " + max + ".");
    }
}
