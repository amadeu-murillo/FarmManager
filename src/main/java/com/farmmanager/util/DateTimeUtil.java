package com.farmmanager.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Utilitários de data e hora.
 * Todas as datas são armazenadas em ISO-8601 (yyyy-MM-dd / yyyy-MM-dd HH:mm:ss)
 * garantindo ordenação e comparação corretas no SQLite, e formatadas em padrão BR na UI.
 */
public final class DateTimeUtil {

    private static final DateTimeFormatter TIMESTAMP_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter DATE_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter BR_DATE_FMT =
        DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final DateTimeFormatter BR_DATETIME_FMT =
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private DateTimeUtil() {}

    /** Timestamp atual: "yyyy-MM-dd HH:mm:ss" */
    public static String getCurrentTimestamp() {
        return LocalDateTime.now().format(TIMESTAMP_FMT);
    }

    /** Data atual: "yyyy-MM-dd" */
    public static String getCurrentDate() {
        return LocalDate.now().format(DATE_FMT);
    }

    /**
     * Valida se uma string está no formato ISO-8601 (yyyy-MM-dd).
     */
    public static boolean isValidIsoDate(String date) {
        if (date == null || date.isBlank()) return false;
        try {
            LocalDate.parse(date, DATE_FMT);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Formata data ISO (yyyy-MM-dd ou yyyy-MM-dd HH:mm:ss) para dd/MM/yyyy.
     */
    public static String formatBrDate(String raw) {
        if (raw == null || raw.isBlank()) return "—";
        String trimmed = raw.trim();
        try {
            return LocalDateTime.parse(trimmed, TIMESTAMP_FMT).format(BR_DATE_FMT);
        } catch (DateTimeParseException e1) {
            try {
                return LocalDate.parse(trimmed, DATE_FMT).format(BR_DATE_FMT);
            } catch (DateTimeParseException e2) {
                return raw;
            }
        }
    }

    /**
     * Formata timestamp ISO (yyyy-MM-dd HH:mm:ss) para dd/MM/yyyy HH:mm.
     */
    public static String formatBrDateTime(String raw) {
        if (raw == null || raw.isBlank()) return "—";
        String trimmed = raw.trim();
        try {
            return LocalDateTime.parse(trimmed, TIMESTAMP_FMT).format(BR_DATETIME_FMT);
        } catch (DateTimeParseException e) {
            return formatBrDate(trimmed);
        }
    }
}
