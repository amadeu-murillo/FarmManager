package com.farmmanager.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NumberParserTest {

    @Test
    void parseMoneyAceitaFormatosBrasileiroEInternacional() {
        assertEquals(500000.0, NumberParser.parseMoney("500000.00"), 0.001);
        assertEquals(500000.0, NumberParser.parseMoney("500.000,00"), 0.001);
        assertEquals(500000.0, NumberParser.parseMoney("500,000.00"), 0.001);
        assertEquals(1234.56, NumberParser.parseMoney("R$ 1.234,56"), 0.001);
        assertEquals(150.5, NumberParser.parseMoney("150,5"), 0.001);
        assertEquals(150.5, NumberParser.parseMoney("150.5"), 0.001);
        assertEquals(1000000.0, NumberParser.parseMoney("1.000.000"), 0.001);
        assertEquals(0.0, NumberParser.parseMoney("0"), 0.001);
    }

    @Test
    void parseMoneyRejeitaEntradasInvalidas() {
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney(null));
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney(""));
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney("   "));
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney("abc"));
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney("NaN"));
        assertThrows(NumberFormatException.class, () -> NumberParser.parseMoney("Infinity"));
    }

    @Test
    void parseMoneyOrZeroRetornaZeroParaVazio() {
        assertEquals(0.0, NumberParser.parseMoneyOrZero(null), 0.001);
        assertEquals(0.0, NumberParser.parseMoneyOrZero("   "), 0.001);
        assertEquals(42.5, NumberParser.parseMoneyOrZero("42,50"), 0.001);
    }

    @Test
    void capitalizeFirstNormalizaCulturas() {
        assertEquals("Soja", NumberParser.capitalizeFirst("soja"));
        assertEquals("Soja", NumberParser.capitalizeFirst("  SOJA  "));
        assertEquals("Soja RR", NumberParser.capitalizeFirst("soja RR"));
        assertEquals("", NumberParser.capitalizeFirst("   "));
        assertEquals("", NumberParser.capitalizeFirst(null));
    }

    @Test
    void validaEFormataCpfCorretamente() {
        assertTrue(NumberParser.isValidCpf("52998224725"));
        assertTrue(NumberParser.isValidCpf("529.982.247-25"));
        assertFalse(NumberParser.isValidCpf("52998224724"));
        assertFalse(NumberParser.isValidCpf("11111111111"));
        assertFalse(NumberParser.isValidCpf("12345"));
        assertFalse(NumberParser.isValidCpf(null));

        assertEquals("529.982.247-25", NumberParser.formatCpf("52998224725"));
    }
}
