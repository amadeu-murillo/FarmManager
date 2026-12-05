package com.farmmanager.service;

import com.farmmanager.model.*;
import com.farmmanager.util.AppConstants;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

/**
 * Serviço de agregação analítica do Dashboard Gerencial.
 */
public class DashboardService {

    private final FinanceiroDAO  financeiroDAO  = new FinanceiroDAO();
    private final FuncionarioDAO funcionarioDAO = new FuncionarioDAO();
    private final EstoqueDAO     estoqueDAO     = new EstoqueDAO();
    private final SafraDAO       safraDAO       = new SafraDAO();
    private final TalhaoDAO      talhaoDAO      = new TalhaoDAO();
    private final PatrimonioDAO  patrimonioDAO  = new PatrimonioDAO();
    private final ContaDAO       contaDAO       = new ContaDAO();

    public static class DashboardData {
        public int totalVencidas, totalAVencer, totalEstoqueBaixo;
        public double balanco, valorEstoque, valorPatrimonio;
        public double contasAReceber, contasAPagar;
        public int totalSafras, totalFuncionarios, totalTalhoes;
        public double totalArea;
        public int totalPatrimonioManutencao;
        public ProjecaoCaixa proj30, proj60, proj90;
        public Map<String, double[]> totaisMensais;
        public Map<String, Double> despesasPorCategoria;
        public Map<String, Integer> contagemCulturas;
    }

    public DashboardData carregarDashboard(int mesesHistorico) throws SQLException {
        DashboardData d = new DashboardData();

        // Alertas
        d.totalVencidas = contaDAO.getContagemContasVencidas();
        d.totalAVencer = contaDAO.getContagemContasAVencer(AppConstants.DIAS_ALERTA_VENCIMENTO);
        d.totalEstoqueBaixo = estoqueDAO.getContagemItensEstoqueBaixo();

        // KPIs Financeiros
        d.balanco = financeiroDAO.getBalançoFinanceiro();
        d.valorEstoque = estoqueDAO.getValorTotalEmEstoque();
        d.valorPatrimonio = patrimonioDAO.getValorTotalPatrimonio();
        d.contasAReceber = contaDAO.getTotalPendente(AppConstants.TIPO_RECEBER);
        d.contasAPagar = contaDAO.getTotalPendente(AppConstants.TIPO_PAGAR);

        // Projeção de Fluxo de Caixa (30 / 60 / 90 dias)
        LocalDate hoje = LocalDate.now();
        d.proj30 = calcularProjecao(30, hoje, d.balanco);
        d.proj60 = calcularProjecao(60, hoje, d.balanco);
        d.proj90 = calcularProjecao(90, hoje, d.balanco);

        // KPIs Operacionais
        d.totalSafras = safraDAO.getContagemSafrasAtivas();
        d.totalFuncionarios = funcionarioDAO.getContagemFuncionarios();
        d.totalTalhoes = talhaoDAO.getContagemTalhoes();
        d.totalArea = talhaoDAO.getTotalAreaHectares();
        d.totalPatrimonioManutencao = patrimonioDAO.getContagemPatrimonioPorStatus(
            AppConstants.STATUS_PAT_MANUTENCAO);

        // Gráficos gerenciais
        d.totaisMensais = financeiroDAO.getTotaisMensais(mesesHistorico);
        d.despesasPorCategoria = financeiroDAO.getDespesasPorCategoria(mesesHistorico);
        d.contagemCulturas = safraDAO.getContagemCulturasAtivas();

        return d;
    }

    private ProjecaoCaixa calcularProjecao(int dias, LocalDate hoje, double balancoAtual) throws SQLException {
        LocalDate limite = hoje.plusDays(dias);
        double receber = contaDAO.getTotalPendenteAteData(AppConstants.TIPO_RECEBER, limite);
        double pagar = contaDAO.getTotalPendenteAteData(AppConstants.TIPO_PAGAR, limite);
        double saldoProjetado = balancoAtual + receber - pagar;
        return new ProjecaoCaixa(dias, receber, pagar, saldoProjetado);
    }
}
