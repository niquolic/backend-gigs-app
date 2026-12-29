package com.example.backendgigsapp.service;

import java.util.Set;

/** Looks of the website. A new one also needs a migration, and its colours in the web application. */
public final class Themes {

    /** Every theme, for the validation of a request. */
    public static final String PATTERN = "^(light|dark|citrus|retro|coral)$";

    static final String DEFAULT = "light";

    private static final Set<String> FREE = Set.of(DEFAULT, "dark");

    private Themes() {
    }

    static boolean isFree(String theme) {
        return FREE.contains(theme);
    }
}
