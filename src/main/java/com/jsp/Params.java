package com.jsp;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import jakarta.servlet.http.HttpServletRequest;

/** Request parameter parsing. Every failure is an IllegalArgumentException (HTTP 400). */
public final class Params {

    private Params() {
    }

    public static String required(HttpServletRequest r, String name) {
        String v = r.getParameter(name);
        if (v == null || v.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required field: " + name.replace('_', ' '));
        }
        return v.trim();
    }

    public static String optional(HttpServletRequest r, String name) {
        String v = r.getParameter(name);
        return (v == null || v.trim().isEmpty()) ? null : v.trim();
    }

    public static int integer(HttpServletRequest r, String name) {
        String v = required(r, name);
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number for " + name.replace('_', ' '));
        }
    }

    public static LocalDate date(HttpServletRequest r, String name) {
        String v = required(r, name);
        try {
            return LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date for " + name.replace('_', ' '));
        }
    }

    public static String maxLen(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(label + " must be at most " + max + " characters.");
        }
        return value;
    }
}
