package com.farmmanager.controller;

import com.farmmanager.model.*;
import com.farmmanager.service.OperacoesService;
import com.farmmanager.service.PdfReportService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.DateTimeUtil;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para SafrasView.fxml.
 * Usa AppExecutor, OperacoesService (transações atômicas + FK) e PdfReportService.
 */
public class SafrasController {

    private static final Logger LOG = AppLogger.get(SafrasController.class);

    // KPIs superiores
    @FXML private Label lblKpiSafrasAtivas;
    @FXML private Label lblKpiSafrasColhidas;
    @FXML private Label lblKpiAreaTalhoes;
    @FXML private Label lblKpiProducaoTotal;

    // Tabela Safras
    @FXML private TableView<SafraInfo> tabelaSafras;
    @FXML private TableColumn<SafraInfo, Integer> colSafraId;
    @FXML private TableColumn<SafraInfo, String>  colSafraCultura;
    @FXML private TableColumn<SafraInfo, String>  colSafraAno;
    @FXML private TableColumn<SafraInfo, String>  colSafraTalhao;
    @FXML private TableColumn<SafraInfo, String>  colSafraStatus;
    @FXML private TableColumn<SafraInfo, Double>  colSafraProd;
    @FXML private TableColumn<SafraInfo, Double>  colSafraProdTotalSacos;
    @FXML private TableColumn<SafraInfo, Double>  colSafraProdTotalKg;

    // Ações e filtros de Safras
    @FXML private Button           btnNovaSafra;
    @FXML private Button           btnLancarAtividade;
    @FXML private Button           btnRegistrarColheita;
    @FXML private Button           btnAvancarEtapa;
    @FXML private Button           btnRemoverSafra;
    @FXML private ComboBox<String> filtroStatusSafra;
    @FXML private TextField        filtroBuscaSafra;
    @FXML private Button           btnLimparFiltroSafra;

    // Tabela Talhões
    @FXML private TableView<Talhao> tabelaTalhoes;
    @FXML private TableColumn<Talhao, Integer> colTalhaoId;
    @FXML private TableColumn<Talhao, String>  colTalhaoNome;
    @FXML private TableColumn<Talhao, Double>  colTalhaoArea;
    @FXML private TableColumn<Talhao, Double>  colTalhaoAlqueires;
    @FXML private TextField                    filtroBuscaTalhao;
    @FXML private Button                       btnNovoTalhao;
    @FXML private Button                       btnEditarTalhao;
    @FXML private Button                       btnRemoverTalhao;
    @FXML private Label                        lblResumoTalhoes;

    // Painel de Detalhes
    @FXML private Label       lblDetalhesTitulo;
    @FXML private Label       lblCicloEtapa;
    @FXML private Label       lblCicloDatas;
    @FXML private ProgressBar progressCicloSafra;
    @FXML private Button      btnRemoverAtividade;
    @FXML private TableView<AtividadeSafraInfo> tabelaAtividades;
    @FXML private TableColumn<AtividadeSafraInfo, String> colAtvData;
    @FXML private TableColumn<AtividadeSafraInfo, String> colAtvDesc;
    @FXML private TableColumn<AtividadeSafraInfo, String> colAtvInsumo;
    @FXML private TableColumn<AtividadeSafraInfo, Double> colAtvQtd;
    @FXML private TableColumn<AtividadeSafraInfo, Double> colAtvCusto;

    // Resumo Financeiro
    @FXML private Label lblCustoTotalSafra;
    @FXML private Label lblReceitaTotalSafra;
    @FXML private Label lblEstoqueTotalSafra;
    @FXML private Label lblBalancoSafra;
    @FXML private Label lblIndicadoresSafra;

    @FXML private Button btnExportarCsv;
    @FXML private Button btnExportarPdf;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private VBox contentVBox;

    // DAOs & Serviços
    private final SafraDAO          safraDAO          = new SafraDAO();
    private final TalhaoDAO         talhaoDAO         = new TalhaoDAO();
    private final EstoqueDAO        estoqueDAO        = new EstoqueDAO();
    private final AtividadeSafraDAO atividadeSafraDAO = new AtividadeSafraDAO();
    private final FinanceiroDAO     financeiroDAO     = new FinanceiroDAO();
    private final ContaDAO          contaDAO          = new ContaDAO();
    private final OperacoesService  operacoesService  = new OperacoesService();

    private final ObservableList<SafraInfo>          dadosTabelaSafras     = FXCollections.observableArrayList();
    private final List<SafraInfo>                    listaMestraSafras     = new ArrayList<>();
    private final ObservableList<Talhao>             dadosTabelaTalhoes    = FXCollections.observableArrayList();
    private final List<Talhao>                       listaMestraTalhoes    = new ArrayList<>();
    private final ObservableList<AtividadeSafraInfo> dadosTabelaAtividades = FXCollections.observableArrayList();

    private final AtomicLong selectionRequestSeq = new AtomicLong(0);
    private boolean isUpdatingArea = false;

    private static class SafrasPageData {
        final List<SafraInfo> safras;
        final List<Talhao> talhoes;
        SafrasPageData(List<SafraInfo> safras, List<Talhao> talhoes) {
            this.safras = safras;
            this.talhoes = talhoes;
        }
    }

    private static class SafraDetalhesData {
        final List<AtividadeSafraInfo> atividades;
        final SafraResumoFinanceiro resumo;
        SafraDetalhesData(List<AtividadeSafraInfo> atividades, SafraResumoFinanceiro resumo) {
            this.atividades = atividades;
            this.resumo = resumo;
        }
    }

    @FXML
    public void initialize() {
        colSafraId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colSafraCultura.setCellValueFactory(new PropertyValueFactory<>("cultura"));
        colSafraAno.setCellValueFactory(new PropertyValueFactory<>("anoInicio"));
        colSafraTalhao.setCellValueFactory(new PropertyValueFactory<>("talhaoNome"));
        colSafraStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colSafraProd.setCellValueFactory(new PropertyValueFactory<>("producaoSacosPorHectare"));
        colSafraProdTotalSacos.setCellValueFactory(new PropertyValueFactory<>("producaoTotalSacos"));
        colSafraProdTotalKg.setCellValueFactory(new PropertyValueFactory<>("producaoTotalKg"));
        tabelaSafras.setItems(dadosTabelaSafras);
        tabelaSafras.setPlaceholder(new Label("Nenhuma safra encontrada.\nClique em '+ Nova Safra' para começar."));

        colSafraStatus.setCellFactory(c -> UiUtil.statusBadgeCell(
            SafraInfo::getStatus,
            s -> {
                if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(s.getStatus())) return "badge-ativo";
                if (AppConstants.STATUS_SAFRA_PLANEJADA.equalsIgnoreCase(s.getStatus())) return "badge-neutro";
                return "badge-atencao";
            }
        ));

        colSafraProd.setCellFactory(col -> decimalCell("", true));
        colSafraProdTotalSacos.setCellFactory(col -> decimalCell("sc", true));
        colSafraProdTotalKg.setCellFactory(col -> decimalCell("kg", true));

        colTalhaoId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colTalhaoNome.setCellValueFactory(new PropertyValueFactory<>("nome"));
        colTalhaoArea.setCellValueFactory(new PropertyValueFactory<>("areaHectares"));
        colTalhaoArea.setCellFactory(col -> decimalCell("ha", false));
        colTalhaoAlqueires.setCellValueFactory(
            cell -> new SimpleObjectProperty<>(cell.getValue().getAreaHectares() / AppConstants.FATOR_ALQUEIRE_HECTARE)
        );
        colTalhaoAlqueires.setCellFactory(col -> decimalCell("alq.", false));
        tabelaTalhoes.setItems(dadosTabelaTalhoes);
        tabelaTalhoes.setPlaceholder(new Label("Nenhum talhão cadastrado."));

        colAtvData.setCellValueFactory(new PropertyValueFactory<>("data"));
        colAtvData.setCellFactory(c -> UiUtil.dateCell());
        colAtvDesc.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        colAtvInsumo.setCellValueFactory(new PropertyValueFactory<>("insumoNome"));
        colAtvQtd.setCellValueFactory(new PropertyValueFactory<>("quantidade"));
        colAtvQtd.setCellFactory(col -> decimalCell("", true));
        colAtvCusto.setCellValueFactory(new PropertyValueFactory<>("custo"));
        colAtvCusto.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCurrency(item));
                    setAlignment(Pos.CENTER_RIGHT);
                }
            }
        });
        tabelaAtividades.setItems(dadosTabelaAtividades);
        tabelaAtividades.setPlaceholder(new Label("Nenhuma atividade lançada para esta safra."));

        filtroStatusSafra.setItems(FXCollections.observableArrayList("Em Andamento", "Colhidas", "Todas"));
        filtroStatusSafra.getSelectionModel().select("Em Andamento");
        filtroStatusSafra.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldV, newV) -> aplicarFiltroSafras()
        );
        if (filtroBuscaSafra != null) {
            filtroBuscaSafra.textProperty().addListener((obs, oldV, newV) -> aplicarFiltroSafras());
        }
        if (filtroBuscaTalhao != null) {
            filtroBuscaTalhao.textProperty().addListener((obs, oldV, newV) -> aplicarFiltroTalhoes());
        }

        // Menus de contexto e duplo clique
        ContextMenu ctxSafra = new ContextMenu();
        MenuItem itemAtv = new MenuItem("🌱  Lançar Atividade");
        itemAtv.setOnAction(e -> handleLancarAtividade());
        MenuItem itemColheita = new MenuItem("🌾  Registrar Colheita");
        itemColheita.setOnAction(e -> handleRegistrarColheita());
        MenuItem itemAvancar = new MenuItem("➡  Avançar Etapa");
        itemAvancar.setOnAction(e -> handleAvancarEtapa());
        MenuItem itemStatus = new MenuItem("🔄  Atualizar Status");
        itemStatus.setOnAction(e -> handleAtualizarStatus());
        MenuItem itemPdf = new MenuItem("📄  Exportar PDF");
        itemPdf.setOnAction(e -> handleExportarPdf());
        MenuItem itemRem = new MenuItem("🗑  Remover Safra");
        itemRem.setOnAction(e -> handleRemoverSafra());
        ctxSafra.getItems().addAll(
            itemAtv, itemColheita, itemAvancar, itemStatus, itemPdf,
            new SeparatorMenuItem(), itemRem
        );
        ctxSafra.setOnShowing(e -> {
            SafraInfo sel = tabelaSafras.getSelectionModel().getSelectedItem();
            boolean semSel = sel == null;
            boolean colhida = sel != null && AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(sel.getStatus());
            itemAtv.setDisable(semSel || colhida);
            itemColheita.setDisable(semSel || colhida);
            itemAvancar.setDisable(semSel || colhida);
            itemStatus.setDisable(semSel || colhida);
            itemPdf.setDisable(semSel);
            itemRem.setDisable(semSel);
        });
        tabelaSafras.setContextMenu(ctxSafra);
        UiUtil.installDoubleClick(tabelaSafras, sel -> {
            if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(sel.getStatus())) {
                handleExportarPdf();
            } else {
                handleLancarAtividade();
            }
        });

        ContextMenu ctxTalhao = new ContextMenu();
        MenuItem itemNovaSafraTalhao = new MenuItem("🌾  Nova safra neste talhão");
        itemNovaSafraTalhao.setOnAction(e -> {
            Talhao sel = tabelaTalhoes.getSelectionModel().getSelectedItem();
            if (sel != null) abrirDialogNovaSafra(sel);
        });
        MenuItem itemFiltrarTalhao = new MenuItem("🔍  Filtrar safras deste talhão");
        itemFiltrarTalhao.setOnAction(e -> {
            Talhao sel = tabelaTalhoes.getSelectionModel().getSelectedItem();
            if (sel != null) {
                filtroStatusSafra.getSelectionModel().select("Todas");
                filtroBuscaSafra.setText(sel.getNome());
            }
        });
        MenuItem itemEditarTalhao = new MenuItem("✏  Editar Talhão");
        itemEditarTalhao.setOnAction(e -> handleEditarTalhao());
        MenuItem itemRemoverTalhao = new MenuItem("🗑  Remover Talhão");
        itemRemoverTalhao.setOnAction(e -> handleRemoverTalhao());
        ctxTalhao.getItems().addAll(
            itemNovaSafraTalhao, itemFiltrarTalhao, new SeparatorMenuItem(),
            itemEditarTalhao, itemRemoverTalhao
        );
        ctxTalhao.setOnShowing(e -> {
            boolean semSel = tabelaTalhoes.getSelectionModel().getSelectedItem() == null;
            itemNovaSafraTalhao.setDisable(semSel);
            itemFiltrarTalhao.setDisable(semSel);
            itemEditarTalhao.setDisable(semSel);
            itemRemoverTalhao.setDisable(semSel);
        });
        tabelaTalhoes.setContextMenu(ctxTalhao);
        UiUtil.installDoubleClick(tabelaTalhoes, t -> handleEditarTalhao());

        ContextMenu ctxAtv = new ContextMenu();
        MenuItem itemRemAtv = new MenuItem("🗑  Remover Atividade");
        itemRemAtv.setOnAction(e -> handleRemoverAtividade());
        ctxAtv.getItems().add(itemRemAtv);
        ctxAtv.setOnShowing(e -> itemRemAtv.setDisable(tabelaAtividades.getSelectionModel().getSelectedItem() == null));
        tabelaAtividades.setContextMenu(ctxAtv);

        tabelaSafras.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldSelection, newSelection) -> {
                handleSafraSelectionChanged(newSelection);
                atualizarEstadoBotoes();
            }
        );
        tabelaTalhoes.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldV, newV) -> atualizarEstadoBotoes()
        );
        tabelaAtividades.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldV, newV) -> atualizarEstadoBotoes()
        );

        btnExportarCsv.setDisable(true);
        btnExportarPdf.setDisable(true);
        limparResumoFinanceiro();
        atualizarCicloSafra(null);
        atualizarEstadoBotoes();

        carregarDadosPagina(null, null);
    }

    private <T> TableCell<T, Double> decimalCell(String suffix, boolean hideZero) {
        return new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else if (hideZero && item == 0.0) {
                    setText("—");
                    setAlignment(Pos.CENTER_RIGHT);
                } else {
                    String formatted = NumberParser.formatDecimal(item);
                    setText(suffix != null && !suffix.isEmpty() ? formatted + " " + suffix : formatted);
                    setAlignment(Pos.CENTER_RIGHT);
                }
            }
        };
    }

    private void atualizarEstadoBotoes() {
        SafraInfo safra = tabelaSafras.getSelectionModel().getSelectedItem();
        boolean semSafra = safra == null;
        boolean colhida = safra != null && AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(safra.getStatus());

        btnLancarAtividade.setDisable(semSafra || colhida);
        btnRegistrarColheita.setDisable(semSafra || colhida);
        btnAvancarEtapa.setDisable(semSafra || colhida);
        btnRemoverSafra.setDisable(semSafra);

        btnRemoverAtividade.setDisable(tabelaAtividades.getSelectionModel().getSelectedItem() == null);

        boolean semTalhao = tabelaTalhoes.getSelectionModel().getSelectedItem() == null;
        btnEditarTalhao.setDisable(semTalhao);
        btnRemoverTalhao.setDisable(semTalhao);
    }

    private void showLoading(boolean isLoading) {
        loadingIndicator.setVisible(isLoading);
        loadingIndicator.setManaged(isLoading);
        contentVBox.setDisable(isLoading);
        contentVBox.setOpacity(isLoading ? 0.5 : 1.0);
    }

    private void carregarDadosPagina() {
        SafraInfo s = tabelaSafras.getSelectionModel().getSelectedItem();
        Talhao t = tabelaTalhoes.getSelectionModel().getSelectedItem();
        carregarDadosPagina(s != null ? s.getId() : null, t != null ? t.getId() : null);
    }

    private void carregarDadosPagina(Integer preserveSafraId, Integer preserveTalhaoId) {
        Task<SafrasPageData> carregarTask = new Task<>() {
            @Override
            protected SafrasPageData call() throws Exception {
                List<SafraInfo> safras = safraDAO.listSafrasComInfo();
                List<Talhao> talhoes = talhaoDAO.listTalhoes();
                return new SafrasPageData(safras, talhoes);
            }
        };

        carregarTask.setOnSucceeded(e -> {
            SafrasPageData data = carregarTask.getValue();
            listaMestraSafras.clear();
            listaMestraSafras.addAll(data.safras);
            listaMestraTalhoes.clear();
            listaMestraTalhoes.addAll(data.talhoes);

            aplicarFiltroSafras();
            aplicarFiltroTalhoes();
            atualizarKpisSuperiores();

            if (preserveSafraId != null) {
                for (SafraInfo item : dadosTabelaSafras) {
                    if (item.getId() == preserveSafraId) {
                        tabelaSafras.getSelectionModel().select(item);
                        break;
                    }
                }
            }
            if (preserveTalhaoId != null) {
                for (Talhao item : dadosTabelaTalhoes) {
                    if (item.getId() == preserveTalhaoId) {
                        tabelaTalhoes.getSelectionModel().select(item);
                        break;
                    }
                }
            }

            atualizarEstadoBotoes();
            MainViewController.refreshSidebarBadges();
            showLoading(false);
        });

        carregarTask.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar dados da tela de Safras.", carregarTask.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar os dados da página.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(carregarTask);
    }

    private void carregarDadosSafras()  { carregarDadosPagina(); }
    private void carregarDadosTalhoes() { carregarDadosPagina(); }

    private void aplicarFiltroSafras() {
        String filtro = filtroStatusSafra.getSelectionModel().getSelectedItem();
        if (filtro == null) filtro = "Em Andamento";

        List<SafraInfo> listaFiltrada;
        switch (filtro) {
            case "Colhidas":
                listaFiltrada = listaMestraSafras.stream()
                    .filter(s -> s.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA))
                    .collect(Collectors.toList());
                break;
            case "Em Andamento":
                listaFiltrada = listaMestraSafras.stream()
                    .filter(s -> !s.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA))
                    .collect(Collectors.toList());
                break;
            default:
                listaFiltrada = new ArrayList<>(listaMestraSafras);
                break;
        }
        String q = filtroBuscaSafra != null ? filtroBuscaSafra.getText().toLowerCase().trim() : "";
        if (!q.isEmpty()) {
            listaFiltrada = listaFiltrada.stream()
                .filter(s -> s.getCultura().toLowerCase().contains(q)
                    || s.getAnoInicio().toLowerCase().contains(q)
                    || s.getTalhaoNome().toLowerCase().contains(q))
                .collect(Collectors.toList());
        }
        dadosTabelaSafras.setAll(listaFiltrada);
    }

    private void aplicarFiltroTalhoes() {
        String q = filtroBuscaTalhao != null ? filtroBuscaTalhao.getText().toLowerCase().trim() : "";
        List<Talhao> filtrados = q.isEmpty()
            ? new ArrayList<>(listaMestraTalhoes)
            : listaMestraTalhoes.stream()
                .filter(t -> t.getNome().toLowerCase().contains(q))
                .collect(Collectors.toList());
        dadosTabelaTalhoes.setAll(filtrados);
        atualizarResumoTalhoes();
    }

    private void atualizarResumoTalhoes() {
        double somaHa = dadosTabelaTalhoes.stream().mapToDouble(Talhao::getAreaHectares).sum();
        double somaAlq = somaHa / AppConstants.FATOR_ALQUEIRE_HECTARE;
        lblResumoTalhoes.setText(String.format(
            "%d %s • %s ha (%s alq.)",
            dadosTabelaTalhoes.size(),
            dadosTabelaTalhoes.size() == 1 ? "talhão" : "talhões",
            NumberParser.formatDecimal(somaHa),
            NumberParser.formatDecimal(somaAlq)
        ));
    }

    private void atualizarKpisSuperiores() {
        long ativas = listaMestraSafras.stream()
            .filter(s -> !AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(s.getStatus()))
            .count();
        long colhidas = listaMestraSafras.size() - ativas;
        double areaTotal = listaMestraTalhoes.stream()
            .mapToDouble(Talhao::getAreaHectares)
            .sum();
        double producaoTotalSacos = listaMestraSafras.stream()
            .mapToDouble(SafraInfo::getProducaoTotalSacos)
            .sum();

        lblKpiSafrasAtivas.setText(String.valueOf(ativas));
        lblKpiSafrasColhidas.setText(String.valueOf(colhidas));
        lblKpiAreaTalhoes.setText(NumberParser.formatDecimal(areaTotal) + " ha");
        lblKpiProducaoTotal.setText(NumberParser.formatDecimal(producaoTotalSacos) + " sc");
    }

    private void atualizarCicloSafra(SafraInfo safra) {
        if (safra == null) {
            lblCicloEtapa.setText("Etapa do Ciclo: —");
            lblCicloDatas.setText("");
            progressCicloSafra.setProgress(0.0);
            return;
        }
        String status = safra.getStatus() != null ? safra.getStatus() : "";
        double progresso;
        if (AppConstants.STATUS_SAFRA_PLANEJADA.equalsIgnoreCase(status)) {
            progresso = 0.16;
        } else if ("Em Preparo".equalsIgnoreCase(status)) {
            progresso = 0.34;
        } else if ("Plantio".equalsIgnoreCase(status) || AppConstants.STATUS_SAFRA_PLANTADA.equalsIgnoreCase(status)) {
            progresso = 0.52;
        } else if ("Crescimento".equalsIgnoreCase(status)) {
            progresso = 0.70;
        } else if ("Aplicação Defensivos".equalsIgnoreCase(status) || "Colheita".equalsIgnoreCase(status)) {
            progresso = 0.86;
        } else if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(status)) {
            progresso = 1.0;
        } else {
            progresso = 0.50;
        }
        lblCicloEtapa.setText("Etapa Atual: " + status);
        progressCicloSafra.setProgress(progresso);

        StringBuilder datas = new StringBuilder();
        if (safra.getDataModificacao() != null && !safra.getDataModificacao().isBlank()) {
            datas.append("Atualizado em ").append(DateTimeUtil.formatBrDate(safra.getDataModificacao()));
        }
        if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(status)
                && safra.getDataColheitaEfetiva() != null
                && !safra.getDataColheitaEfetiva().isBlank()) {
            if (datas.length() > 0) datas.append("  •  ");
            datas.append("Colhida em ").append(DateTimeUtil.formatBrDate(safra.getDataColheitaEfetiva()));
        }
        lblCicloDatas.setText(datas.toString());
    }

    @FXML
    private void handleLimparFiltroSafra() {
        filtroStatusSafra.getSelectionModel().select("Em Andamento");
        if (filtroBuscaSafra != null) {
            filtroBuscaSafra.clear();
        }
        aplicarFiltroSafras();
    }

    private void handleSafraSelectionChanged(SafraInfo safra) {
        final long reqId = selectionRequestSeq.incrementAndGet();
        atualizarCicloSafra(safra);
        if (safra == null) {
            lblDetalhesTitulo.setText("Detalhes da Safra: (Selecione uma safra acima)");
            btnExportarCsv.setDisable(true);
            btnExportarPdf.setDisable(true);
            dadosTabelaAtividades.clear();
            limparResumoFinanceiro();
            return;
        }

        boolean isColhida = AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(safra.getStatus());
        btnExportarCsv.setDisable(!isColhida);
        btnExportarPdf.setDisable(false);
        lblDetalhesTitulo.setText("Detalhes da Safra: " + safra.getCultura()
            + " (" + safra.getAnoInicio() + " — " + safra.getTalhaoNome() + ")");

        Task<SafraDetalhesData> task = new Task<>() {
            @Override
            protected SafraDetalhesData call() throws Exception {
                List<AtividadeSafra> atividades = atividadeSafraDAO.listAtividadesPorSafra(safra.getId());
                Map<Integer, String> mapaInsumos = new HashMap<>();
                for (EstoqueItem item : estoqueDAO.listEstoque()) {
                    mapaInsumos.put(item.getId(), item.getItemNome());
                }

                List<AtividadeSafraInfo> atividadesInfo = new ArrayList<>();
                for (AtividadeSafra atv : atividades) {
                    String nomeInsumo = "N/A (Custo Manual)";
                    if (atv.getItemConsumidoId() != null && atv.getItemConsumidoId() > 0) {
                        nomeInsumo = mapaInsumos.getOrDefault(
                            atv.getItemConsumidoId(),
                            "Insumo Removido (ID: " + atv.getItemConsumidoId() + ")");
                    }
                    atividadesInfo.add(new AtividadeSafraInfo(atv, nomeInsumo));
                }

                SafraResumoFinanceiro resumo = operacoesService.calcularResumoSafra(safra);
                return new SafraDetalhesData(atividadesInfo, resumo);
            }
        };

        task.setOnSucceeded(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            SafraDetalhesData data = task.getValue();
            dadosTabelaAtividades.setAll(data.atividades);

            SafraResumoFinanceiro r = data.resumo;
            lblCustoTotalSafra.setText(NumberParser.formatCurrency(r.getCustoTotal()));

            if (isColhida) {
                lblReceitaTotalSafra.setText(NumberParser.formatCurrency(r.getReceitaVendas()));
                lblEstoqueTotalSafra.setText(NumberParser.formatCurrency(r.getValorEmEstoque()));
                lblBalancoSafra.setText(NumberParser.formatCurrency(r.getLucro()));
                lblBalancoSafra.getStyleClass().removeAll("positivo-text", "negativo-text");
                lblBalancoSafra.getStyleClass().add(r.getLucro() >= 0 ? "positivo-text" : "negativo-text");
                lblIndicadoresSafra.setText(
                    "Custo/ha: " + NumberParser.formatCurrency(r.getCustoPorHectare())
                    + "  |  Ponto de equilíbrio: "
                    + (r.getPontoEquilibrioSaca() > 0
                        ? NumberParser.formatCurrency(r.getPontoEquilibrioSaca()) + "/sc" : "N/A"));
            } else {
                limparResumoFinanceiro(r.getCustoTotal(), r.getCustoPorHectare());
            }
            atualizarEstadoBotoes();
        });

        task.setOnFailed(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            LOG.log(Level.SEVERE, "Erro ao carregar detalhes da safra.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar os detalhes da safra.");
        });

        AppExecutor.submit(task);
    }

    private void limparResumoFinanceiro() {
        limparResumoFinanceiro(0.0, 0.0);
    }

    private void limparResumoFinanceiro(double custoTotal, double custoPorHa) {
        lblCustoTotalSafra.setText(NumberParser.formatCurrency(custoTotal));
        lblReceitaTotalSafra.setText("N/A");
        lblEstoqueTotalSafra.setText("N/A");
        lblBalancoSafra.setText("N/A");
        lblBalancoSafra.getStyleClass().removeAll("positivo-text", "negativo-text");
        if (lblIndicadoresSafra != null) {
            lblIndicadoresSafra.setText(custoPorHa > 0
                ? "Custo/ha: " + NumberParser.formatCurrency(custoPorHa) + "  |  Ponto de equilíbrio: aguarda colheita"
                : "Custo/ha: N/A  |  Ponto de equilíbrio: N/A");
        }
    }

    @FXML
    private void handleNovoTalhao() {
        abrirDialogTalhao(null);
    }

    @FXML
    private void handleEditarTalhao() {
        Talhao talhaoSelecionado = tabelaTalhoes.getSelectionModel().getSelectedItem();
        if (talhaoSelecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione um talhão na tabela para editar.");
            return;
        }
        abrirDialogTalhao(talhaoSelecionado);
    }

    private void abrirDialogTalhao(Talhao existente) {
        boolean edicao = existente != null;
        Dialog<Talhao> dialog = new Dialog<>();
        dialog.setTitle(edicao ? "Editar Talhão" : "Adicionar Novo Talhão");
        dialog.setHeaderText(edicao
            ? "Atualize os dados do talhão \"" + existente.getNome() + "\"."
            : "Preencha os dados do talhão.");

        ButtonType salvarButtonType = new ButtonType(edicao ? "Salvar" : "Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(salvarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField = new TextField();
        nomeField.setPromptText("Ex: Talhão Sede");
        TextField hectaresField = new TextField();
        hectaresField.setPromptText("Ex: 100.0");
        TextField alqueiresField = new TextField();
        alqueiresField.setPromptText("Ex: 41.32");

        grid.add(new Label("Nome:"), 0, 0);               grid.add(nomeField, 1, 0);
        grid.add(new Label("Área (Hectares):"), 0, 1);    grid.add(hectaresField, 1, 1);
        grid.add(new Label("Área (Alqueires):"), 0, 2);   grid.add(alqueiresField, 1, 2);

        hectaresField.textProperty().addListener((obs, oldV, newV) -> {
            if (isUpdatingArea) return;
            isUpdatingArea = true;
            try {
                double hectares = NumberParser.parseMoney(newV);
                alqueiresField.setText(formatDouble(hectares / AppConstants.FATOR_ALQUEIRE_HECTARE));
            } catch (NumberFormatException e) {
                alqueiresField.clear();
            }
            isUpdatingArea = false;
        });

        alqueiresField.textProperty().addListener((obs, oldV, newV) -> {
            if (isUpdatingArea) return;
            isUpdatingArea = true;
            try {
                double alqueires = NumberParser.parseMoney(newV);
                hectaresField.setText(formatDouble(alqueires * AppConstants.FATOR_ALQUEIRE_HECTARE));
            } catch (NumberFormatException e) {
                hectaresField.clear();
            }
            isUpdatingArea = false;
        });

        if (edicao) {
            nomeField.setText(existente.getNome());
            hectaresField.setText(formatDouble(existente.getAreaHectares()));
        }

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == salvarButtonType) {
                try {
                    String nome = nomeField.getText().trim();
                    double area = NumberParser.parseMoney(hectaresField.getText());
                    if (nome.isEmpty() || area <= 0) {
                        AlertUtil.showError("Erro de Validação", "Nome ou área inválidos (área deve ser > 0).");
                        return null;
                    }
                    return edicao ? new Talhao(existente.getId(), nome, area) : new Talhao(nome, area);
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor de área inválido.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(talhao -> {
            try {
                if (edicao) {
                    talhaoDAO.updateTalhao(talhao);
                    carregarDadosPagina(null, talhao.getId());
                    AlertUtil.showSuccessToast("Talhão atualizado com sucesso.");
                } else {
                    talhaoDAO.addTalhao(talhao);
                    carregarDadosTalhoes();
                    AlertUtil.showSuccessToast("Talhão adicionado com sucesso.");
                }
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao salvar talhão.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível salvar o talhão: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleNovaSafra() {
        abrirDialogNovaSafra(null);
    }

    private void abrirDialogNovaSafra(Talhao talhaoPreSelecionado) {
        List<Talhao> talhoes;
        try {
            talhoes = talhaoDAO.listTalhoes();
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao listar talhões.", e);
            AlertUtil.showError("Erro", "Não foi possível carregar a lista de talhões para o formulário.");
            return;
        }

        if (talhoes.isEmpty()) {
            AlertUtil.showError("Ação Necessária", "Você precisa cadastrar um Talhão antes de adicionar uma Safra.");
            return;
        }

        Dialog<Safra> dialog = new Dialog<>();
        dialog.setTitle("Adicionar Nova Safra");
        dialog.setHeaderText("Preencha os dados da nova safra. Campos com * são obrigatórios.");
        dialog.setResizable(true);

        ButtonType adicionarButtonType = new ButtonType("Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(adicionarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField culturaField = new TextField();
        culturaField.setPromptText("Ex: Soja");

        String anoSugerido = LocalDate.now().getYear() + "/1";
        TextField anoField = new TextField(anoSugerido);
        anoField.setPromptText("Ex: 2025/1");

        ComboBox<Talhao> talhaoCombo = new ComboBox<>(FXCollections.observableArrayList(talhoes));
        if (talhaoPreSelecionado != null) {
            talhoes.stream()
                .filter(t -> t.getId() == talhaoPreSelecionado.getId())
                .findFirst()
                .ifPresent(t -> talhaoCombo.getSelectionModel().select(t));
        }

        List<String> statusIniciais = AppConstants.ETAPAS_SAFRA.stream()
            .filter(s -> !AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(s))
            .collect(Collectors.toList());
        ComboBox<String> statusCombo = new ComboBox<>(FXCollections.observableArrayList(statusIniciais));
        statusCombo.getSelectionModel().selectFirst();

        talhaoCombo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Talhao item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? "" : item.getNome());
            }
        });
        talhaoCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Talhao item, boolean empty) {
                super.updateItem(item, empty);
                setText(item == null || empty ? "" : item.getNome());
            }
        });

        grid.add(new Label("Cultura: *"), 0, 0);             grid.add(culturaField, 1, 0);
        grid.add(new Label("Safra (ex: 2025/1): *"), 0, 1);  grid.add(anoField, 1, 1);
        grid.add(new Label("Talhão: *"), 0, 2);              grid.add(talhaoCombo, 1, 2);
        grid.add(new Label("Status Inicial:"), 0, 3);        grid.add(statusCombo, 1, 3);

        ScrollPane scrollPane = new ScrollPane(grid);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        scrollPane.setPrefHeight(250);

        dialog.getDialogPane().setContent(scrollPane);
        AlertUtil.setDialogIcon(dialog);

        Node adicionarButtonNode = dialog.getDialogPane().lookupButton(adicionarButtonType);
        adicionarButtonNode.setDisable(true);
        Runnable validador = () -> {
            boolean culturaOk = !culturaField.getText().trim().isEmpty();
            boolean anoOk = !anoField.getText().trim().isEmpty();
            boolean talhaoOk = talhaoCombo.getSelectionModel().getSelectedItem() != null;
            adicionarButtonNode.setDisable(!culturaOk || !anoOk || !talhaoOk);
        };
        culturaField.textProperty().addListener((obs, o, n) -> validador.run());
        anoField.textProperty().addListener((obs, o, n) -> validador.run());
        talhaoCombo.valueProperty().addListener((obs, o, n) -> validador.run());
        validador.run();

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == adicionarButtonType) {
                String cultura = NumberParser.capitalizeFirst(culturaField.getText());
                String ano = anoField.getText().trim();
                Talhao talhaoSel = talhaoCombo.getSelectionModel().getSelectedItem();
                String status = statusCombo.getSelectionModel().getSelectedItem();

                if (cultura.isEmpty() || ano.isEmpty() || talhaoSel == null || status == null) {
                    AlertUtil.showError("Erro de Validação", "Cultura, Safra e Talhão são obrigatórios.");
                    return null;
                }
                return new Safra(cultura, ano, talhaoSel.getId(), status);
            }
            return null;
        });

        dialog.showAndWait().ifPresent(safra -> {
            try {
                safraDAO.addSafra(safra);
                carregarDadosSafras();
                AlertUtil.showSuccessToast("Safra adicionada com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar safra.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível adicionar a safra: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleLancarAtividade() {
        SafraInfo safraSelecionada = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safraSelecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione uma safra para lançar uma atividade.");
            return;
        }
        if (safraSelecionada.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA)) {
            AlertUtil.showInfo("Ação Inválida", "Não é possível lançar atividades para uma safra que já foi colhida.");
            return;
        }

        List<EstoqueItem> itensEstoque;
        try {
            itensEstoque = estoqueDAO.listEstoque();
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao listar estoque.", e);
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar a lista de itens do estoque.");
            return;
        }

        Dialog<AtividadeSafra> dialog = new Dialog<>();
        dialog.setTitle("Lançar Atividade/Custo na Safra");
        dialog.setHeaderText("Safra: " + safraSelecionada.getCultura() + " (" + safraSelecionada.getAnoInicio() + ")");

        ButtonType lancarButtonType = new ButtonType("Lançar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(lancarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        DatePicker dataField = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataField);
        TextField descField = new TextField();
        descField.setPromptText("Ex: Adubação de cobertura / Mão de obra");
        CheckBox isManualCheck = new CheckBox("Lançar custo manual (sem item de estoque)");
        Label custoManualLabel = new Label("Custo Manual (R$):");
        TextField custoManualField = new TextField();
        custoManualField.setPromptText("Ex: 150.00");

        ComboBox<EstoqueItem> itemCombo = new ComboBox<>(FXCollections.observableArrayList(itensEstoque));
        TextField qtdField = new TextField("1.0");
        Label custoCalculadoLabel = new Label("Custo (R$): ---");

        Button maxButton = new Button("MAX");
        maxButton.setOnAction(e -> {
            EstoqueItem itemSelecionado = itemCombo.getSelectionModel().getSelectedItem();
            if (itemSelecionado != null) {
                qtdField.setText(String.format(Locale.US, "%.2f", itemSelecionado.getQuantidade()));
            }
        });
        maxButton.disableProperty().bind(itemCombo.getSelectionModel().selectedItemProperty().isNull());
        HBox qtdBox = new HBox(5, qtdField, maxButton);
        qtdBox.setAlignment(Pos.CENTER_LEFT);

        itemCombo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(EstoqueItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? "" : item.getItemNome() + " (Disp: " + item.getQuantidade() + " " + item.getUnidade() + ")");
            }
        });
        itemCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(EstoqueItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(item == null || empty ? "Selecione um Insumo" : item.getItemNome());
            }
        });

        if (itensEstoque.isEmpty()) {
            isManualCheck.setSelected(true);
            isManualCheck.setDisable(true);
        }

        itemCombo.valueProperty().addListener((obs, oldV, newV) ->
            atualizarCustoAtividade(newV, qtdField.getText(), custoCalculadoLabel));
        qtdField.textProperty().addListener((obs, oldV, newV) ->
            atualizarCustoAtividade(itemCombo.getSelectionModel().getSelectedItem(), newV, custoCalculadoLabel));

        Runnable updateVis = () -> {
            boolean isSelected = isManualCheck.isSelected();
            custoManualLabel.setVisible(isSelected);
            custoManualField.setVisible(isSelected);
            custoManualLabel.setManaged(isSelected);
            custoManualField.setManaged(isSelected);
            itemCombo.setDisable(isSelected);
            qtdBox.setDisable(isSelected);
            custoCalculadoLabel.setVisible(!isSelected);
            custoCalculadoLabel.setManaged(!isSelected);
        };
        updateVis.run();
        isManualCheck.selectedProperty().addListener((obs, o, n) -> updateVis.run());

        grid.add(new Label("Data:"), 0, 0);               grid.add(dataField, 1, 0);
        grid.add(new Label("Descrição:"), 0, 1);          grid.add(descField, 1, 1);
        grid.add(isManualCheck, 0, 2, 2, 1);
        grid.add(new Label("Insumo (do Estoque):"), 0, 3); grid.add(itemCombo, 1, 3);
        grid.add(new Label("Quantidade Usada:"), 0, 4);   grid.add(qtdBox, 1, 4);
        grid.add(custoCalculadoLabel, 1, 5);
        grid.add(custoManualLabel, 0, 6);                 grid.add(custoManualField, 1, 6);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == lancarButtonType) {
                try {
                    LocalDate data = dataField.getValue();
                    String desc = descField.getText().trim();
                    if (data == null || desc.isEmpty()) {
                        AlertUtil.showError("Erro de Validação", "Data e Descrição são obrigatórios.");
                        return null;
                    }

                    if (isManualCheck.isSelected()) {
                        double custoManual = NumberParser.parseMoney(custoManualField.getText());
                        if (custoManual <= 0) {
                            AlertUtil.showError("Erro de Validação", "O custo manual deve ser positivo.");
                            return null;
                        }
                        return new AtividadeSafra(
                            safraSelecionada.getId(), desc, data.toString(), null, 0, custoManual);
                    } else {
                        EstoqueItem item = itemCombo.getSelectionModel().getSelectedItem();
                        double qtd = NumberParser.parseMoney(qtdField.getText());
                        if (item == null) {
                            AlertUtil.showError("Erro de Validação", "Um insumo deve ser selecionado.");
                            return null;
                        }
                        if (qtd <= 0) {
                            AlertUtil.showError("Erro de Validação", "A quantidade deve ser positiva.");
                            return null;
                        }
                        if (qtd > item.getQuantidade()) {
                            AlertUtil.showError("Estoque Insuficiente",
                                "Disponível: " + item.getQuantidade() + ". Solicitado: " + qtd);
                            return null;
                        }
                        double custoTotal = qtd * item.getValorUnitario();
                        return new AtividadeSafra(
                            safraSelecionada.getId(), desc, data.toString(), item.getId(), qtd, custoTotal);
                    }
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Quantidade ou Custo inválido.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(atividade -> {
            try {
                operacoesService.lancarAtividadeSafra(safraSelecionada, atividade);
                String msg = (atividade.getItemConsumidoId() != null && atividade.getItemConsumidoId() > 0)
                    ? "Atividade lançada e estoque consumido."
                    : "Custo manual lançado na safra e financeiro.";
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast(msg);

                if (safraSelecionada.equals(tabelaSafras.getSelectionModel().getSelectedItem())) {
                    handleSafraSelectionChanged(safraSelecionada);
                }
            } catch (IllegalStateException e) {
                AlertUtil.showError("Erro de Estoque", e.getMessage());
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao lançar atividade.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível salvar a atividade: " + e.getMessage());
            }
        });
    }

    private static class ColheitaData {
        final double producaoSacos;
        final double valorPorSaco;
        final LocalDate dataColheita;
        ColheitaData(double producaoSacos, double valorPorSaco, LocalDate dataColheita) {
            this.producaoSacos = producaoSacos;
            this.valorPorSaco = valorPorSaco;
            this.dataColheita = dataColheita;
        }
    }

    @FXML
    private void handleRegistrarColheita() {
        SafraInfo safraSelecionada = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safraSelecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione uma safra na tabela para registrar a colheita.");
            return;
        }
        if (safraSelecionada.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA)) {
            AlertUtil.showInfo("Ação Inválida", "Esta safra já foi colhida e a produção já foi registrada.");
            return;
        }

        Dialog<ColheitaData> dialog = new Dialog<>();
        dialog.setTitle("Registrar Colheita");
        dialog.setHeaderText("Insira a produtividade para: " + safraSelecionada.getCultura()
            + " (" + safraSelecionada.getTalhaoNome() + ")");

        ButtonType registrarButtonType = new ButtonType("Registrar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(registrarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        double area = safraSelecionada.getAreaHectares();
        double prodAtualTotalSacos = safraSelecionada.getProducaoTotalSacos();

        Label areaLabel = new Label(String.format(Locale.US, "%.2f ha", area));
        Label scHaLabel = new Label("---");
        Label totalKgLabel = new Label("---");
        Label valorTotalColheitaLabel = new Label("---");

        DatePicker dataColheitaPicker = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataColheitaPicker);
        TextField totalSacosField = new TextField(String.format(Locale.US, "%.2f", prodAtualTotalSacos));
        TextField valorSacoField = new TextField("0.00");

        grid.add(new Label("Área do Talhão:"), 0, 0);          grid.add(areaLabel, 1, 0);
        grid.add(new Label("Data da Colheita:"), 0, 1);        grid.add(dataColheitaPicker, 1, 1);
        grid.add(new Label("Total (sacos):"), 0, 2);           grid.add(totalSacosField, 1, 2);
        grid.add(new Label("Produção (sc/ha):"), 0, 3);        grid.add(scHaLabel, 1, 3);
        grid.add(new Label("Total (kg):"), 0, 4);              grid.add(totalKgLabel, 1, 4);
        grid.add(new Label("Valor Referência (R$/saco):"), 0, 5); grid.add(valorSacoField, 1, 5);
        grid.add(new Label("Valor Estimado (R$):"), 0, 6);     grid.add(valorTotalColheitaLabel, 1, 6);

        ChangeListener<String> listener = (obs, oldV, newV) ->
            atualizarCalculosDialogColheita(
                totalSacosField.getText(), valorSacoField.getText(), area,
                scHaLabel, totalKgLabel, valorTotalColheitaLabel);
        totalSacosField.textProperty().addListener(listener);
        valorSacoField.textProperty().addListener(listener);
        atualizarCalculosDialogColheita(
            totalSacosField.getText(), valorSacoField.getText(), area,
            scHaLabel, totalKgLabel, valorTotalColheitaLabel);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == registrarButtonType) {
                try {
                    double totalSacos = NumberParser.parseMoney(totalSacosField.getText());
                    double valorSaco = NumberParser.parseMoneyOrZero(valorSacoField.getText());
                    LocalDate dataColheita = dataColheitaPicker.getValue();
                    if (totalSacos <= 0 || valorSaco < 0 || dataColheita == null) {
                        AlertUtil.showError("Valor Inválido",
                            "A produção total deve ser maior que zero, a data é obrigatória e o valor não pode ser negativo.");
                        return null;
                    }
                    return new ColheitaData(totalSacos, valorSaco, dataColheita);
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valores de produção ou R$ inválidos.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(colheitaData -> {
            try {
                String nomeItem = operacoesService.registrarColheita(
                    safraSelecionada, colheitaData.producaoSacos,
                    colheitaData.valorPorSaco, colheitaData.dataColheita);
                carregarDadosSafras();
                AlertUtil.showSuccessToast("Colheita registrada ("
                    + String.format(Locale.US, "%.0f sc de %s", colheitaData.producaoSacos, nomeItem) + ").");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao registrar colheita.", e);
                AlertUtil.showError("Erro de Banco de Dados",
                    "Não foi possível registrar a colheita ou atualizar o estoque: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleExportarCsv() {
        SafraInfo safra = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safra == null || !safra.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA)) {
            AlertUtil.showError("Ação Inválida", "Selecione uma safra 'Colhida' para exportar.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Salvar Relatório CSV");
        fileChooser.setInitialFileName("Relatorio_Safra_" + safra.getId() + "_" + safra.getCultura().replace(" ", "_") + ".csv");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));

        File file = fileChooser.showSaveDialog(tabelaSafras.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter writer = new PrintWriter(file, "UTF-8")) {
            writer.write("\uFEFF");
            StringBuilder sb = new StringBuilder();
            sb.append("Relatório da Safra: ").append(safra.getCultura()).append(" (").append(safra.getAnoInicio()).append(")\n");
            sb.append("Talhão: ").append(safra.getTalhaoNome()).append(" (").append(safra.getAreaHectares()).append(" ha)\n");
            sb.append("Status: ").append(safra.getStatus()).append("\n\n");
            sb.append("Tipo;Data;Descricao;Insumo/Produto;Quantidade;Unidade;Valor Total (R$)\n");

            List<AtividadeSafra> atividades = atividadeSafraDAO.listAtividadesPorSafra(safra.getId());
            for (AtividadeSafra atv : atividades) {
                String nomeInsumo = "N/A (Custo Manual)";
                String unidade = "";
                if (atv.getItemConsumidoId() != null && atv.getItemConsumidoId() > 0) {
                    EstoqueItem item = estoqueDAO.getItemById(atv.getItemConsumidoId());
                    if (item != null) {
                        nomeInsumo = item.getItemNome();
                        unidade = item.getUnidade();
                    }
                }
                sb.append(String.format(Locale.US, "Custo;%s;\"%s\";\"%s\";%.2f;%s;%.2f\n",
                    atv.getData(),
                    atv.getDescricao().replace("\"", "\"\""),
                    nomeInsumo.replace("\"", "\"\""),
                    atv.getQuantidadeConsumida(),
                    unidade,
                    -atv.getCustoTotalAtividade()
                ));
            }

            String legacyItem = safra.getCultura() + " (Colheita " + safra.getAnoInicio() + ")";
            String legacyPrefix = "Venda de " + legacyItem;

            for (Transacao venda : financeiroDAO.listVendasAVistaPorSafra(safra.getId(), legacyPrefix)) {
                sb.append(String.format(Locale.US, "Receita (Venda à Vista);%s;\"%s\";\"%s\";N/A;N/A;%.2f\n",
                    venda.getData(),
                    venda.getDescricao().replace("\"", "\"\""),
                    legacyItem.replace("\"", "\"\""),
                    venda.getValor()
                ));
            }

            for (Conta conta : contaDAO.listVendasAPrazoPorSafra(safra.getId(), legacyPrefix)) {
                sb.append(String.format(Locale.US, "Receita (Venda a Prazo);%s;\"%s\";\"%s\";N/A;N/A;%.2f\n",
                    conta.getDataVencimento(),
                    (conta.getDescricao() + " (Status: " + conta.getStatus() + ")").replace("\"", "\"\""),
                    legacyItem.replace("\"", "\"\""),
                    conta.getValor()
                ));
            }

            SafraResumoFinanceiro resumo = operacoesService.calcularResumoSafra(safra);
            sb.append("\n\n--- Resumo Financeiro ---\n");
            sb.append(String.format(Locale.US, "Total Receitas (Vendas);%.2f\n", resumo.getReceitaVendas()));
            sb.append(String.format(Locale.US, "Valor em Estoque;%.2f\n", resumo.getValorEmEstoque()));
            sb.append(String.format(Locale.US, "Receita Bruta Total (Vendas + Estoque);%.2f\n",
                resumo.getReceitaVendas() + resumo.getValorEmEstoque()));
            sb.append(String.format(Locale.US, "Total Custos (Insumos);%.2f\n", -resumo.getCustoTotal()));
            sb.append(String.format(Locale.US, "Custo por Hectare;%.2f\n", resumo.getCustoPorHectare()));
            sb.append(String.format(Locale.US, "Ponto de Equilibrio (R$/saco);%.2f\n", resumo.getPontoEquilibrioSaca()));
            sb.append(String.format(Locale.US, "Balanço/Lucro Final;%.2f\n", resumo.getLucro()));

            writer.write(sb.toString());
            AlertUtil.showSuccessToast("CSV da safra exportado: " + file.getName());
        } catch (IOException | SQLException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV da safra.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }

    @FXML
    private void handleExportarPdf() {
        SafraInfo safra = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safra == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma safra para gerar o PDF.");
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Relatório da Safra em PDF");
        fc.setInitialFileName("Relatorio_Safra_" + safra.getId() + "_" + safra.getCultura().replace(" ", "_") + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos PDF (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(tabelaSafras.getScene().getWindow());
        if (file == null) return;

        try {
            List<AtividadeSafra> atividades = atividadeSafraDAO.listAtividadesPorSafra(safra.getId());
            Map<Integer, String> nomesInsumos = new HashMap<>();
            for (EstoqueItem item : estoqueDAO.listEstoque()) {
                nomesInsumos.put(item.getId(), item.getItemNome());
            }
            SafraResumoFinanceiro resumo = operacoesService.calcularResumoSafra(safra);
            PdfReportService.gerarRelatorioSafraPdf(safra, atividades, nomesInsumos, resumo, file);
            AlertUtil.showSuccessToast("PDF da safra gerado: " + file.getName());
        } catch (IOException | SQLException e) {
            LOG.log(Level.WARNING, "Erro ao gerar PDF da safra.", e);
            AlertUtil.showError("Erro ao Exportar PDF", "Não foi possível gerar o PDF: " + e.getMessage());
        }
    }

    @FXML
    private void handleAvancarEtapa() {
        SafraInfo safra = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safra == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione uma safra para avançar de etapa.");
            return;
        }
        if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(safra.getStatus())) {
            AlertUtil.showInfo("Ciclo Concluído", "Esta safra já foi colhida.");
            return;
        }

        List<String> etapas = AppConstants.ETAPAS_SAFRA;
        String atual = safra.getStatus() != null ? safra.getStatus() : "";
        if (AppConstants.STATUS_SAFRA_PLANTADA.equalsIgnoreCase(atual)) {
            atual = "Plantio";
        }
        int idx = -1;
        for (int i = 0; i < etapas.size(); i++) {
            if (etapas.get(i).equalsIgnoreCase(atual)) {
                idx = i;
                break;
            }
        }
        String proximaEtapa = (idx >= 0 && idx + 1 < etapas.size())
            ? etapas.get(idx + 1)
            : AppConstants.STATUS_SAFRA_COLHIDA;

        if (AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(proximaEtapa)) {
            handleRegistrarColheita();
            return;
        }

        try {
            safraDAO.updateStatusSafra(safra.getId(), proximaEtapa);
            carregarDadosSafras();
            AlertUtil.showSuccessToast("Etapa avançada para '" + proximaEtapa + "'.");
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao avançar etapa da safra.", e);
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível avançar a etapa: " + e.getMessage());
        }
    }

    @FXML
    private void handleRemoverAtividade() {
        AtividadeSafraInfo atv = tabelaAtividades.getSelectionModel().getSelectedItem();
        if (atv == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma atividade na tabela para remover.");
            return;
        }

        String detalhesEstorno = atv.isComInsumo()
            ? "\n\nO insumo consumido (" + atv.getInsumoNome() + ") será estornado ao estoque."
            : "\n\nObs.: lançamentos manuais feitos no Financeiro não são removidos automaticamente.";

        boolean confirmado = AlertUtil.showConfirmation(
            "Confirmar Remoção de Atividade",
            "Deseja remover a atividade \"" + atv.getDescricao() + "\"?" + detalhesEstorno
        );
        if (!confirmado) return;

        try {
            operacoesService.removerAtividadeSafra(atv.getId());
            carregarDadosSafras();
            AlertUtil.showSuccessToast("Atividade removida" + (atv.isComInsumo() ? " e insumo estornado ao estoque." : "."));
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao remover atividade da safra.", e);
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover a atividade: " + e.getMessage());
        }
    }

    @FXML
    private void handleAtualizarStatus() {
        SafraInfo safraSelecionada = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safraSelecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione uma safra para atualizar o status.");
            return;
        }
        if (safraSelecionada.getStatus().equalsIgnoreCase(AppConstants.STATUS_SAFRA_COLHIDA)) {
            AlertUtil.showInfo("Ação Inválida", "Esta safra já foi colhida e não pode ter seu status alterado.");
            return;
        }

        List<String> statusOpcoes = AppConstants.ETAPAS_SAFRA.stream()
            .filter(s -> !AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(s))
            .collect(Collectors.toList());
        ChoiceDialog<String> dialog = new ChoiceDialog<>(safraSelecionada.getStatus(), statusOpcoes);
        dialog.setTitle("Atualizar Status da Safra");
        dialog.setHeaderText("Selecione o novo status para:\n" + safraSelecionada.getCultura() + " (" + safraSelecionada.getAnoInicio() + ")");
        dialog.setContentText("Status:");
        AlertUtil.setDialogIcon(dialog);

        dialog.showAndWait().ifPresent(novoStatus -> {
            try {
                safraDAO.updateStatusSafra(safraSelecionada.getId(), novoStatus);
                carregarDadosSafras();
                AlertUtil.showSuccessToast("Status atualizado para '" + novoStatus + "'.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar status da safra.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar o status: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleRemoverSafra() {
        SafraInfo safraSelecionada = tabelaSafras.getSelectionModel().getSelectedItem();
        if (safraSelecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione uma safra na tabela para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção",
            "Tem certeza que deseja remover a safra: " + safraSelecionada.getCultura()
                + " (" + safraSelecionada.getAnoInicio() + ")?\n\nEsta ação é permanente.");

        if (confirmado) {
            try {
                safraDAO.removerSafra(safraSelecionada.getId());
                carregarDadosSafras();
                AlertUtil.showSuccessToast("Safra removida com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao remover safra.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover a safra: " + e.getMessage());
            }
        }
    }

    @FXML
    private void handleRemoverTalhao() {
        Talhao talhaoSelecionado = tabelaTalhoes.getSelectionModel().getSelectedItem();
        if (talhaoSelecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione um talhão na tabela para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção",
            "Tem certeza que deseja remover o talhão: " + talhaoSelecionado.getNome() + "?\n\nEsta ação é permanente.");

        if (confirmado) {
            try {
                talhaoDAO.removerTalhao(talhaoSelecionado.getId());
                carregarDadosTalhoes();
                AlertUtil.showSuccessToast("Talhão removido com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.WARNING, "Erro ao remover talhão.", e);
                if (e.getMessage() != null && e.getMessage().contains("FOREIGN KEY constraint failed")) {
                    AlertUtil.showError("Erro de Remoção",
                        "Não é possível remover este talhão, pois ele está associado a uma ou mais safras.");
                } else {
                    AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover o talhão: " + e.getMessage());
                }
            }
        }
    }

    private void atualizarCalculosDialogColheita(
        String totalSacosStr, String vlrSacoStr, double area,
        Label scHaLabel, Label totalKgLabel, Label totalValorLabel
    ) {
        try {
            double totalSacos = NumberParser.parseMoneyOrZero(totalSacosStr);
            double valorSaco = NumberParser.parseMoneyOrZero(vlrSacoStr);
            if (totalSacos < 0 || valorSaco < 0) {
                scHaLabel.setText("Inválido");
                totalKgLabel.setText("Inválido");
                totalValorLabel.setText("Inválido");
                return;
            }
            double producaoKg = totalSacos * AppConstants.KG_POR_SACO;
            double valorTotal = totalSacos * valorSaco;
            double producaoScHa = (area > 0) ? (totalSacos / area) : 0.0;

            scHaLabel.setText(String.format(Locale.US, "%.2f sc/ha", producaoScHa));
            totalKgLabel.setText(String.format(Locale.US, "%.2f kg", producaoKg));
            totalValorLabel.setText(NumberParser.formatCurrency(valorTotal));
        } catch (NumberFormatException e) {
            scHaLabel.setText("---");
            totalKgLabel.setText("---");
            totalValorLabel.setText("---");
        }
    }

    private String formatDouble(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private void atualizarCustoAtividade(EstoqueItem item, String qtdStr, Label custoLabel) {
        if (item == null) {
            custoLabel.setText("Custo (R$): ---");
            return;
        }
        try {
            double qtd = NumberParser.parseMoney(qtdStr);
            double custo = qtd * item.getValorUnitario();
            custoLabel.setText(NumberParser.formatCurrency(custo));
        } catch (NumberFormatException e) {
            custoLabel.setText("Custo (R$): Inválido");
        }
    }

    public static class AtividadeSafraInfo {
        private final int id;
        private final String data;
        private final String descricao;
        private final String insumoNome;
        private final boolean comInsumo;
        private final double quantidade;
        private final double custo;

        public AtividadeSafraInfo(AtividadeSafra atv, String insumoNome) {
            this.id = atv.getId();
            this.data = atv.getData();
            this.descricao = atv.getDescricao();
            this.insumoNome = insumoNome;
            this.comInsumo = atv.getItemConsumidoId() != null && atv.getItemConsumidoId() > 0 && atv.getQuantidadeConsumida() > 0;
            this.quantidade = atv.getQuantidadeConsumida();
            this.custo = atv.getCustoTotalAtividade();
        }

        public int getId()            { return id; }
        public String getData()       { return data; }
        public String getDescricao()  { return descricao; }
        public String getInsumoNome() { return insumoNome; }
        public boolean isComInsumo()  { return comInsumo; }
        public double getQuantidade() { return quantidade; }
        public double getCusto()      { return custo; }
    }
}
