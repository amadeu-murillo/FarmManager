package com.farmmanager.controller;

import com.farmmanager.model.*;
import com.farmmanager.service.OperacoesService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.DateTimeUtil;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;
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
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.util.Pair;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para PatrimonioView.fxml.
 * Usa NumberParser (corrige bug 100x), AppExecutor e OperacoesService.
 */
public class PatrimonioController {

    private static final Logger LOG = AppLogger.get(PatrimonioController.class);

    @FXML private TableView<Patrimonio> tabelaPatrimonio;
    @FXML private TableColumn<Patrimonio, Integer> colPatId;
    @FXML private TableColumn<Patrimonio, String>  colPatNome;
    @FXML private TableColumn<Patrimonio, String>  colPatTipo;
    @FXML private TableColumn<Patrimonio, String>  colPatDataAquisicao;
    @FXML private TableColumn<Patrimonio, Double>  colPatValorAquisicao;
    @FXML private TableColumn<Patrimonio, String>  colPatStatus;

    @FXML private SplitPane splitPane;
    @FXML private VBox contentVBox;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label lblKpiValorPatrimonio;
    @FXML private Label lblKpiOperacionais;
    @FXML private Label lblKpiEmManutencao;
    @FXML private Label lblKpiInativos;
    @FXML private Label lblDetalhesTitulo;
    @FXML private TableView<Manutencao> tabelaManutencao;
    @FXML private TableColumn<Manutencao, String> colManData;
    @FXML private TableColumn<Manutencao, String> colManDesc;
    @FXML private TableColumn<Manutencao, Double> colManCusto;
    @FXML private Label lblCustoTotalManutencao;
    @FXML private Label lblIndiceManutencao;

    @FXML private Button btnEditar;
    @FXML private Button btnRegistrarManutencao;
    @FXML private Button btnAtualizarStatus;
    @FXML private Button btnVenderAtivo;
    @FXML private Button btnRemover;
    @FXML private Button btnExportarManutencaoCsv;
    @FXML private TextField filtroBusca;
    @FXML private ComboBox<String> filtroStatus;

    private final PatrimonioDAO    patrimonioDAO    = new PatrimonioDAO();
    private final ManutencaoDAO    manutencaoDAO    = new ManutencaoDAO();
    private final EstoqueDAO       estoqueDAO       = new EstoqueDAO();
    private final OperacoesService operacoesService = new OperacoesService();

    private final List<Patrimonio>           listaMestraPatrimonio = new ArrayList<>();
    private final ObservableList<Patrimonio> dadosTabela           = FXCollections.observableArrayList();
    private final ObservableList<Manutencao> dadosTabelaManutencao = FXCollections.observableArrayList();
    private final AtomicLong selectionRequestSeq = new AtomicLong(0);

    private static class ManutencaoDialogInfo {
        final String descricao;
        final LocalDate data;
        final EstoqueItem itemConsumido;
        final double quantidadeConsumida;
        final double custoAdicional;
        final String tipoPagamento;
        final LocalDate dataVencimento;
        final int parcelas;
        final String fornecedorNome;
        final String fornecedorEmpresa;

        ManutencaoDialogInfo(String descricao, LocalDate data, EstoqueItem itemConsumido,
                             double quantidadeConsumida, double custoAdicional,
                             String tipoPagamento, LocalDate dataVencimento, int parcelas,
                             String fornecedorNome, String fornecedorEmpresa) {
            this.descricao = descricao;
            this.data = data;
            this.itemConsumido = itemConsumido;
            this.quantidadeConsumida = quantidadeConsumida;
            this.custoAdicional = custoAdicional;
            this.tipoPagamento = tipoPagamento;
            this.dataVencimento = dataVencimento;
            this.parcelas = parcelas;
            this.fornecedorNome = fornecedorNome;
            this.fornecedorEmpresa = fornecedorEmpresa;
        }
    }

    private static class ManutencaoDetalhesData {
        final List<Manutencao> historico;
        final double custoTotal;
        ManutencaoDetalhesData(List<Manutencao> historico, double custoTotal) {
            this.historico = historico;
            this.custoTotal = custoTotal;
        }
    }

    @FXML
    public void initialize() {
        colPatId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colPatNome.setCellValueFactory(new PropertyValueFactory<>("nome"));
        colPatTipo.setCellValueFactory(new PropertyValueFactory<>("tipo"));
        colPatDataAquisicao.setCellValueFactory(new PropertyValueFactory<>("dataAquisicao"));
        colPatDataAquisicao.setCellFactory(c -> UiUtil.dateCell());
        colPatValorAquisicao.setCellValueFactory(new PropertyValueFactory<>("valorAquisicao"));
        colPatStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colPatStatus.setCellFactory(c -> UiUtil.statusBadgeCell(
            Patrimonio::getStatus,
            p -> {
                if (AppConstants.STATUS_PAT_OPERACIONAL.equalsIgnoreCase(p.getStatus())) return "badge-ativo";
                if (AppConstants.STATUS_PAT_MANUTENCAO.equalsIgnoreCase(p.getStatus())) return "badge-atencao";
                return "badge-inativo";
            }
        ));
        tabelaPatrimonio.setItems(dadosTabela);
        tabelaPatrimonio.setPlaceholder(new Label("Nenhuma máquina ou equipamento cadastrado."));

        if (filtroStatus != null) {
            filtroStatus.setItems(FXCollections.observableArrayList(
                "Todos",
                AppConstants.STATUS_PAT_OPERACIONAL,
                AppConstants.STATUS_PAT_MANUTENCAO,
                AppConstants.STATUS_PAT_INATIVO));
            filtroStatus.getSelectionModel().selectFirst();
            filtroStatus.valueProperty().addListener((o, ov, nv) -> aplicarFiltros());
        }
        if (filtroBusca != null) {
            filtroBusca.textProperty().addListener((o, ov, nv) -> aplicarFiltros());
        }

        colPatValorAquisicao.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCurrency(value));
                    setAlignment(Pos.CENTER_RIGHT);
                }
            }
        });

        colManData.setCellValueFactory(new PropertyValueFactory<>("data"));
        colManData.setCellFactory(c -> UiUtil.dateCell());
        colManDesc.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        colManCusto.setCellValueFactory(new PropertyValueFactory<>("custo"));
        colManCusto.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCurrency(value));
                    setAlignment(Pos.CENTER_RIGHT);
                }
            }
        });
        tabelaManutencao.setItems(dadosTabelaManutencao);
        tabelaManutencao.setPlaceholder(new Label("Nenhuma manutenção registrada para este ativo."));

        tabelaPatrimonio.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldSelection, newSelection) -> handlePatrimonioSelectionChanged(newSelection)
        );

        if (btnEditar != null) {
            btnEditar.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());
        }
        if (btnExportarManutencaoCsv != null) {
            btnExportarManutencaoCsv.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());
        }
        btnRegistrarManutencao.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());
        btnAtualizarStatus.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());
        btnVenderAtivo.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());
        btnRemover.disableProperty().bind(tabelaPatrimonio.getSelectionModel().selectedItemProperty().isNull());

        tabelaPatrimonio.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case F5 -> carregarDadosDaTabela(null);
                case DELETE -> {
                    if (tabelaPatrimonio.getSelectionModel().getSelectedItem() != null) {
                        handleRemover();
                    }
                }
                default -> {}
            }
        });

        UiUtil.installDoubleClick(tabelaPatrimonio, p -> handleEditar());

        ContextMenu ctx = new ContextMenu();
        MenuItem itemEditar = new MenuItem("✏  Editar");
        itemEditar.setOnAction(e -> handleEditar());
        MenuItem itemManut = new MenuItem("🔧  Registrar Manutenção");
        itemManut.setOnAction(e -> handleRegistrarManutencao());
        MenuItem itemStatus = new MenuItem("🔄  Atualizar Status");
        itemStatus.setOnAction(e -> handleAtualizarStatus());
        MenuItem itemVender = new MenuItem("💰  Vender Ativo");
        itemVender.setOnAction(e -> handleVenderAtivo());
        MenuItem itemRemover = new MenuItem("🗑  Remover");
        itemRemover.setOnAction(e -> handleRemover());
        ctx.getItems().addAll(itemEditar, itemManut, itemStatus, itemVender, new SeparatorMenuItem(), itemRemover);
        ctx.setOnShowing(e -> {
            boolean vazio = tabelaPatrimonio.getSelectionModel().getSelectedItem() == null;
            itemEditar.setDisable(vazio);
            itemManut.setDisable(vazio);
            itemStatus.setDisable(vazio);
            itemVender.setDisable(vazio);
            itemRemover.setDisable(vazio);
        });
        tabelaPatrimonio.setContextMenu(ctx);

        limparDetalhes();
        carregarDadosDaTabela(null);
    }

    private void showLoading(boolean isLoading) {
        if (loadingIndicator != null) {
            loadingIndicator.setVisible(isLoading);
            loadingIndicator.setManaged(isLoading);
        }
        if (contentVBox != null) {
            contentVBox.setDisable(isLoading);
            contentVBox.setOpacity(isLoading ? 0.5 : 1.0);
        }
    }

    private void carregarDadosDaTabela(Integer selectId) {
        Task<List<Patrimonio>> task = new Task<>() {
            @Override
            protected List<Patrimonio> call() throws SQLException {
                return patrimonioDAO.listPatrimonio();
            }
        };

        task.setOnSucceeded(e -> {
            listaMestraPatrimonio.clear();
            listaMestraPatrimonio.addAll(task.getValue());
            atualizarKpis();
            aplicarFiltros();
            if (selectId != null) {
                dadosTabela.stream()
                    .filter(p -> p.getId() == selectId)
                    .findFirst()
                    .ifPresent(p -> tabelaPatrimonio.getSelectionModel().select(p));
            }
            showLoading(false);
        });

        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar patrimônio.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar o patrimônio.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(task);
    }

    private void atualizarKpis() {
        double valorTotal = 0.0;
        long operacionais = 0;
        long manutencao = 0;
        long inativos = 0;
        for (Patrimonio p : listaMestraPatrimonio) {
            valorTotal += p.getValorAquisicao();
            if (AppConstants.STATUS_PAT_OPERACIONAL.equalsIgnoreCase(p.getStatus())) {
                operacionais++;
            } else if (AppConstants.STATUS_PAT_MANUTENCAO.equalsIgnoreCase(p.getStatus())) {
                manutencao++;
            } else {
                inativos++;
            }
        }
        if (lblKpiValorPatrimonio != null) lblKpiValorPatrimonio.setText(NumberParser.formatCurrency(valorTotal));
        if (lblKpiOperacionais != null)   lblKpiOperacionais.setText(String.valueOf(operacionais));
        if (lblKpiEmManutencao != null)   lblKpiEmManutencao.setText(String.valueOf(manutencao));
        if (lblKpiInativos != null)       lblKpiInativos.setText(String.valueOf(inativos));
    }

    @FXML
    private void handleLimparFiltros() {
        if (filtroBusca != null) filtroBusca.clear();
        if (filtroStatus != null) filtroStatus.getSelectionModel().selectFirst();
        aplicarFiltros();
    }

    private void aplicarFiltros() {
        String q = filtroBusca != null ? filtroBusca.getText().toLowerCase().trim() : "";
        String st = filtroStatus != null ? filtroStatus.getValue() : "Todos";
        dadosTabela.setAll(listaMestraPatrimonio.stream().filter(p -> {
            boolean statusOk = st == null || "Todos".equals(st) || st.equalsIgnoreCase(p.getStatus());
            boolean textOk = q.isEmpty()
                || (p.getNome() != null && p.getNome().toLowerCase().contains(q))
                || (p.getTipo() != null && p.getTipo().toLowerCase().contains(q));
            return statusOk && textOk;
        }).collect(Collectors.toList()));
    }

    private void limparDetalhes() {
        lblDetalhesTitulo.setText("Detalhes: (Selecione um ativo)");
        dadosTabelaManutencao.clear();
        lblCustoTotalManutencao.setText("Custo Total de Manutenção: R$ 0,00");
        if (lblIndiceManutencao != null) lblIndiceManutencao.setText("");
    }

    private void handlePatrimonioSelectionChanged(Patrimonio selecionado) {
        final long reqId = selectionRequestSeq.incrementAndGet();
        if (selecionado == null) {
            limparDetalhes();
            return;
        }

        lblDetalhesTitulo.setText("Detalhes: " + selecionado.getNome());

        Task<ManutencaoDetalhesData> task = new Task<>() {
            @Override
            protected ManutencaoDetalhesData call() throws SQLException {
                return new ManutencaoDetalhesData(
                    manutencaoDAO.listManutencaoPorPatrimonio(selecionado.getId()),
                    manutencaoDAO.getCustoTotalManutencao(selecionado.getId())
                );
            }
        };

        task.setOnSucceeded(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            ManutencaoDetalhesData data = task.getValue();
            dadosTabelaManutencao.setAll(data.historico);
            lblCustoTotalManutencao.setText("Custo Total de Manutenção: " + NumberParser.formatCurrency(data.custoTotal));
            if (lblIndiceManutencao != null) {
                int qtd = data.historico.size();
                if (selecionado.getValorAquisicao() > 0) {
                    double pct = (data.custoTotal / selecionado.getValorAquisicao()) * 100.0;
                    lblIndiceManutencao.setText(String.format("%d %s • %s%% do valor de aquisição",
                        qtd, qtd == 1 ? "manutenção" : "manutenções", NumberParser.formatDecimal(pct)));
                } else {
                    lblIndiceManutencao.setText(String.format("%d %s registrada(s)",
                        qtd, qtd == 1 ? "manutenção" : "manutenções"));
                }
            }
        });

        task.setOnFailed(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            LOG.log(Level.SEVERE, "Erro ao carregar histórico de manutenção.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar o histórico de manutenção.");
        });

        AppExecutor.submit(task);
    }

    @FXML
    private void handleEditar() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione um ativo para editar.");
            return;
        }

        Dialog<Patrimonio> dialog = new Dialog<>();
        dialog.setTitle("Editar Ativo");
        dialog.setHeaderText("Atualize os dados do ativo \"" + selecionado.getNome() + "\".");

        ButtonType salvarButtonType = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(salvarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField = new TextField(selecionado.getNome());
        TextField tipoField = new TextField(selecionado.getTipo());
        LocalDate dataIni = LocalDate.now();
        try {
            if (selecionado.getDataAquisicao() != null && !selecionado.getDataAquisicao().isBlank()) {
                dataIni = LocalDate.parse(selecionado.getDataAquisicao());
            }
        } catch (Exception ignored) {}
        DatePicker dataPicker = new DatePicker(dataIni);
        UiUtil.configureDatePickerBr(dataPicker);
        TextField valorField = new TextField(String.format(Locale.US, "%.2f", selecionado.getValorAquisicao()));
        ComboBox<String> statusCombo = new ComboBox<>(FXCollections.observableArrayList(
            AppConstants.STATUS_PAT_OPERACIONAL,
            AppConstants.STATUS_PAT_MANUTENCAO,
            AppConstants.STATUS_PAT_INATIVO));
        statusCombo.setValue(selecionado.getStatus());

        grid.add(new Label("Nome/Descrição:"), 0, 0); grid.add(nomeField, 1, 0);
        grid.add(new Label("Tipo:"), 0, 1);           grid.add(tipoField, 1, 1);
        grid.add(new Label("Data Aquisição:"), 0, 2); grid.add(dataPicker, 1, 2);
        grid.add(new Label("Valor (R$):"), 0, 3);     grid.add(valorField, 1, 3);
        grid.add(new Label("Status:"), 0, 4);         grid.add(statusCombo, 1, 4);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        Node salvarNode = dialog.getDialogPane().lookupButton(salvarButtonType);
        Runnable validador = () -> {
            boolean nomeOk = !nomeField.getText().trim().isEmpty();
            boolean tipoOk = !tipoField.getText().trim().isEmpty();
            boolean valorOk;
            try {
                valorOk = NumberParser.parseMoney(valorField.getText()) >= 0;
            } catch (NumberFormatException ex) {
                valorOk = false;
            }
            salvarNode.setDisable(!nomeOk || !tipoOk || !valorOk);
        };
        nomeField.textProperty().addListener((o, ov, nv) -> validador.run());
        tipoField.textProperty().addListener((o, ov, nv) -> validador.run());
        valorField.textProperty().addListener((o, ov, nv) -> validador.run());
        validador.run();

        dialog.setResultConverter(btn -> {
            if (btn != salvarButtonType) return null;
            try {
                String nome = nomeField.getText().trim();
                String tipo = tipoField.getText().trim();
                LocalDate data = dataPicker.getValue();
                double valor = NumberParser.parseMoney(valorField.getText());
                String st = statusCombo.getValue();
                if (nome.isEmpty() || tipo.isEmpty() || data == null || valor < 0 || st == null) {
                    AlertUtil.showError("Erro de Validação", "Preencha todos os campos corretamente.");
                    return null;
                }
                return new Patrimonio(
                    selecionado.getId(), nome, tipo, data.toString(), valor, st,
                    selecionado.getDataCriacao(), selecionado.getDataModificacao());
            } catch (NumberFormatException ex) {
                AlertUtil.showError("Erro de Formato", "Valor de aquisição inválido.");
                return null;
            }
        });

        dialog.showAndWait().ifPresent(atualizado -> {
            try {
                patrimonioDAO.updatePatrimonio(atualizado);
                carregarDadosDaTabela(atualizado.getId());
                AlertUtil.showSuccessToast("Ativo atualizado com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar ativo.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar o ativo: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleExportarManutencaoCsv() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione um ativo para exportar as manutenções.");
            return;
        }
        if (dadosTabelaManutencao.isEmpty()) {
            AlertUtil.showWarningToast("Não há manutenções registradas para este ativo.");
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar Histórico de Manutenções (CSV)");
        fc.setInitialFileName("Manutencoes_" + selecionado.getNome().replaceAll("[^a-zA-Z0-9_-]", "_") + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));
        File file = fc.showSaveDialog(tabelaPatrimonio.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
            w.write("\uFEFF");
            w.println("Ativo;Data;Descricao do Servico;Custo (R$)");
            for (Manutencao m : dadosTabelaManutencao) {
                w.printf(Locale.US, "\"%s\";%s;\"%s\";%.2f%n",
                    selecionado.getNome().replace("\"", "\"\""),
                    DateTimeUtil.formatBrDate(m.getData()),
                    (m.getDescricao() != null ? m.getDescricao() : "").replace("\"", "\"\""),
                    m.getCusto());
            }
            AlertUtil.showSuccessToast("CSV de manutenções exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar manutenções.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }

    @FXML
    private void handleAdicionar() {
        Dialog<Pair<Patrimonio, Boolean>> dialog = new Dialog<>();
        dialog.setTitle("Adicionar Novo Ativo");
        dialog.setHeaderText("Preencha os dados do ativo (máquina, implemento, etc.)");

        ButtonType adicionarButtonType = new ButtonType("Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(adicionarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField = new TextField();
        nomeField.setPromptText("Ex: Trator John Deere 6110J");
        TextField tipoField = new TextField();
        tipoField.setPromptText("Ex: Trator, Colheitadeira");
        DatePicker dataAquisicaoPicker = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataAquisicaoPicker);
        TextField valorAquisicaoField = new TextField();
        valorAquisicaoField.setPromptText("Ex: 500000.00 ou 500.000,00");
        ComboBox<String> statusCombo = new ComboBox<>(FXCollections.observableArrayList(
            AppConstants.STATUS_PAT_OPERACIONAL,
            AppConstants.STATUS_PAT_MANUTENCAO,
            AppConstants.STATUS_PAT_INATIVO));
        statusCombo.getSelectionModel().selectFirst();
        CheckBox registrarFinanceiroCheck = new CheckBox("Registrar aquisição no financeiro?");
        registrarFinanceiroCheck.setSelected(true);

        grid.add(new Label("Nome/Descrição:"), 0, 0); grid.add(nomeField, 1, 0);
        grid.add(new Label("Tipo:"), 0, 1);           grid.add(tipoField, 1, 1);
        grid.add(new Label("Data Aquisição:"), 0, 2); grid.add(dataAquisicaoPicker, 1, 2);
        grid.add(new Label("Valor (R$):"), 0, 3);     grid.add(valorAquisicaoField, 1, 3);
        grid.add(new Label("Status:"), 0, 4);         grid.add(statusCombo, 1, 4);
        grid.add(registrarFinanceiroCheck, 0, 5, 2, 1);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        Node adicionarButtonNode = dialog.getDialogPane().lookupButton(adicionarButtonType);
        adicionarButtonNode.setDisable(true);

        Runnable validador = () -> {
            boolean nomeOk = !nomeField.getText().trim().isEmpty();
            boolean tipoOk = !tipoField.getText().trim().isEmpty();
            boolean registrar = registrarFinanceiroCheck.isSelected();
            boolean valorOk;
            try {
                double valor = NumberParser.parseMoney(valorAquisicaoField.getText());
                valorOk = registrar ? valor > 0 : valor >= 0;
            } catch (NumberFormatException e) {
                valorOk = false;
            }
            adicionarButtonNode.setDisable(!nomeOk || !tipoOk || !valorOk);
        };

        nomeField.textProperty().addListener((obs, o, n) -> validador.run());
        tipoField.textProperty().addListener((obs, o, n) -> validador.run());
        valorAquisicaoField.textProperty().addListener((obs, o, n) -> validador.run());
        registrarFinanceiroCheck.selectedProperty().addListener((obs, o, n) -> validador.run());
        validador.run();

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == adicionarButtonType) {
                try {
                    String nome = nomeField.getText().trim();
                    String tipo = tipoField.getText().trim();
                    LocalDate data = dataAquisicaoPicker.getValue();
                    double valor = NumberParser.parseMoney(valorAquisicaoField.getText());
                    String status = statusCombo.getSelectionModel().getSelectedItem();
                    boolean deveRegistrar = registrarFinanceiroCheck.isSelected();

                    if (nome.isEmpty() || tipo.isEmpty() || data == null || status == null) {
                        AlertUtil.showError("Erro de Validação", "Todos os campos são obrigatórios.");
                        return null;
                    }
                    if (deveRegistrar && valor <= 0) {
                        AlertUtil.showError("Erro de Validação", "O valor deve ser positivo para registrar no financeiro.");
                        return null;
                    }
                    if (valor < 0) {
                        AlertUtil.showError("Erro de Validação", "O valor não pode ser negativo.");
                        return null;
                    }

                    Patrimonio p = new Patrimonio(nome, tipo, data.toString(), valor, status);
                    return new Pair<>(p, deveRegistrar);
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor de aquisição inválido.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(pair -> {
            try {
                operacoesService.registrarAquisicaoPatrimonio(pair.getKey(), pair.getValue());
                carregarDadosDaTabela(null);
                AlertUtil.showSuccessToast(
                    pair.getValue()
                        ? "Ativo adicionado e despesa registrada no financeiro."
                        : "Ativo adicionado (ajuste manual).");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar ativo.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível adicionar o ativo: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleRegistrarManutencao() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) return;

        List<EstoqueItem> itensEstoque;
        try {
            itensEstoque = estoqueDAO.listEstoque();
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao carregar estoque para manutenção.", e);
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar os itens do estoque.");
            return;
        }

        Dialog<ManutencaoDialogInfo> dialog = new Dialog<>();
        dialog.setTitle("Registrar Manutenção");
        dialog.setHeaderText("Ativo: " + selecionado.getNome());
        dialog.setResizable(true);

        ButtonType adicionarButtonType = new ButtonType("Registrar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(adicionarButtonType, ButtonType.CANCEL);

        VBox mainLayout = new VBox(10);
        mainLayout.setPadding(new Insets(10));

        // Seção 1: Detalhes
        GridPane gridDetalhes = new GridPane();
        gridDetalhes.setHgap(10); gridDetalhes.setVgap(10); gridDetalhes.setPadding(new Insets(10));
        DatePicker dataPicker = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataPicker);
        TextField descField = new TextField();
        descField.setPromptText("Ex: Troca de óleo e filtros");
        gridDetalhes.add(new Label("Data:"), 0, 0);      gridDetalhes.add(dataPicker, 1, 0);
        gridDetalhes.add(new Label("Descrição:"), 0, 1); gridDetalhes.add(descField, 1, 1);
        TitledPane detalhesPane = new TitledPane("1. Detalhes do Serviço", gridDetalhes);

        // Seção 2: Custos
        GridPane gridCustos = new GridPane();
        gridCustos.setHgap(10); gridCustos.setVgap(10); gridCustos.setPadding(new Insets(10));
        CheckBox consumirItemCheck = new CheckBox("Consumir item do estoque?");
        Label itemLabel = new Label("Item do Estoque:");
        ComboBox<EstoqueItem> itemCombo = new ComboBox<>(FXCollections.observableArrayList(itensEstoque));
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

        Label qtdLabel = new Label("Quantidade:");
        TextField qtdField = new TextField("1.0");
        Label custoItemLabel = new Label(NumberParser.formatCurrency(0.0));
        TextField custoAdicionalField = new TextField("0.0");
        custoAdicionalField.setPromptText("Ex: 150.00 (Mão de obra)");
        Label custoTotalLabel = new Label("Custo Total: R$ 0,00");
        custoTotalLabel.setFont(Font.font("System", FontWeight.BOLD, 14));

        gridCustos.add(consumirItemCheck, 0, 0, 2, 1);
        gridCustos.add(itemLabel, 0, 1);                   gridCustos.add(itemCombo, 1, 1);
        gridCustos.add(qtdLabel, 0, 2);                    gridCustos.add(qtdField, 1, 2);
        gridCustos.add(new Label("Custo do Item:"), 0, 3); gridCustos.add(custoItemLabel, 1, 3);
        gridCustos.add(new Label("Custo Adicional (Mão de obra):"), 0, 4); gridCustos.add(custoAdicionalField, 1, 4);
        gridCustos.add(new Separator(), 0, 5, 2, 1);
        gridCustos.add(custoTotalLabel, 0, 6, 2, 1);
        TitledPane custosPane = new TitledPane("2. Custos da Manutenção", gridCustos);

        // Seção 3: Pagamento
        GridPane gridPagamento = new GridPane();
        gridPagamento.setHgap(10); gridPagamento.setVgap(10); gridPagamento.setPadding(new Insets(10));
        TextField fornecedorNomeField = new TextField();
        fornecedorNomeField.setPromptText("Ex: Oficina do Zé (Opcional)");
        TextField fornecedorEmpresaField = new TextField();
        fornecedorEmpresaField.setPromptText("Ex: Zé Peças LTDA (Opcional)");
        ComboBox<String> tipoPagCombo = new ComboBox<>(FXCollections.observableArrayList("À Vista", "A Prazo"));
        tipoPagCombo.getSelectionModel().select("À Vista");
        Label vencimentoLabel = new Label("1º Vencimento:");
        DatePicker vencimentoPicker = new DatePicker(LocalDate.now().plusDays(30));
        UiUtil.configureDatePickerBr(vencimentoPicker);
        Label parcelasLabel = new Label("Parcelas:");
        Spinner<Integer> parcelasSpinner = new Spinner<>(1, 24, 1);
        parcelasSpinner.setEditable(true);
        Label infoPagamentoLabel = new Label("O pagamento refere-se APENAS ao Custo Adicional (Mão de Obra).");
        infoPagamentoLabel.setStyle("-fx-font-style: italic; -fx-text-fill: #555;");

        gridPagamento.add(infoPagamentoLabel, 0, 0, 2, 1);
        gridPagamento.add(new Label("Fornecedor (Nome):"), 0, 1);    gridPagamento.add(fornecedorNomeField, 1, 1);
        gridPagamento.add(new Label("Fornecedor (Empresa):"), 0, 2); gridPagamento.add(fornecedorEmpresaField, 1, 2);
        gridPagamento.add(new Label("Tipo de Pagamento:"), 0, 3);    gridPagamento.add(tipoPagCombo, 1, 3);
        gridPagamento.add(vencimentoLabel, 0, 4);                    gridPagamento.add(vencimentoPicker, 1, 4);
        gridPagamento.add(parcelasLabel, 0, 5);                      gridPagamento.add(parcelasSpinner, 1, 5);
        TitledPane pagamentosPane = new TitledPane("3. Informações de Pagamento (Mão de Obra)", gridPagamento);

        mainLayout.getChildren().addAll(detalhesPane, custosPane, pagamentosPane);

        Node[] consumoNodes = {itemLabel, itemCombo, qtdLabel, qtdField, custoItemLabel};
        for (Node n : consumoNodes) { n.setVisible(false); n.setManaged(false); }
        vencimentoLabel.setVisible(false); vencimentoLabel.setManaged(false);
        vencimentoPicker.setVisible(false); vencimentoPicker.setManaged(false);
        parcelasLabel.setVisible(false); parcelasLabel.setManaged(false);
        parcelasSpinner.setVisible(false); parcelasSpinner.setManaged(false);

        consumirItemCheck.selectedProperty().addListener((obs, oldVal, newVal) -> {
            for (Node n : consumoNodes) { n.setVisible(newVal); n.setManaged(newVal); }
        });

        tipoPagCombo.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            boolean aPrazo = "A Prazo".equals(newVal);
            vencimentoLabel.setVisible(aPrazo); vencimentoLabel.setManaged(aPrazo);
            vencimentoPicker.setVisible(aPrazo); vencimentoPicker.setManaged(aPrazo);
            parcelasLabel.setVisible(aPrazo); parcelasLabel.setManaged(aPrazo);
            parcelasSpinner.setVisible(aPrazo); parcelasSpinner.setManaged(aPrazo);
        });

        Node adicionarButtonNode = dialog.getDialogPane().lookupButton(adicionarButtonType);
        adicionarButtonNode.setDisable(true);

        Runnable validadorManutencao = () -> {
            boolean descOk = !descField.getText().trim().isEmpty();
            boolean custoAdicionalOk;
            boolean dataVencOk = true;
            boolean itemConsumoOk = true;
            double custoItem = 0.0;
            double custoAdicional = 0.0;

            try {
                custoAdicional = NumberParser.parseMoneyOrZero(custoAdicionalField.getText());
                custoAdicionalOk = custoAdicional >= 0;
            } catch (NumberFormatException e) {
                custoAdicionalOk = false;
            }

            if (consumirItemCheck.isSelected()) {
                EstoqueItem item = itemCombo.getSelectionModel().getSelectedItem();
                double qtd = 0.0;
                boolean qtdOk;
                try {
                    qtd = NumberParser.parseMoney(qtdField.getText());
                    qtdOk = qtd > 0;
                } catch (NumberFormatException e) {
                    qtdOk = false;
                }
                if (item == null || !qtdOk) {
                    itemConsumoOk = false;
                    custoItemLabel.setText(NumberParser.formatCurrency(0.0));
                } else {
                    itemConsumoOk = qtd <= item.getQuantidade();
                    custoItem = item.getValorUnitario() * qtd;
                    custoItemLabel.setText(NumberParser.formatCurrency(custoItem)
                        + (itemConsumoOk ? "" : " (ESTOQUE INSUFICIENTE)"));
                }
            } else {
                custoItemLabel.setText(NumberParser.formatCurrency(0.0));
            }

            if ("A Prazo".equals(tipoPagCombo.getValue())) {
                dataVencOk = vencimentoPicker.getValue() != null;
            }

            boolean custoTotalOk = (custoItem + custoAdicional) > 0;
            pagamentosPane.setDisable(custoAdicional <= 0);
            adicionarButtonNode.setDisable(!descOk || !custoAdicionalOk || !dataVencOk || !itemConsumoOk || !custoTotalOk);
            custoTotalLabel.setText("Custo Total: " + NumberParser.formatCurrency(custoItem + custoAdicional));
        };

        descField.textProperty().addListener((obs, o, n) -> validadorManutencao.run());
        custoAdicionalField.textProperty().addListener((obs, o, n) -> validadorManutencao.run());
        consumirItemCheck.selectedProperty().addListener((obs, o, n) -> validadorManutencao.run());
        itemCombo.valueProperty().addListener((obs, o, n) -> validadorManutencao.run());
        qtdField.textProperty().addListener((obs, o, n) -> validadorManutencao.run());
        tipoPagCombo.valueProperty().addListener((obs, o, n) -> validadorManutencao.run());
        vencimentoPicker.valueProperty().addListener((obs, o, n) -> validadorManutencao.run());
        validadorManutencao.run();

        ScrollPane scrollPane = new ScrollPane(mainLayout);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        scrollPane.setPrefHeight(550);

        dialog.getDialogPane().setContent(scrollPane);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == adicionarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    LocalDate data = dataPicker.getValue();
                    double custoAdicional = NumberParser.parseMoneyOrZero(custoAdicionalField.getText());
                    EstoqueItem item = consumirItemCheck.isSelected() ? itemCombo.getSelectionModel().getSelectedItem() : null;
                    double qtd = (item != null) ? NumberParser.parseMoney(qtdField.getText()) : 0.0;
                    String tipoPag = tipoPagCombo.getValue();
                    LocalDate dataVenc = vencimentoPicker.getValue();
                    int parcelas = parcelasSpinner.getValue() != null ? parcelasSpinner.getValue() : 1;

                    if (desc.isEmpty() || data == null) return null;
                    if ("A Prazo".equals(tipoPag) && dataVenc == null) return null;

                    return new ManutencaoDialogInfo(
                        desc, data, item, qtd, custoAdicional, tipoPag, dataVenc, parcelas,
                        fornecedorNomeField.getText().trim(), fornecedorEmpresaField.getText().trim());
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Custo ou quantidade inválido.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(info -> {
            try {
                operacoesService.registrarManutencao(
                    selecionado, info.descricao, info.data,
                    info.itemConsumido, info.quantidadeConsumida,
                    info.custoAdicional, info.tipoPagamento, info.dataVencimento, info.parcelas,
                    info.fornecedorNome, info.fornecedorEmpresa);

                carregarDadosDaTabela(selecionado.getId());
                handlePatrimonioSelectionChanged(selecionado);
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Manutenção registrada com sucesso.");
            } catch (IllegalStateException e) {
                AlertUtil.showError("Estoque Insuficiente", e.getMessage());
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao registrar manutenção.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível registrar a manutenção: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleAtualizarStatus() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) return;

        List<String> statusOpcoes = List.of(
            AppConstants.STATUS_PAT_OPERACIONAL,
            AppConstants.STATUS_PAT_MANUTENCAO,
            AppConstants.STATUS_PAT_INATIVO);

        ChoiceDialog<String> dialog = new ChoiceDialog<>(selecionado.getStatus(), statusOpcoes);
        dialog.setTitle("Atualizar Status");
        dialog.setHeaderText("Ativo: " + selecionado.getNome());
        dialog.setContentText("Novo Status:");
        AlertUtil.setDialogIcon(dialog);

        dialog.showAndWait().ifPresent(novoStatus -> {
            try {
                patrimonioDAO.updateStatus(selecionado.getId(), novoStatus);
                carregarDadosDaTabela(selecionado.getId());
                AlertUtil.showSuccessToast("Status atualizado para '" + novoStatus + "'.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar status do patrimônio.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar o status: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleVenderAtivo() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) return;

        TextInputDialog dialog = new TextInputDialog("0.00");
        dialog.setTitle("Vender Ativo");
        dialog.setHeaderText("Venda de: " + selecionado.getNome());
        dialog.setContentText("Valor da Venda (R$):");
        AlertUtil.setDialogIcon(dialog);

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(valorStr -> {
            try {
                double valorVenda = NumberParser.parseMoney(valorStr);
                if (valorVenda < 0) {
                    AlertUtil.showError("Erro de Validação", "O valor da venda não pode ser negativo.");
                    return;
                }

                operacoesService.venderPatrimonio(selecionado, valorVenda);
                carregarDadosDaTabela(null);
                limparDetalhes();
                AlertUtil.showSuccessToast("Ativo vendido e receita lançada no caixa.");
            } catch (NumberFormatException e) {
                AlertUtil.showError("Erro de Formato", "Valor de venda inválido.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao vender ativo.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível processar a venda: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleRemover() {
        Patrimonio selecionado = tabelaPatrimonio.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione um ativo na tabela para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção (Ajuste)",
            "Tem certeza que deseja remover o ativo '" + selecionado.getNome()
                + "'?\n\nEsta ação é um AJUSTE e não lançará receitas ou despesas.");

        if (confirmado) {
            try {
                if (patrimonioDAO.removerPatrimonio(selecionado.getId())) {
                    carregarDadosDaTabela(null);
                    limparDetalhes();
                    AlertUtil.showSuccessToast("Ativo removido com sucesso.");
                } else {
                    AlertUtil.showError("Erro ao Remover", "O ativo não pôde ser removido.");
                }
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao remover patrimônio.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover o ativo: " + e.getMessage());
            }
        }
    }
}
