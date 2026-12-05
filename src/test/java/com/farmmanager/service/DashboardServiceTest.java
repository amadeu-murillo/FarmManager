package com.farmmanager.service;

import com.farmmanager.model.*;
import com.farmmanager.service.DashboardService.DashboardData;
import com.farmmanager.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DashboardServiceTest {

    private FinanceiroDAO financeiroDAO;
    private ContaDAO contaDAO;
    private DashboardService dashboardService;

    @BeforeEach
    void setup(@TempDir Path tempDir) throws Exception {
        Database.setDbPath(tempDir.resolve("test_dashboard.db").toString());
        Database.initDb();
        financeiroDAO = new FinanceiroDAO();
        contaDAO = new ContaDAO();
        dashboardService = new DashboardService();
    }

    @AfterEach
    void teardown() {
        Database.resetDefaultDbPath();
    }

    @Test
    void retornaExatosNMesesEmOrdemCronologicaComTotaisCorretos() throws Exception {
        YearMonth atual = YearMonth.now();
        YearMonth doisMesesAtras = atual.minusMonths(2);
        YearMonth dezMesesAtras = atual.minusMonths(10); // fora da janela de 6 meses

        financeiroDAO.addTransacao(new Transacao(
            "Venda Soja", 15000.0, atual.atDay(5).toString(),
            AppConstants.TIPO_RECEITA, "Venda de Safra", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Diesel", -2000.0, atual.atDay(6).toString(),
            AppConstants.TIPO_DESPESA, "Combustível e Lubrificantes", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Adubo", -5000.0, doisMesesAtras.atDay(10).toString(),
            AppConstants.TIPO_DESPESA, "Insumos e Sementes", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Antiga", -9999.0, dezMesesAtras.atDay(10).toString(),
            AppConstants.TIPO_DESPESA, "Outras Despesas", null, null));

        Map<String, double[]> mensais = financeiroDAO.getTotaisMensais(6);
        assertEquals(6, mensais.size());

        List<String> chaves = new ArrayList<>(mensais.keySet());
        assertEquals(atual.minusMonths(5).toString(), chaves.get(0));
        assertEquals(atual.toString(), chaves.get(5));

        assertEquals(15000.0, mensais.get(atual.toString())[0], 0.01);
        assertEquals(2000.0, mensais.get(atual.toString())[1], 0.01);
        assertEquals(0.0, mensais.get(doisMesesAtras.toString())[0], 0.01);
        assertEquals(5000.0, mensais.get(doisMesesAtras.toString())[1], 0.01);
        assertEquals(0.0, mensais.get(atual.minusMonths(1).toString())[0], 0.01);
        assertEquals(0.0, mensais.get(atual.minusMonths(1).toString())[1], 0.01);
    }

    @Test
    void agrupaDespesasPorCategoriaOrdenadoEExcluiReceitasEPeriodoAntigo() throws Exception {
        LocalDate hoje = LocalDate.now();
        LocalDate antigo = hoje.minusMonths(9);

        financeiroDAO.addTransacao(new Transacao(
            "Venda", 50000.0, hoje.toString(),
            AppConstants.TIPO_RECEITA, "Venda de Safra", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Semente", -8000.0, hoje.toString(),
            AppConstants.TIPO_DESPESA, "Insumos e Sementes", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Diesel 1", -1500.0, hoje.toString(),
            AppConstants.TIPO_DESPESA, "Combustível e Lubrificantes", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Diesel 2", -1000.0, hoje.minusMonths(1).toString(),
            AppConstants.TIPO_DESPESA, "Combustível e Lubrificantes", null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Sem Categoria", -500.0, hoje.toString(),
            AppConstants.TIPO_DESPESA, null, null, null));
        financeiroDAO.addTransacao(new Transacao(
            "Despesa Antiga", -20000.0, antigo.toString(),
            AppConstants.TIPO_DESPESA, "Impostos e Taxas", null, null));

        Map<String, Double> cats = financeiroDAO.getDespesasPorCategoria(6);
        assertEquals(3, cats.size());
        assertFalse(cats.containsKey("Venda de Safra"));
        assertFalse(cats.containsKey("Impostos e Taxas"));

        List<String> ordem = new ArrayList<>(cats.keySet());
        assertEquals("Insumos e Sementes", ordem.get(0));
        assertEquals("Combustível e Lubrificantes", ordem.get(1));
        assertEquals("Geral", ordem.get(2));
        assertEquals(8000.0, cats.get("Insumos e Sementes"), 0.01);
        assertEquals(2500.0, cats.get("Combustível e Lubrificantes"), 0.01);
        assertEquals(500.0, cats.get("Geral"), 0.01);
    }

    @Test
    void calculaProjecoesDeCaixaPara30_60_90Dias() throws Exception {
        LocalDate hoje = LocalDate.now();

        // Caixa atual = 10.000
        financeiroDAO.addTransacao(new Transacao(
            "Saldo Inicial", 10000.0, hoje.toString(), AppConstants.TIPO_RECEITA));

        // Conta vencida (5 dias atrás): +2.000 a receber -> entra em 30/60/90
        contaDAO.addConta(new Conta("Atrasada", 2000.0, hoje.minusDays(5).toString(),
            AppConstants.TIPO_RECEBER, AppConstants.STATUS_CONTA_PENDENTE, "Cli", "Emp"));
        // 15 dias: -3.000 a pagar -> entra em 30/60/90
        contaDAO.addConta(new Conta("Parcela 15d", 3000.0, hoje.plusDays(15).toString(),
            AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PENDENTE, "Forn", "Emp"));
        // 45 dias: +5.000 a receber -> entra em 60/90
        contaDAO.addConta(new Conta("Venda 45d", 5000.0, hoje.plusDays(45).toString(),
            AppConstants.TIPO_RECEBER, AppConstants.STATUS_CONTA_PENDENTE, "Cli", "Emp"));
        // 75 dias: -4.000 a pagar -> entra em 90
        contaDAO.addConta(new Conta("Parcela 75d", 4000.0, hoje.plusDays(75).toString(),
            AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PENDENTE, "Forn", "Emp"));
        // 120 dias: não entra em 90
        contaDAO.addConta(new Conta("Longa 120d", 9000.0, hoje.plusDays(120).toString(),
            AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PENDENTE, "Forn", "Emp"));
        // Já paga em 10 dias: não entra
        contaDAO.addConta(new Conta("Já Paga", 7000.0, hoje.plusDays(10).toString(),
            AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PAGO, "Forn", "Emp"));

        DashboardData data = dashboardService.carregarDashboard(6);

        // 30 dias: 10000 + 2000 - 3000 = 9000
        assertEquals(2000.0, data.proj30.getAReceber(), 0.01);
        assertEquals(3000.0, data.proj30.getAPagar(), 0.01);
        assertEquals(9000.0, data.proj30.getSaldoProjetado(), 0.01);

        // 60 dias: 10000 + (2000 + 5000) - 3000 = 14000
        assertEquals(7000.0, data.proj60.getAReceber(), 0.01);
        assertEquals(3000.0, data.proj60.getAPagar(), 0.01);
        assertEquals(14000.0, data.proj60.getSaldoProjetado(), 0.01);

        // 90 dias: 10000 + 7000 - (3000 + 4000) = 10000
        assertEquals(7000.0, data.proj90.getAReceber(), 0.01);
        assertEquals(7000.0, data.proj90.getAPagar(), 0.01);
        assertEquals(10000.0, data.proj90.getSaldoProjetado(), 0.01);
    }
}
