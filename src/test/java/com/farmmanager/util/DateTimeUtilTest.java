package com.farmmanager.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DateTimeUtilTest {

    @Test
    void formataDataIsoParaPadraoBrasileiro() {
        assertEquals("04/12/2026", DateTimeUtil.formatBrDate("2026-12-04"));
        assertEquals("04/12/2026", DateTimeUtil.formatBrDate("2026-12-04 06:45:10"));
        assertEquals("04/12/2026 06:45", DateTimeUtil.formatBrDateTime("2026-12-04 06:45:10"));
        assertEquals("04/12/2026", DateTimeUtil.formatBrDateTime("2026-12-04"));
    }

    @Test
    void trataNulosVaziosEFormatosDesconhecidos() {
        assertEquals("—", DateTimeUtil.formatBrDate(null));
        assertEquals("—", DateTimeUtil.formatBrDate("   "));
        assertEquals("—", DateTimeUtil.formatBrDateTime(null));
        assertEquals("data-invalida", DateTimeUtil.formatBrDate("data-invalida"));
    }
}
