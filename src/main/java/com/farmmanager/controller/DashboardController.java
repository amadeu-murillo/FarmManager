package com.farmmanager.controller;

import com.farmmanager.model.ProjecaoCaixa;
import com.farmmanager.service.DashboardService;
import com.farmmanager.service.DashboardService.DashboardData;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.NumberParser;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Controller do Dashboard Gerencial (v1.2).
 * Exibe alertas, KPIs financeiros/operacionais, projeção de caixa (30/60/90 dias),
 * evolução mensal Receitas × Despesas e distribuição de despesas por categoria.
 */
public class DashboardController {

    private static final Logger LOG = AppLogger.get(DashboardController.class);
    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final DateTimeFormatter MES_ANO_FMT = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);
    private static final String OPCAO_6_MESES = "Últimos 6 meses";
    private static final String OPCAO_12_MESES = "Últimos 12 meses";

    // --- Cabeçalho e período ---
    @FXML private Label lblWelcomeDate;
    @FXML private ComboBox<String> comboPeriodo;
    @FXML private Button btnAtualizar;
    @FXML private VBox boxOnboarding;

    // --- Alertas ---
    @FXML private Label lblContasVencidasCount;
    @FXML private HBox  alertaContasVencidasBox;
    @FXML private Label lblContasAVencerCount;
    @FXML private HBox  alertaContasAVencerBox;
    @FXML private Label lblEstoqueBaixoCount;
    @FXML private HBox  alertaEstoqueBaixoBox;

    // --- KPIs Financeiros ---
    @FXML private Label lblBalanco;
    @FXML private Label lblValorEstoque;
    @FXML private Label lblValorPatrimonio;
    @FXML private Label lblContasPendentes;
    @FXML private VBox  cardBalanco;
    @FXML private VBox  cardEstoque;
    @FXML private VBox  cardPatrimonio;
    @FXML private VBox  cardContas;

    // --- Projeções de Caixa ---
    @FXML private Label lblProjecao30;
    @FXML private Label lblProjecao30Detalhe;
    @FXML private Label lblProjecao60;
    @FXML private Label lblProjecao60Detalhe;
    @FXML private Label lblProjecao90;
    @FXML private Label lblProjecao90Detalhe;

    // --- KPIs Operacionais ---
    @FXML private Label lblTalhoes;
    @FXML private Label lblSafras;
    @FXML private Label lblFuncionarios;
    @FXML private Label lblAreaTotal;
    @FXML private Label lblPatrimonioManutencao;
    @FXML private VBox  cardSafras;
    @FXML private VBox  cardFuncionarios;
    @FXML private VBox  cardTalhoes;

    // --- Gráficos ---
    @FXML private BarChart<String, Number> chartFluxoMensal;
    @FXML private CategoryAxis             xAxisMeses;
    @FXML private NumberAxis               yAxisValores;
    @FXML private PieChart                 chartDespesasCategoria;
    @FXML private PieChart                 chartCulturas;

    // --- Loading ---
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private ScrollPane        contentScrollPane;

    private final DashboardService dashboardService = new DashboardService();
    private MainViewController mainViewController;

    public void setMainViewController(MainViewController mvc) {
        this.mainViewController = mvc;
    }

    @FXML
    public void initialize() {
        try {
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern(
                "'Bem-vindo(a)! Hoje é' EEEE, dd 'de' MMMM 'de' yyyy", PT_BR);
            lblWelcomeDate.setText(dtf.format(LocalDate.now()));
        } catch (Exception e) {
            lblWelcomeDate.setText("Bem-vindo(a)!");
        }

        comboPeriodo.setItems(FXCollections.observableArrayList(OPCAO_6_MESES, OPCAO_12_MESES));
        comboPeriodo.getSelectionModel().select(OPCAO_6_MESES);
        comboPeriodo.valueProperty().addListener((obs, ov, nv) -> carregarDadosDashboard());

        setAlertaVisible(alertaContasVencidasBox, false);
        setAlertaVisible(alertaContasAVencerBox, false);
        setAlertaVisible(alertaEstoqueBaixoBox, false);

        carregarDadosDashboard();
    }

    @FXML
    private void handleAtualizar() {
        carregarDadosDashboard();
    }

    private int getMesesSelecionados() {
        return OPCAO_12_MESES.equals(comboPeriodo.getValue()) ? 12 : 6;
    }

    private void showLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
        contentScrollPane.setDisable(loading);
        contentScrollPane.setOpacity(loading ? 0.5 : 1.0);
        if (comboPeriodo != null) comboPeriodo.setDisable(loading);
        if (btnAtualizar != null) btnAtualizar.setDisable(loading);
    }

    private void carregarDadosDashboard() {
        final int meses = getMesesSelecionados();

        Task<DashboardData> task = new Task<>() {
            @Override
            protected DashboardData call() throws SQLException {
                return dashboardService.carregarDashboard(meses);
            }
        };

        task.setOnSucceeded(e -> {
            try {
                DashboardData d = task.getValue();
                if (boxOnboarding != null) {
                    boolean mostrarGuia = d.totalTalhoes == 0 && d.totalSafras == 0;
                    boxOnboarding.setVisible(mostrarGuia);
                    boxOnboarding.setManaged(mostrarGuia);
                }
                atualizarAlertas(d.totalVencidas, d.totalAVencer, d.totalEstoqueBaixo);
                atualizarKPIsFinanceiros(d.balanco, d.valorEstoque, d.valorPatrimonio,
                    d.contasAReceber, d.contasAPagar);
                atualizarProjecoes(d.proj30, d.proj60, d.proj90);
                atualizarKPIsOperacionais(d.totalSafras, d.totalFuncionarios,
                    d.totalTalhoes, d.totalArea, d.totalPatrimonioManutencao);
                atualizarGraficoFluxoMensal(d.totaisMensais);
                atualizarGraficoDespesasCategoria(d.despesasPorCategoria);
                atualizarGraficoCulturas(d.contagemCulturas);
            } catch (Exception ex) {
                LOG.log(Level.SEVERE, "Erro ao atualizar UI do dashboard.", ex);
                AlertUtil.showError("Erro de UI", "Erro ao exibir dados do dashboard.");
            }
            showLoading(false);
        });

        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar dados do dashboard.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar o dashboard.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(task);
    }

    private void atualizarAlertas(int vencidas, int aVencer, int estoqueBaixo) {
        lblContasVencidasCount.setText(String.valueOf(vencidas));
        setAlertaVisible(alertaContasVencidasBox, vencidas > 0);

        lblContasAVencerCount.setText(String.valueOf(aVencer));
        setAlertaVisible(alertaContasAVencerBox, aVencer > 0);

        lblEstoqueBaixoCount.setText(String.valueOf(estoqueBaixo));
        setAlertaVisible(alertaEstoqueBaixoBox, estoqueBaixo > 0);
    }

    private void atualizarKPIsFinanceiros(double balanco, double estoque,
                                          double patrimonio, double aReceber, double aPagar) {
        lblBalanco.setText(NumberParser.formatCurrency(balanco));
        lblBalanco.getStyleClass().removeAll("positivo-text", "negativo-text");
        lblBalanco.getStyleClass().add(balanco >= 0 ? "positivo-text" : "negativo-text");

        lblValorEstoque.setText(NumberParser.formatCurrency(estoque));
        lblValorPatrimonio.setText(NumberParser.formatCurrency(patrimonio));

        double saldoContas = aReceber - aPagar;
        lblContasPendentes.setText(NumberParser.formatCurrency(saldoContas));
        lblContasPendentes.getStyleClass().removeAll("positivo-text", "negativo-text");
        lblContasPendentes.getStyleClass().add(saldoContas >= 0 ? "positivo-text" : "negativo-text");
    }

    private void atualizarProjecoes(ProjecaoCaixa p30, ProjecaoCaixa p60, ProjecaoCaixa p90) {
        aplicarProjecaoCard(p30, lblProjecao30, lblProjecao30Detalhe);
        aplicarProjecaoCard(p60, lblProjecao60, lblProjecao60Detalhe);
        aplicarProjecaoCard(p90, lblProjecao90, lblProjecao90Detalhe);
    }

    private void aplicarProjecaoCard(ProjecaoCaixa proj, Label lblSaldo, Label lblDetalhe) {
        if (proj == null) return;
        double saldo = proj.getSaldoProjetado();
        lblSaldo.setText(NumberParser.formatCurrency(saldo));
        lblSaldo.getStyleClass().removeAll("positivo-text", "negativo-text");
        lblSaldo.getStyleClass().add(saldo >= 0 ? "positivo-text" : "negativo-text");
        lblDetalhe.setText("+" + NumberParser.formatCurrency(proj.getAReceber())
            + " rec.  •  -" + NumberParser.formatCurrency(proj.getAPagar()) + " pag.");
    }

    private void atualizarKPIsOperacionais(int safras, int funcionarios,
                                            int talhoes, double area, int manutencao) {
        lblSafras.setText(String.valueOf(safras));
        lblFuncionarios.setText(String.valueOf(funcionarios));
        lblTalhoes.setText(String.valueOf(talhoes));
        lblAreaTotal.setText(String.format(PT_BR, "(%.1f ha)", area));
        lblPatrimonioManutencao.setText(String.valueOf(manutencao));
    }

    private void atualizarGraficoFluxoMensal(Map<String, double[]> totaisMensais) {
        XYChart.Series<String, Number> serieReceitas = new XYChart.Series<>();
        serieReceitas.setName("Receitas");

        XYChart.Series<String, Number> serieDespesas = new XYChart.Series<>();
        serieDespesas.setName("Despesas");

        List<String> categorias = new ArrayList<>();
        for (Map.Entry<String, double[]> entry : totaisMensais.entrySet()) {
            String labelMes = formatarMesAno(entry.getKey());
            categorias.add(labelMes);
            double rec = entry.getValue()[0];
            double desp = entry.getValue()[1];

            XYChart.Data<String, Number> dRec = new XYChart.Data<>(labelMes, rec);
            XYChart.Data<String, Number> dDesp = new XYChart.Data<>(labelMes, desp);
            instalarTooltipBarra(dRec, "Receitas (" + labelMes + "): " + NumberParser.formatCurrency(rec));
            instalarTooltipBarra(dDesp, "Despesas (" + labelMes + "): " + NumberParser.formatCurrency(desp));

            serieReceitas.getData().add(dRec);
            serieDespesas.getData().add(dDesp);
        }

        xAxisMeses.setCategories(FXCollections.observableArrayList(categorias));
        chartFluxoMensal.getData().setAll(List.of(serieReceitas, serieDespesas));
    }

    private void instalarTooltipBarra(XYChart.Data<String, Number> data, String texto) {
        data.nodeProperty().addListener((obs, oldNode, newNode) -> {
            if (newNode != null) {
                Tooltip.install(newNode, new Tooltip(texto));
            }
        });
    }

    private String formatarMesAno(String ymStr) {
        try {
            YearMonth ym = YearMonth.parse(ymStr);
            String formatted = ym.format(MES_ANO_FMT).replace(".", "");
            return NumberParser.capitalizeFirst(formatted);
        } catch (Exception e) {
            return ymStr;
        }
    }

    private void atualizarGraficoDespesasCategoria(Map<String, Double> categorias) {
        ObservableList<PieChart.Data> pie = FXCollections.observableArrayList();
        if (categorias == null || categorias.isEmpty()) {
            chartDespesasCategoria.setData(pie);
            chartDespesasCategoria.setTitle("Sem despesas no período");
            return;
        }

        chartDespesasCategoria.setTitle("");
        int count = 0;
        double outras = 0.0;
        for (Map.Entry<String, Double> entry : categorias.entrySet()) {
            if (count < 6) {
                pie.add(new PieChart.Data(
                    entry.getKey() + " (" + NumberParser.formatCurrency(entry.getValue()) + ")",
                    entry.getValue()));
            } else {
                outras += entry.getValue();
            }
            count++;
        }
        if (outras > 0) {
            pie.add(new PieChart.Data("Outras (" + NumberParser.formatCurrency(outras) + ")", outras));
        }
        chartDespesasCategoria.setData(pie);
    }

    private void atualizarGraficoCulturas(Map<String, Integer> culturas) {
        ObservableList<PieChart.Data> pieCulturas = FXCollections.observableArrayList();
        if (culturas == null || culturas.isEmpty()) {
            chartCulturas.setData(pieCulturas);
            chartCulturas.setTitle("Nenhuma cultura ativa");
            return;
        }
        chartCulturas.setTitle("");
        culturas.forEach((k, v) -> pieCulturas.add(new PieChart.Data(k + " (" + v + ")", v)));
        chartCulturas.setData(pieCulturas);
    }

    private void setAlertaVisible(HBox box, boolean visible) {
        box.setVisible(visible);
        box.setManaged(visible);
    }

    // --- Navegação ---
    @FXML private void navigateToFinanceiro()   { if (mainViewController != null) mainViewController.handleShowFinanceiro(); }
    @FXML private void navigateToEstoque()      { if (mainViewController != null) mainViewController.handleShowEstoque(); }
    @FXML private void navigateToPatrimonio()   { if (mainViewController != null) mainViewController.handleShowPatrimonio(); }
    @FXML private void navigateToContas()       { if (mainViewController != null) mainViewController.handleShowContas(); }
    @FXML private void navigateToSafras()       { if (mainViewController != null) mainViewController.handleShowSafras(); }
    @FXML private void navigateToFuncionarios() { if (mainViewController != null) mainViewController.handleShowFuncionarios(); }
}
