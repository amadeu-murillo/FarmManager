package com.farmmanager.controller;

import com.farmmanager.model.*;
import com.farmmanager.service.PdfReportService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.chart.PieChart;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller da tela de Histórico e Relatórios de Safras.
 *
 * Melhorias de UX aplicadas:
 * ─ Correção do FXML: IDs alinhados entre Java e FXML (colHistId, colHistCultura, etc.)
 * ─ Colunas colHistProducaoKg e colHistProducaoSacos adicionadas (existiam no FXML novo)
 * ─ Gráfico 1 (chartProducao): PieChart de produção por cultura — correto
 * ─ Gráfico 2 (chartFinanceiro): PieChart de resultado financeiro (custo vs receita)
 * ─ KPIs: lblTotalSafras, lblTotalProducaoSacos, lblTotalCustos, lblTotalReceitas, lblTotalLucro
 * ─ Feedback visual: células coloridas (lucro verde / prejuízo vermelho)
 * ─ Toast de sucesso ao exportar CSV
 * ─ Tooltip nas colunas da tabela
 * ─ Placeholder descritivo quando filtro não retorna resultados
 * ─ Linha selecionada exibe painel de resumo inline
 * ─ AppExecutor em vez de new Thread()
 * ─ Logger em vez de printStackTrace()
 * ─ Formatação ISO-8601 de data de colheita (exibe DD/MM/YYYY para o usuário)
 */
public class HistoricoSafrasController {

    private static final Logger LOG = AppLogger.get(HistoricoSafrasController.class);

    // ── DAOs ──────────────────────────────────────────────────────────
    private final SafraDAO          safraDAO          = new SafraDAO();
    private final TalhaoDAO         talhaoDAO         = new TalhaoDAO();
    private final AtividadeSafraDAO atividadeSafraDAO = new AtividadeSafraDAO();
    private final EstoqueDAO        estoqueDAO        = new EstoqueDAO();

    // ── Listas ────────────────────────────────────────────────────────
    private List<SafraHistoricoInfo>          listaMestra     = new ArrayList<>();
    private final ObservableList<SafraHistoricoInfo> dadosTabela =
        FXCollections.observableArrayList();
    private final ObservableList<PieChart.Data> dadosPieProducao   =
        FXCollections.observableArrayList();
    private final ObservableList<PieChart.Data> dadosPieFinanceiro =
        FXCollections.observableArrayList();

    // ── Formatadores ──────────────────────────────────────────────────
    private final NumberFormat     currency   = NumberFormat.getCurrencyInstance(new Locale("pt","BR"));
    private final DecimalFormat    decimal    = new DecimalFormat("#,##0.00");
    private final DateTimeFormatter dbFmt     = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final DateTimeFormatter dbDateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private final DateTimeFormatter displayFmt= DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ── Filtros ───────────────────────────────────────────────────────
    @FXML private ComboBox<String> filtroCultura;
    @FXML private ComboBox<String> filtroTalhao;   // String (nome) para simplicidade
    @FXML private TextField        filtroBusca;
    @FXML private DatePicker       filtroDataInicio;
    @FXML private DatePicker       filtroDataFim;
    @FXML private Button           btnLimparFiltro;
    @FXML private Button           btnExportarCsv;
    @FXML private Button           btnExportarPdf;
    private boolean atualizandoFiltros = false;

    // ── KPIs ──────────────────────────────────────────────────────────
    @FXML private Label lblTotalSafras;
    @FXML private Label lblTotalProducaoSacos;
    @FXML private Label lblProdMediaPeriodo;
    @FXML private Label lblTotalCustos;
    @FXML private Label lblTotalReceitas;
    @FXML private Label lblTotalLucro;

    // ── Gráficos ──────────────────────────────────────────────────────
    @FXML private PieChart chartProducao;    // produção por cultura
    @FXML private PieChart chartFinanceiro;  // custo × receita

    // ── Tabela ────────────────────────────────────────────────────────
    @FXML private TableView<SafraHistoricoInfo>               tabelaHistorico;
    @FXML private TableColumn<SafraHistoricoInfo, Integer>    colHistId;
    @FXML private TableColumn<SafraHistoricoInfo, String>     colHistCultura;
    @FXML private TableColumn<SafraHistoricoInfo, String>     colHistAno;
    @FXML private TableColumn<SafraHistoricoInfo, String>     colHistTalhao;
    @FXML private TableColumn<SafraHistoricoInfo, String>     colHistDataColheita;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistProducaoKg;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistProducaoSacos;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistProdSCHA;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistCusto;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistReceita;
    @FXML private TableColumn<SafraHistoricoInfo, Double>     colHistLucro;

    // ── Loading ───────────────────────────────────────────────────────
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private ScrollPane        contentScrollPane;

    // ── Painel de detalhe inline ──────────────────────────────────────
    @FXML private VBox   painelDetalhe;
    @FXML private Label  lblDetalheSafra;
    @FXML private Label  lblDetalheCusto;
    @FXML private Label  lblDetalheReceita;
    @FXML private Label  lblDetalheLucro;
    @FXML private Label  lblDetalheEstoque;
    @FXML private Label  lblDetalheIndicadores;
    @FXML private Button btnExportarPdfIndividual;

    // ── Toast ─────────────────────────────────────────────────────────
    @FXML private Label lblToast;

    // ─────────────────────────────────────────────────────────────────
    // DTO interno
    // ─────────────────────────────────────────────────────────────────
    public static class SafraHistoricoInfo {
        private final SafraInfo base;
        private final double custoTotal;
        private final double receitaTotal;
        private final double valorEmEstoque;
        private final double lucro;
        private final String dataColheitaDisplay;  // DD/MM/YYYY para exibição

        public SafraHistoricoInfo(SafraInfo base, double custo, double receita,
                                   double estoque, double lucro, String dataColheitaDisplay) {
            this.base = base;
            this.custoTotal = custo;
            this.receitaTotal = receita;
            this.valorEmEstoque = estoque;
            this.lucro = lucro;
            this.dataColheitaDisplay = dataColheitaDisplay;
        }

        // Delegados à SafraInfo
        public SafraInfo getBase()                  { return base; }
        public int    getId()                       { return base.getId(); }
        public String getAnoInicio()                { return base.getAnoInicio(); }
        public String getCultura()                  { return base.getCultura(); }
        public String getTalhaoNome()               { return base.getTalhaoNome(); }
        public double getAreaHectares()             { return base.getAreaHectares(); }
        public String getDataColheitaDisplay()      { return dataColheitaDisplay; }
        public double getProducaoTotalKg()          { return base.getProducaoTotalKg(); }
        public double getProducaoTotalSacos()       { return base.getProducaoTotalSacos(); }
        public double getProducaoSacosPorHectare()  { return base.getProducaoSacosPorHectare(); }
        public String getStatus()                   { return base.getStatus(); }

        // Financeiros
        public double getCustoTotal()     { return custoTotal; }
        public double getReceitaTotal()   { return receitaTotal; }
        public double getValorEmEstoque() { return valorEmEstoque; }
        public double getLucro()          { return lucro; }

        public SafraResumoFinanceiro toResumo() {
            return new SafraResumoFinanceiro(
                base.getId(), custoTotal, receitaTotal, valorEmEstoque, lucro,
                base.getAreaHectares(), base.getProducaoTotalSacos());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // initialize
    // ─────────────────────────────────────────────────────────────────
    @FXML
    public void initialize() {
        configurarTabela();
        configurarGraficos();
        configurarPainelDetalhe();

        // Ocultar toast inicialmente
        if (lblToast != null) { lblToast.setVisible(false); lblToast.setManaged(false); }
        // Ocultar painel de detalhe até selecionar linha
        if (painelDetalhe != null) { painelDetalhe.setVisible(false); painelDetalhe.setManaged(false); }

        UiUtil.configureDatePickerBr(filtroDataInicio);
        UiUtil.configureDatePickerBr(filtroDataFim);

        // Listeners de filtros
        filtroCultura.valueProperty().addListener((o, ov, nv) -> {
            if (!atualizandoFiltros) aplicarFiltro();
        });
        filtroTalhao.valueProperty().addListener((o, ov, nv) -> {
            if (!atualizandoFiltros) aplicarFiltro();
        });
        if (filtroBusca != null) {
            filtroBusca.textProperty().addListener((o, ov, nv) -> {
                if (!atualizandoFiltros) aplicarFiltro();
            });
        }
        filtroDataInicio.valueProperty().addListener((o, ov, nv) -> {
            if (!atualizandoFiltros) aplicarFiltro();
        });
        filtroDataFim.valueProperty().addListener((o, ov, nv) -> {
            if (!atualizandoFiltros) aplicarFiltro();
        });

        UiUtil.installDoubleClick(tabelaHistorico, s -> handleExportarPdfIndividual());
        tabelaHistorico.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.F5) {
                carregarDados();
            }
        });
        ContextMenu ctx = new ContextMenu();
        MenuItem itemPdfIndiv = new MenuItem("📄  PDF desta Safra");
        itemPdfIndiv.setOnAction(e -> handleExportarPdfIndividual());
        ctx.getItems().add(itemPdfIndiv);
        ctx.setOnShowing(e -> itemPdfIndiv.setDisable(tabelaHistorico.getSelectionModel().getSelectedItem() == null));
        tabelaHistorico.setContextMenu(ctx);

        carregarDados();
    }

    // ─────────────────────────────────────────────────────────────────
    // Configuração da tabela
    // ─────────────────────────────────────────────────────────────────
    private void configurarTabela() {
        colHistId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colHistCultura.setCellValueFactory(new PropertyValueFactory<>("cultura"));
        colHistAno.setCellValueFactory(new PropertyValueFactory<>("anoInicio"));
        colHistTalhao.setCellValueFactory(new PropertyValueFactory<>("talhaoNome"));
        colHistDataColheita.setCellValueFactory(new PropertyValueFactory<>("dataColheitaDisplay"));
        colHistProducaoKg.setCellValueFactory(new PropertyValueFactory<>("producaoTotalKg"));
        colHistProducaoSacos.setCellValueFactory(new PropertyValueFactory<>("producaoTotalSacos"));
        colHistProdSCHA.setCellValueFactory(new PropertyValueFactory<>("producaoSacosPorHectare"));
        colHistCusto.setCellValueFactory(new PropertyValueFactory<>("custoTotal"));
        colHistReceita.setCellValueFactory(new PropertyValueFactory<>("receitaTotal"));
        colHistLucro.setCellValueFactory(new PropertyValueFactory<>("lucro"));

        tabelaHistorico.setItems(dadosTabela);
        tabelaHistorico.setPlaceholder(new Label(
            "Nenhuma safra colhida encontrada para os filtros selecionados.\n" +
            "Experimente limpar os filtros ou registrar uma colheita na tela de Safras."));

        // Tooltips nos cabeçalhos das colunas
        setColumnTooltip(colHistProdSCHA, "Produtividade em sacos por hectare");
        setColumnTooltip(colHistLucro, "Lucro = Receita de vendas + Valor em estoque − Custo total de insumos");
        setColumnTooltip(colHistProducaoKg, "Peso total colhido em quilogramas");

        // Formatação de células numéricas
        colHistProducaoKg.setCellFactory(c -> cellDecimal("kg"));
        colHistProducaoSacos.setCellFactory(c -> cellDecimal("sc"));
        colHistProdSCHA.setCellFactory(c -> cellDecimal("sc/ha"));
        colHistCusto.setCellFactory(c -> cellCurrency(false));     // sempre vermelho
        colHistReceita.setCellFactory(c -> cellCurrency(true));    // sempre verde
        colHistLucro.setCellFactory(c -> cellLucro());             // verde/vermelho dinâmico

        // Colorir linha inteira pelo lucro
        tabelaHistorico.setRowFactory(tv -> new TableRow<SafraHistoricoInfo>() {
            @Override
            protected void updateItem(SafraHistoricoInfo item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("row-lucro", "row-prejuizo", "row-neutro");
                if (!empty && item != null) {
                    if (item.getLucro() > 0)      getStyleClass().add("row-lucro");
                    else if (item.getLucro() < 0) getStyleClass().add("row-prejuizo");
                    else                           getStyleClass().add("row-neutro");
                }
            }
        });

        // Painel de detalhe ao selecionar linha
        tabelaHistorico.getSelectionModel().selectedItemProperty().addListener(
            (obs, ov, nv) -> atualizarPainelDetalhe(nv));
    }

    // ─────────────────────────────────────────────────────────────────
    // Configuração dos gráficos
    // ─────────────────────────────────────────────────────────────────
    private void configurarGraficos() {
        chartProducao.setData(dadosPieProducao);
        chartProducao.setAnimated(true);
        chartProducao.setLabelLineLength(15);
        chartProducao.setLegendVisible(true);

        chartFinanceiro.setData(dadosPieFinanceiro);
        chartFinanceiro.setAnimated(true);
        chartFinanceiro.setLabelLineLength(15);
        chartFinanceiro.setLegendVisible(true);
    }

    // ─────────────────────────────────────────────────────────────────
    // Painel de detalhe inline (abaixo da tabela)
    // ─────────────────────────────────────────────────────────────────
    private void configurarPainelDetalhe() {
        if (painelDetalhe == null) return;
        painelDetalhe.setVisible(false);
        painelDetalhe.setManaged(false);
    }

    private void atualizarPainelDetalhe(SafraHistoricoInfo item) {
        if (painelDetalhe == null) return;
        if (item == null) {
            painelDetalhe.setVisible(false);
            painelDetalhe.setManaged(false);
            return;
        }

        lblDetalheSafra.setText(
            item.getCultura() + " — " + item.getAnoInicio() +
            " | Talhão: " + item.getTalhaoNome() +
            " | Colhida em: " + item.getDataColheitaDisplay());

        lblDetalheCusto.setText("Custo total de insumos: " + currency.format(item.getCustoTotal()));
        lblDetalheReceita.setText("Receita de vendas: " + currency.format(item.getReceitaTotal()));
        lblDetalheEstoque.setText("Valor ainda em estoque: " + currency.format(item.getValorEmEstoque()));

        String lucroTexto = currency.format(item.getLucro());
        if (item.getLucro() > 0) {
            lblDetalheLucro.setText("✔  Lucro: " + lucroTexto);
            lblDetalheLucro.getStyleClass().removeAll("negativo-text");
            lblDetalheLucro.getStyleClass().add("positivo-text");
        } else if (item.getLucro() < 0) {
            lblDetalheLucro.setText("✘  Prejuízo: " + lucroTexto);
            lblDetalheLucro.getStyleClass().removeAll("positivo-text");
            lblDetalheLucro.getStyleClass().add("negativo-text");
        } else {
            lblDetalheLucro.setText("Balanço neutro: R$ 0,00");
            lblDetalheLucro.getStyleClass().removeAll("positivo-text","negativo-text");
        }

        painelDetalhe.setVisible(true);
        painelDetalhe.setManaged(true);

        if (lblDetalheIndicadores != null) {
            SafraResumoFinanceiro r = item.toResumo();
            double recBruta = item.getReceitaTotal() + item.getValorEmEstoque();
            double margemPct = recBruta > 0 ? (item.getLucro() / recBruta) * 100.0 : 0.0;
            String peStr = r.getPontoEquilibrioSaca() > 0
                ? NumberParser.formatCurrency(r.getPontoEquilibrioSaca()) + "/sc"
                : "N/A";
            lblDetalheIndicadores.setText(String.format(
                "Custo/ha: %s  |  Ponto de equilíbrio: %s  |  Margem sobre receita bruta: %s%%",
                NumberParser.formatCurrency(r.getCustoPorHectare()),
                peStr,
                NumberParser.formatDecimal(margemPct)));
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Carregamento assíncrono (consulta agregada sem N+1)
    // ─────────────────────────────────────────────────────────────────
    private void carregarDados() {
        Task<HistoricoPageData> task = new Task<>() {
            @Override
            protected HistoricoPageData call() throws SQLException {
                List<SafraInfo> todas = safraDAO.listSafrasComInfo();
                List<Talhao> talhoes = talhaoDAO.listTalhoes();
                Map<Integer, SafraResumoFinanceiro> resumos = safraDAO.listResumosSafrasColhidas();

                List<SafraHistoricoInfo> comFinanceiro = new ArrayList<>();
                for (SafraInfo s : todas) {
                    if (!AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(s.getStatus())) continue;

                    SafraResumoFinanceiro r = resumos.getOrDefault(s.getId(),
                        new SafraResumoFinanceiro(s.getId(), 0, 0, 0, 0, s.getAreaHectares(), s.getProducaoTotalSacos()));
                    String dataDisplay = formatarDataColheita(s.getDataColheitaEfetiva());

                    comFinanceiro.add(new SafraHistoricoInfo(
                        s, r.getCustoTotal(), r.getReceitaVendas(), r.getValorEmEstoque(), r.getLucro(), dataDisplay));
                }

                return new HistoricoPageData(comFinanceiro, talhoes);
            }
        };

        task.setOnSucceeded(e -> {
            HistoricoPageData data = task.getValue();
            listaMestra = data.safrasComFinanceiro;
            popularFiltros(data.talhoes, data.safrasComFinanceiro);
            aplicarFiltro();
            showLoading(false);
        });

        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar histórico de safras.", task.getException());
            AlertUtil.showError("Erro ao Carregar",
                "Não foi possível carregar o histórico.\n" +
                "Verifique a conexão com o banco e tente novamente.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(task);
    }

    private String formatarDataColheita(String raw) {
        if (raw == null || raw.isBlank()) return "—";
        try {
            return LocalDateTime.parse(raw, dbFmt).format(displayFmt);
        } catch (DateTimeParseException e1) {
            try {
                return LocalDate.parse(raw, dbDateFmt).format(displayFmt);
            } catch (DateTimeParseException e2) {
                return raw;
            }
        }
    }

    private void setColumnTooltip(TableColumn<?, ?> col, String tooltipText) {
        Label label = new Label(col.getText());
        label.setTooltip(new Tooltip(tooltipText));
        col.setText("");
        col.setGraphic(label);
    }

    // ─────────────────────────────────────────────────────────────────
    // Filtros
    // ─────────────────────────────────────────────────────────────────
    private void popularFiltros(List<Talhao> talhoes, List<SafraHistoricoInfo> safras) {
        atualizandoFiltros = true;
        try {
            // Cultura
            List<String> culturas = safras.stream()
                .map(SafraHistoricoInfo::getCultura).distinct().sorted()
                .collect(Collectors.toList());
            filtroCultura.getItems().setAll("Todas as culturas");
            filtroCultura.getItems().addAll(culturas);
            filtroCultura.getSelectionModel().select(0);

            // Talhão
            List<String> nomesTalhoes = talhoes.stream()
                .map(Talhao::getNome).sorted().collect(Collectors.toList());
            filtroTalhao.getItems().setAll("Todos os talhões");
            filtroTalhao.getItems().addAll(nomesTalhoes);
            filtroTalhao.getSelectionModel().select(0);
        } finally {
            atualizandoFiltros = false;
        }
    }

    @FXML
    private void aplicarFiltro() {
        String cultura  = filtroCultura.getValue();
        String talhao   = filtroTalhao.getValue();
        String q        = filtroBusca != null && filtroBusca.getText() != null
            ? filtroBusca.getText().toLowerCase().trim() : "";
        LocalDate dIni  = filtroDataInicio.getValue();
        LocalDate dFim  = filtroDataFim.getValue();

        // Validação: data início não pode ser depois da data fim
        if (dIni != null && dFim != null && dIni.isAfter(dFim)) {
            mostrarToast("⚠  Data início não pode ser maior que a data fim.", false);
            return;
        }

        List<SafraHistoricoInfo> filtradas = listaMestra.stream().filter(s -> {
            boolean okCultura = cultura == null || cultura.startsWith("Todas") || s.getCultura().equals(cultura);
            boolean okTalhao  = talhao  == null || talhao.startsWith("Todos")  || s.getTalhaoNome().equals(talhao);
            boolean okBusca   = q.isEmpty()
                || (s.getCultura() != null && s.getCultura().toLowerCase().contains(q))
                || (s.getAnoInicio() != null && s.getAnoInicio().toLowerCase().contains(q))
                || (s.getTalhaoNome() != null && s.getTalhaoNome().toLowerCase().contains(q));
            boolean okData    = true;

            if ((dIni != null || dFim != null) && !s.getDataColheitaDisplay().equals("—")) {
                try {
                    LocalDate dc = LocalDate.parse(s.getDataColheitaDisplay(), displayFmt);
                    if (dIni != null && dc.isBefore(dIni)) okData = false;
                    if (dFim != null && dc.isAfter(dFim))  okData = false;
                } catch (DateTimeParseException ex) {
                    okData = false;
                }
            }
            return okCultura && okTalhao && okBusca && okData;
        }).collect(Collectors.toList());

        dadosTabela.setAll(filtradas);
        atualizarKPIs(filtradas);
        atualizarGraficos(filtradas);

        // Feedback de filtro ativo
        boolean filtroAtivo = (cultura != null && !cultura.startsWith("Todas")) ||
                              (talhao  != null && !talhao.startsWith("Todos"))  ||
                              !q.isEmpty() || dIni != null || dFim != null;
        if (filtroAtivo && filtradas.isEmpty()) {
            mostrarToast("Nenhuma safra encontrada com esses filtros. Tente ampliar o período.", false);
        }
    }

    @FXML
    private void handleLimparFiltro() {
        atualizandoFiltros = true;
        try {
            filtroCultura.getSelectionModel().select(0);
            filtroTalhao.getSelectionModel().select(0);
            if (filtroBusca != null) filtroBusca.clear();
            filtroDataInicio.setValue(null);
            filtroDataFim.setValue(null);
        } finally {
            atualizandoFiltros = false;
        }
        aplicarFiltro();
    }

    // ─────────────────────────────────────────────────────────────────
    // KPIs
    // ─────────────────────────────────────────────────────────────────
    private void atualizarKPIs(List<SafraHistoricoInfo> lista) {
        int    total     = lista.size();
        double prodSacos = lista.stream().mapToDouble(SafraHistoricoInfo::getProducaoTotalSacos).sum();
        double totalArea = lista.stream().mapToDouble(SafraHistoricoInfo::getAreaHectares).sum();
        double custo     = lista.stream().mapToDouble(SafraHistoricoInfo::getCustoTotal).sum();
        double receita   = lista.stream().mapToDouble(SafraHistoricoInfo::getReceitaTotal).sum();
        double lucro     = lista.stream().mapToDouble(SafraHistoricoInfo::getLucro).sum();

        lblTotalSafras.setText(String.valueOf(total));
        lblTotalProducaoSacos.setText(decimal.format(prodSacos) + " sc");
        if (lblProdMediaPeriodo != null) {
            if (totalArea > 0) {
                lblProdMediaPeriodo.setText("Média: " + decimal.format(prodSacos / totalArea) + " sc/ha");
            } else {
                lblProdMediaPeriodo.setText("Média: – sc/ha");
            }
        }
        lblTotalCustos.setText(currency.format(custo));
        lblTotalReceitas.setText(currency.format(receita));
        lblTotalLucro.setText(currency.format(lucro));

        lblTotalLucro.getStyleClass().removeAll("positivo-text","negativo-text");
        if (lucro > 0)      lblTotalLucro.getStyleClass().add("positivo-text");
        else if (lucro < 0) lblTotalLucro.getStyleClass().add("negativo-text");
    }

    // ─────────────────────────────────────────────────────────────────
    // Gráficos
    // ─────────────────────────────────────────────────────────────────
    private void atualizarGraficos(List<SafraHistoricoInfo> lista) {
        // Pie 1: produção por cultura (sacos)
        Map<String, Double> prodCultura = lista.stream().collect(
            Collectors.groupingBy(SafraHistoricoInfo::getCultura,
                                  Collectors.summingDouble(SafraHistoricoInfo::getProducaoTotalSacos)));
        dadosPieProducao.clear();
        prodCultura.entrySet().stream()
            .sorted(Map.Entry.<String,Double>comparingByValue().reversed())
            .forEach(e -> dadosPieProducao.add(new PieChart.Data(
                e.getKey() + " (" + decimal.format(e.getValue()) + " sc)", e.getValue())));
        if (dadosPieProducao.isEmpty())
            dadosPieProducao.add(new PieChart.Data("Sem dados", 1));

        // Pie 2: resultado financeiro (custo total × receita total)
        double totalCusto   = lista.stream().mapToDouble(SafraHistoricoInfo::getCustoTotal).sum();
        double totalReceita = lista.stream().mapToDouble(SafraHistoricoInfo::getReceitaTotal).sum();
        double totalEstoque = lista.stream().mapToDouble(SafraHistoricoInfo::getValorEmEstoque).sum();
        dadosPieFinanceiro.clear();
        if (totalCusto > 0 || totalReceita > 0 || totalEstoque > 0) {
            if (totalCusto   > 0) dadosPieFinanceiro.add(new PieChart.Data("Custo (" + currency.format(totalCusto)   + ")", totalCusto));
            if (totalReceita > 0) dadosPieFinanceiro.add(new PieChart.Data("Receita (" + currency.format(totalReceita) + ")", totalReceita));
            if (totalEstoque > 0) dadosPieFinanceiro.add(new PieChart.Data("Estoque (" + currency.format(totalEstoque) + ")", totalEstoque));
        } else {
            dadosPieFinanceiro.add(new PieChart.Data("Sem dados financeiros", 1));
        }

        instalarTooltipsPizza(dadosPieProducao, false);
        instalarTooltipsPizza(dadosPieFinanceiro, true);
    }

    private void instalarTooltipsPizza(ObservableList<PieChart.Data> dados, boolean monetario) {
        double total = dados.stream().mapToDouble(PieChart.Data::getPieValue).sum();
        if (total <= 0) return;
        Platform.runLater(() -> {
            for (PieChart.Data d : dados) {
                if (d.getNode() == null) continue;
                double pct = (d.getPieValue() / total) * 100.0;
                String valorStr = monetario ? currency.format(d.getPieValue()) : decimal.format(d.getPieValue()) + " sc";
                Tooltip.install(d.getNode(), new Tooltip(String.format("%s — %s (%.1f%%)", d.getName(), valorStr, pct)));
            }
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // Exportar CSV
    // ─────────────────────────────────────────────────────────────────
    @FXML
    private void handleExportarCsv() {
        if (dadosTabela.isEmpty()) {
            mostrarToast("⚠  Não há dados para exportar. Limpe os filtros ou aguarde o carregamento.", false);
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Relatório de Safras");
        fc.setInitialFileName("Relatorio_Safras_" +
            LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV (*.csv)", "*.csv"));
        File file = fc.showSaveDialog(tabelaHistorico.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
            w.write("\uFEFF"); // BOM para Excel
            w.println("ID;Cultura;Safra (Ano);Talhão;Área (ha);Data Colheita;" +
                      "Produção (kg);Produção (sc);Produtividade (sc/ha);" +
                      "Custo Total (R$);Receita Vendas (R$);Valor Estoque (R$);Lucro/Prejuízo (R$)");

            for (SafraHistoricoInfo s : dadosTabela) {
                w.printf(Locale.US,
                    "%d;\"%s\";\"%s\";\"%s\";%.2f;\"%s\";%.2f;%.2f;%.2f;%.2f;%.2f;%.2f;%.2f%n",
                    s.getId(),
                    s.getCultura().replace("\"","\"\""),
                    s.getAnoInicio(),
                    s.getTalhaoNome().replace("\"","\"\""),
                    s.getAreaHectares(),
                    s.getDataColheitaDisplay(),
                    s.getProducaoTotalKg(),
                    s.getProducaoTotalSacos(),
                    s.getProducaoSacosPorHectare(),
                    s.getCustoTotal(),
                    s.getReceitaTotal(),
                    s.getValorEmEstoque(),
                    s.getLucro());
            }

            mostrarToast("✔  Relatório exportado com sucesso: " + file.getName(), true);

        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV de histórico.", e);
            AlertUtil.showError("Erro ao Exportar",
                "Não foi possível salvar o arquivo.\n" +
                "Verifique se o arquivo não está aberto em outro programa.\n\n" +
                "Erro: " + e.getMessage());
        }
    }

    @FXML
    private void handleExportarPdf() {
        if (dadosTabela.isEmpty()) {
            mostrarToast("⚠  Não há dados para exportar. Limpe os filtros ou aguarde o carregamento.", false);
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Histórico de Safras em PDF");
        fc.setInitialFileName("Historico_Safras_" + LocalDate.now().format(dbDateFmt) + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos PDF (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(tabelaHistorico.getScene().getWindow());
        if (file == null) return;

        try {
            List<SafraInfo> safras = new ArrayList<>();
            Map<Integer, SafraResumoFinanceiro> resumos = new LinkedHashMap<>();
            for (SafraHistoricoInfo info : dadosTabela) {
                safras.add(info.getBase());
                resumos.put(info.getId(), info.toResumo());
            }
            PdfReportService.gerarRelatorioHistoricoSafrasPdf(safras, resumos, file);
            mostrarToast("✔  Relatório PDF gerado com sucesso: " + file.getName(), true);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar PDF de histórico.", e);
            AlertUtil.showError("Erro ao Exportar PDF", "Não foi possível gerar o PDF: " + e.getMessage());
        }
    }

    @FXML
    private void handleExportarPdfIndividual() {
        SafraHistoricoInfo sel = tabelaHistorico.getSelectionModel().getSelectedItem();
        if (sel == null) {
            mostrarToast("⚠  Selecione uma safra na tabela para gerar o PDF individual.", false);
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Relatório Detalhado da Safra (PDF)");
        fc.setInitialFileName("Relatorio_Safra_" + sel.getId() + "_" + sel.getCultura().replace(" ", "_") + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos PDF (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(tabelaHistorico.getScene().getWindow());
        if (file == null) return;

        try {
            List<AtividadeSafra> atividades = atividadeSafraDAO.listAtividadesPorSafra(sel.getId());
            Map<Integer, String> nomesInsumos = new HashMap<>();
            for (EstoqueItem item : estoqueDAO.listEstoque()) {
                nomesInsumos.put(item.getId(), item.getItemNome());
            }
            PdfReportService.gerarRelatorioSafraPdf(sel.getBase(), atividades, nomesInsumos, sel.toResumo(), file);
            mostrarToast("✔  PDF da safra gerado: " + file.getName(), true);
        } catch (IOException | SQLException e) {
            LOG.log(Level.WARNING, "Erro ao gerar PDF individual da safra.", e);
            AlertUtil.showError("Erro ao Exportar PDF", "Não foi possível gerar o PDF: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Loading
    // ─────────────────────────────────────────────────────────────────
    private void showLoading(boolean on) {
        loadingIndicator.setVisible(on);
        loadingIndicator.setManaged(on);
        contentScrollPane.setDisable(on);
        contentScrollPane.setOpacity(on ? 0.5 : 1.0);
    }

    // ─────────────────────────────────────────────────────────────────
    // Toast de feedback rápido (aparece 3 s e some)
    // ─────────────────────────────────────────────────────────────────
    private void mostrarToast(String msg, boolean sucesso) {
        if (sucesso) {
            AlertUtil.showSuccessToast(msg);
        } else {
            AlertUtil.showWarningToast(msg);
        }
        if (lblToast == null) return;
        lblToast.setText(msg);
        lblToast.getStyleClass().removeAll("toast-sucesso","toast-aviso");
        lblToast.getStyleClass().add(sucesso ? "toast-sucesso" : "toast-aviso");
        lblToast.setVisible(true);
        lblToast.setManaged(true);
        lblToast.setOpacity(1.0);

        // Fade out após 3 segundos
        PauseTransition pause = new PauseTransition(Duration.seconds(3));
        pause.setOnFinished(e -> {
            FadeTransition fade = new FadeTransition(Duration.millis(600), lblToast);
            fade.setFromValue(1.0);
            fade.setToValue(0.0);
            fade.setOnFinished(f -> { lblToast.setVisible(false); lblToast.setManaged(false); });
            fade.play();
        });
        pause.play();
    }

    // ─────────────────────────────────────────────────────────────────
    // Factories de células
    // ─────────────────────────────────────────────────────────────────
    private TableCell<SafraHistoricoInfo, Double> cellDecimal(String unidade) {
        return new TableCell<>() {
            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || val == null) { setText(null); return; }
                setText(decimal.format(val) + (unidade.isEmpty() ? "" : " " + unidade));
                setAlignment(Pos.CENTER_RIGHT);
            }
        };
    }

    private TableCell<SafraHistoricoInfo, Double> cellCurrency(boolean alwaysColorPositive) {
        return new TableCell<>() {
            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                getStyleClass().removeAll("positivo-text","negativo-text");
                if (empty || val == null) { setText(null); return; }
                setText(currency.format(val));
                setAlignment(Pos.CENTER_RIGHT);
                getStyleClass().add(alwaysColorPositive ? "positivo-text" : "negativo-text");
            }
        };
    }

    private TableCell<SafraHistoricoInfo, Double> cellLucro() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                getStyleClass().removeAll("positivo-text","negativo-text");
                if (empty || val == null) { setText(null); return; }
                setText(currency.format(val));
                setAlignment(Pos.CENTER_RIGHT);
                setStyle("-fx-font-weight: bold;");
                if (val > 0)      getStyleClass().add("positivo-text");
                else if (val < 0) getStyleClass().add("negativo-text");
            }
        };
    }

    // ─────────────────────────────────────────────────────────────────
    // DTO de carregamento
    // ─────────────────────────────────────────────────────────────────
    private static class HistoricoPageData {
        final List<SafraHistoricoInfo> safrasComFinanceiro;
        final List<Talhao>             talhoes;
        HistoricoPageData(List<SafraHistoricoInfo> s, List<Talhao> t) {
            safrasComFinanceiro = s; talhoes = t;
        }
    }
}
