package com.farmmanager.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Utilitários centralizados para parsing e formatação de valores monetários,
 * decimais, textos e CPF no padrão brasileiro.
 */
public final class NumberParser {

    private static final Locale PT_BR = new Locale("pt", "BR");

    private NumberParser() {}

    /**
     * Converte string numérica (formatos PT-BR "500.000,00", US "500000.00",
     * com ou sem "R$" e espaços) para double.
     */
    public static double parseMoney(String raw) throws NumberFormatException {
        if (raw == null) {
            throw new NumberFormatException("Valor nulo.");
        }
        String s = raw.replace("R$", "")
                      .replace("\u00A0", "")
                      .replaceAll("\\s+", "")
                      .trim();
        if (s.isEmpty()) {
            throw new NumberFormatException("Valor vazio.");
        }

        boolean hasDot = s.indexOf('.') >= 0;
        boolean hasComma = s.indexOf(',') >= 0;

        String normalized;
        if (hasDot && hasComma) {
            int lastDot = s.lastIndexOf('.');
            int lastComma = s.lastIndexOf(',');
            if (lastComma > lastDot) {
                // Formato PT-BR: 500.000,00
                normalized = s.replace(".", "").replace(",", ".");
            } else {
                // Formato US: 500,000.00
                normalized = s.replace(",", "");
            }
        } else if (hasComma) {
            normalized = s.replace(",", ".");
        } else if (countChar(s, '.') > 1) {
            // Múltiplos pontos como separador de milhar: 1.000.000
            normalized = s.replace(".", "");
        } else {
            normalized = s;
        }

        double value = Double.parseDouble(normalized);
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new NumberFormatException("Valor não finito: " + raw);
        }
        return value;
    }

    /**
     * Converte string numérica para double, retornando 0.0 se vazia/nula.
     */
    public static double parseMoneyOrZero(String raw) throws NumberFormatException {
        if (raw == null || raw.isBlank()) {
            return 0.0;
        }
        return parseMoney(raw);
    }

    /**
     * Formata valor monetário em Real (R$ 1.234,56). Thread-safe.
     */
    public static String formatCurrency(double value) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(value);
    }

    /**
     * Formata número decimal com 2 casas no padrão pt-BR (#,##0.00). Thread-safe.
     */
    public static String formatDecimal(double value) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(PT_BR);
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        return df.format(value);
    }

    /**
     * Faz trim e capitaliza a primeira letra; se todo o texto estiver em
     * minúsculas ou maiúsculas, normaliza o restante para minúsculas.
     */
    public static String capitalizeFirst(String text) {
        if (text == null) {
            return "";
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return "";
        }
        if (t.equals(t.toLowerCase(PT_BR)) || t.equals(t.toUpperCase(PT_BR))) {
            return Character.toUpperCase(t.charAt(0)) + t.substring(1).toLowerCase(PT_BR);
        }
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /**
     * Valida CPF brasileiro (11 dígitos e dígitos verificadores).
     */
    public static boolean isValidCpf(String cpf) {
        if (cpf == null) {
            return false;
        }
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() != 11) {
            return false;
        }
        // Rejeita sequências repetidas (00000000000, 11111111111, etc.)
        boolean allEqual = true;
        for (int i = 1; i < 11; i++) {
            if (digits.charAt(i) != digits.charAt(0)) {
                allEqual = false;
                break;
            }
        }
        if (allEqual) {
            return false;
        }

        int sum1 = 0;
        for (int i = 0; i < 9; i++) {
            sum1 += (digits.charAt(i) - '0') * (10 - i);
        }
        int d1 = 11 - (sum1 % 11);
        if (d1 >= 10) d1 = 0;
        if (d1 != (digits.charAt(9) - '0')) {
            return false;
        }

        int sum2 = 0;
        for (int i = 0; i < 10; i++) {
            sum2 += (digits.charAt(i) - '0') * (11 - i);
        }
        int d2 = 11 - (sum2 % 11);
        if (d2 >= 10) d2 = 0;
        return d2 == (digits.charAt(10) - '0');
    }

    /**
     * Formata 11 dígitos como 000.000.000-00. Se não tiver 11 dígitos, retorna o valor limpo.
     */
    public static String formatCpf(String cpf) {
        if (cpf == null) {
            return "";
        }
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() != 11) {
            return cpf.trim();
        }
        return digits.substring(0, 3) + "." +
               digits.substring(3, 6) + "." +
               digits.substring(6, 9) + "-" +
               digits.substring(9, 11);
    }

    private static int countChar(String s, char target) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == target) count++;
        }
        return count;
    }
}
