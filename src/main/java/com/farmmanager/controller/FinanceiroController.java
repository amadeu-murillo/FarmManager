package com.farmmanager.controller;

import com.farmmanager.model.FinanceiroDAO;
import com.farmmanager.model.Transacao;
import com.farmmanager.service.PdfReportService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para FinanceiroView.fxml.
 */
public class FinanceiroController {

    private static final Logger LOG = AppLogger.get(FinanceiroController.class);
    private static final String TODAS_CATEGORIAS = "Todas as categorias";

    @FXML private TableView<Transacao> tabelaFinanceiro;
    @FXML private TableColumn<Transacao, Integer> colFinId;
    @FXML private TableColumn<Transacao, String> colFinDesc;
    @FXML private TableColumn<Transacao, String> colFinCategoria;
    @FXML private TableColumn<Transacao, String> colFinFornecedorNome;
    @FXML private TableColumn<Transacao, String> colFinFornecedorEmpresa;
    @FXML private TableColumn<Transacao, String> colFinData;
    @FXML private TableColumn<Transacao, String> colFinDataHoraCriacao;
    @FXML private TableColumn<Transacao, Double> colFinEntrada;
    @FXML private TableColumn<Transacao, Double> colFinSaida;

    @FXML private DatePicker filtroDataInicio;
    @FXML private DatePicker filtroDataFim;
    @FXML private ComboBox<String> filtroTipo;
    @FXML private ComboBox<String> filtroCategoria;
    @FXML private TextField filtroDescricao;

    @FXML private Label lblTotalReceitasPeriodo;
    @FXML private Label lblTotalDespesasPeriodo;
    @FXML private Label lblBalancoPeriodo;
    @FXML private Label lblQtdTransacoes;
    @FXML private Label lblDetalheQtdTransacoes;
    @FXML private Label lblResumoFinanceiro;

    @FXML private Button btnEditar;
    @FXML private Button btnRemover;
    @FXML private Button btnExportarCsv;
    @FXML private Button btnExportarPdf;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private VBox contentVBox;

    private final FinanceiroDAO financeiroDAO = new FinanceiroDAO();
    private final ObservableList<Transacao> dadosTabela = FXCollections.observableArrayList();
    private final List<Transacao> listaMestraTransacoes = new ArrayList<>();
    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private boolean atualizandoFiltros = false;
    private double ultimoTotalReceitas = 0.0;
    private double ultimoTotalDespesas = 0.0;
    private double ultimoBalanco = 0.0;

    @FXML
    public void initialize() {
        colFinId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colFinData.setCellValueFactory(new PropertyValueFactory<>("data"));
        colFinData.setText("Data Evento");
        colFinData.setCellFactory(c -> UiUtil.dateCell());
        colFinDesc.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        colFinCategoria.setCellValueFactory(cellData -> {
            String cat = cellData.getValue().getCategoria();
            return new SimpleStringProperty(cat != null && !cat.isBlank() ? cat : "Geral");
        });

        colFinFornecedorNome.setCellValueFactory(cellData -> {
            Transacao t = cellData.getValue();
            String nome = t.getFornecedorNome();
            if (nome == null || nome.isBlank()) {
                nome = parseInfoFromDesc(t.getDescricao(), "(Fornec:");
            }
            return new SimpleObjectProperty<>(nome);
        });

        colFinFornecedorEmpresa.setCellValueFactory(cellData -> {
            Transacao t = cellData.getValue();
            String emp = t.getFornecedorEmpresa();
            if (emp == null || emp.isBlank()) {
                emp = parseInfoFromDesc(t.getDescricao(), "(Empresa:");
            }
            return new SimpleObjectProperty<>(emp);
        });

        colFinDataHoraCriacao.setCellValueFactory(new PropertyValueFactory<>("dataHoraCriacao"));
        colFinDataHoraCriacao.setCellFactory(c -> UiUtil.dateTimeCell());

        colFinEntrada.setCellValueFactory(cellData -> {
            Transacao t = cellData.getValue();
            return new SimpleObjectProperty<>(t.getValor() > 0 ? t.getValor() : null);
        });
        colFinSaida.setCellValueFactory(cellData -> {
            Transacao t = cellData.getValue();
            return new SimpleObjectProperty<>(t.getValor() < 0 ? -t.getValor() : null);
        });

        colFinEntrada.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("positivo-text", "negativo-text");
                if (empty || item == null || item == 0) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCurrency(item));
                    setAlignment(Pos.CENTER_RIGHT);
                    getStyleClass().add("positivo-text");
                }
            }
        });

        colFinSaida.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("positivo-text", "negativo-text");
                if (empty || item == null || item == 0) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCurrency(item));
                    setAlignment(Pos.CENTER_RIGHT);
                    getStyleClass().add("negativo-text");
                }
            }
        });

        tabelaFinanceiro.setItems(dadosTabela);
        tabelaFinanceiro.setPlaceholder(new Label("Nenhuma transação encontrada para o filtro informado."));

        UiUtil.configureDatePickerBr(filtroDataInicio);
        UiUtil.configureDatePickerBr(filtroDataFim);

        filtroTipo.setItems(FXCollections.observableArrayList("Todos", "Receitas", "Despesas"));
        filtroTipo.getSelectionModel().select("Todos");

        if (filtroCategoria != null) {
            filtroCategoria.setItems(FXCollections.observableArrayList(TODAS_CATEGORIAS));
            filtroCategoria.getSelectionModel().select(TODAS_CATEGORIAS);
            filtroCategoria.valueProperty().addListener((o, ov, nv) -> {
                if (!atualizandoFiltros) handleAplicarFiltro();
            });
        }

        filtroDataInicio.valueProperty().addListener((o, ov, nv) -> handleAplicarFiltro());
        filtroDataFim.valueProperty().addListener((o, ov, nv) -> handleAplicarFiltro());
        filtroTipo.valueProperty().addListener((o, ov, nv) -> handleAplicarFiltro());
        filtroDescricao.textProperty().addListener((o, ov, nv) -> handleAplicarFiltro());

        btnEditar.disableProperty().bind(tabelaFinanceiro.getSelectionModel().selectedItemProperty().isNull());
        btnRemover.disableProperty().bind(tabelaFinanceiro.getSelectionModel().selectedItemProperty().isNull());

        UiUtil.installDoubleClick(tabelaFinanceiro, this::abrirDialogoEdicao);

        tabelaFinanceiro.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case F5 -> atualizarListaTransacoes();
                case DELETE -> {
                    if (tabelaFinanceiro.getSelectionModel().getSelectedItem() != null) {
                        handleRemoverTransacao();
                    }
                }
                default -> {}
            }
        });

        ContextMenu ctx = new ContextMenu();
        MenuItem itemEditar = new MenuItem("✏  Editar");
        itemEditar.setOnAction(e -> handleEditarTransacao());
        MenuItem itemDuplicar = new MenuItem("📋  Duplicar Lançamento");
        itemDuplicar.setOnAction(e -> handleDuplicarTransacao());
        MenuItem itemRemover = new MenuItem("🗑  Remover");
        itemRemover.setOnAction(e -> handleRemoverTransacao());
        ctx.getItems().addAll(itemEditar, itemDuplicar, new SeparatorMenuItem(), itemRemover);
        ctx.setOnShowing(e -> {
            boolean vazio = tabelaFinanceiro.getSelectionModel().getSelectedItem() == null;
            itemEditar.setDisable(vazio);
            itemDuplicar.setDisable(vazio);
            itemRemover.setDisable(vazio);
        });
        tabelaFinanceiro.setContextMenu(ctx);

        atualizarListaTransacoes();
    }

    private String parseInfoFromDesc(String descricao, String prefix) {
        if (descricao == null || !descricao.contains(prefix)) {
            return null;
        }
        try {
            int startIndex = descricao.indexOf(prefix) + prefix.length();
            int endIndex = descricao.indexOf(")", startIndex);
            if (endIndex == -1) {
                endIndex = descricao.length();
            }
            return descricao.substring(startIndex, endIndex).trim();
        } catch (Exception e) {
            return null;
        }
    }

    private void showLoading(boolean isLoading) {
        loadingIndicator.setVisible(isLoading);
        loadingIndicator.setManaged(isLoading);
        contentVBox.setDisable(isLoading);
        contentVBox.setOpacity(isLoading ? 0.5 : 1.0);
    }

    private void atualizarListaTransacoes() {
        Transacao sel = tabelaFinanceiro.getSelectionModel().getSelectedItem();
        atualizarListaTransacoes(sel != null ? sel.getId() : null);
    }

    private void atualizarListaTransacoes(Integer selectId) {
        Task<List<Transacao>> carregarTask = new Task<>() {
            @Override
            protected List<Transacao> call() throws Exception {
                return financeiroDAO.listTransacoes();
            }
        };

        carregarTask.setOnSucceeded(e -> {
            listaMestraTransacoes.clear();
            listaMestraTransacoes.addAll(carregarTask.getValue());
            popularFiltroCategorias();
            handleAplicarFiltro();
            if (selectId != null) {
                dadosTabela.stream()
                    .filter(t -> t.getId() == selectId)
                    .findFirst()
                    .ifPresent(t -> tabelaFinanceiro.getSelectionModel().select(t));
            }
            showLoading(false);
        });

        carregarTask.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar transações.", carregarTask.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar as transações.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(carregarTask);
    }

    private void popularFiltroCategorias() {
        if (filtroCategoria == null) return;
        atualizandoFiltros = true;
        try {
            String selecionada = filtroCategoria.getValue();
            List<String> cats = listaMestraTransacoes.stream()
                .map(t -> t.getCategoria() != null && !t.getCategoria().isBlank() ? t.getCategoria() : "Geral")
                .distinct()
                .sorted()
                .collect(Collectors.toList());
            filtroCategoria.getItems().setAll(TODAS_CATEGORIAS);
            filtroCategoria.getItems().addAll(cats);
            if (selecionada != null && filtroCategoria.getItems().contains(selecionada)) {
                filtroCategoria.setValue(selecionada);
            } else {
                filtroCategoria.getSelectionModel().select(TODAS_CATEGORIAS);
            }
        } finally {
            atualizandoFiltros = false;
        }
    }

    @FXML
    private void handleLimparFiltro() {
        atualizandoFiltros = true;
        try {
            filtroDataInicio.setValue(null);
            filtroDataFim.setValue(null);
            filtroDescricao.clear();
            filtroTipo.getSelectionModel().select("Todos");
            if (filtroCategoria != null) {
                filtroCategoria.getSelectionModel().select(TODAS_CATEGORIAS);
            }
        } finally {
            atualizandoFiltros = false;
        }
        handleAplicarFiltro();
    }

    @FXML
    private void handlePeriodoHoje() {
        LocalDate hoje = LocalDate.now();
        aplicarPeriodoRapido(hoje, hoje);
    }

    @FXML
    private void handlePeriodoMesAtual() {
        LocalDate hoje = LocalDate.now();
        aplicarPeriodoRapido(hoje.withDayOfMonth(1), hoje);
    }

    @FXML
    private void handlePeriodo30Dias() {
        LocalDate hoje = LocalDate.now();
        aplicarPeriodoRapido(hoje.minusDays(29), hoje);
    }

    @FXML
    private void handlePeriodoAnoAtual() {
        LocalDate hoje = LocalDate.now();
        aplicarPeriodoRapido(LocalDate.of(hoje.getYear(), 1, 1), hoje);
    }

    private void aplicarPeriodoRapido(LocalDate inicio, LocalDate fim) {
        atualizandoFiltros = true;
        try {
            filtroDataInicio.setValue(inicio);
            filtroDataFim.setValue(fim);
        } finally {
            atualizandoFiltros = false;
        }
        handleAplicarFiltro();
    }

    @FXML
    private void handleAplicarFiltro() {
        if (atualizandoFiltros) return;
        LocalDate dataInicio = filtroDataInicio.getValue();
        LocalDate dataFim = filtroDataFim.getValue();
        String tipo = filtroTipo.getSelectionModel().getSelectedItem();
        String catFiltro = filtroCategoria != null ? filtroCategoria.getValue() : TODAS_CATEGORIAS;
        String descricao = filtroDescricao.getText().toLowerCase().trim();

        List<Transacao> filtrada = listaMestraTransacoes.stream()
            .filter(t -> {
                if (dataInicio != null || dataFim != null) {
                    try {
                        LocalDate dataTransacao = LocalDate.parse(t.getData(), dateFormatter);
                        if (dataInicio != null && dataTransacao.isBefore(dataInicio)) return false;
                        if (dataFim != null && dataTransacao.isAfter(dataFim)) return false;
                    } catch (Exception ex) {
                        return false;
                    }
                }
                if (tipo != null && !tipo.equals("Todos")) {
                    String tipoTransacao = tipo.equals("Receitas")
                        ? AppConstants.TIPO_RECEITA : AppConstants.TIPO_DESPESA;
                    if (!t.getTipo().equals(tipoTransacao)) return false;
                }
                String catAtual = (t.getCategoria() != null && !t.getCategoria().isBlank()) ? t.getCategoria() : "Geral";
                if (catFiltro != null && !TODAS_CATEGORIAS.equals(catFiltro) && !catAtual.equals(catFiltro)) {
                    return false;
                }
                if (!descricao.isEmpty()) {
                    String forn = t.getFornecedorNome() != null ? t.getFornecedorNome().toLowerCase() : "";
                    if (!t.getDescricao().toLowerCase().contains(descricao)
                        && !catAtual.toLowerCase().contains(descricao)
                        && !forn.contains(descricao)) {
                        return false;
                    }
                }
                return true;
            })
            .collect(Collectors.toList());

        dadosTabela.setAll(filtrada);
        atualizarResumo(filtrada);
    }

    private void atualizarResumo(List<Transacao> transacoesFiltradas) {
        double totalReceitas = 0.0;
        double totalDespesas = 0.0;
        int qtdReceitas = 0;
        int qtdDespesas = 0;
        for (Transacao t : transacoesFiltradas) {
            if (AppConstants.TIPO_RECEITA.equals(t.getTipo())) {
                totalReceitas += t.getValor();
                qtdReceitas++;
            } else {
                totalDespesas += t.getValor();
                qtdDespesas++;
            }
        }
        double balanco = totalReceitas + totalDespesas;

        ultimoTotalReceitas = totalReceitas;
        ultimoTotalDespesas = totalDespesas;
        ultimoBalanco = balanco;

        lblTotalReceitasPeriodo.setText(NumberParser.formatCurrency(totalReceitas));
        lblTotalDespesasPeriodo.setText(NumberParser.formatCurrency(Math.abs(totalDespesas)));
        lblBalancoPeriodo.setText(NumberParser.formatCurrency(balanco));

        lblBalancoPeriodo.getStyleClass().removeAll("positivo-text", "negativo-text");
        lblBalancoPeriodo.getStyleClass().add(balanco >= 0 ? "positivo-text" : "negativo-text");

        int total = transacoesFiltradas.size();
        if (lblQtdTransacoes != null) {
            lblQtdTransacoes.setText(String.valueOf(total));
        }
        if (lblDetalheQtdTransacoes != null) {
            lblDetalheQtdTransacoes.setText(String.format("%d %s • %d %s",
                qtdReceitas, qtdReceitas == 1 ? "entrada" : "entradas",
                qtdDespesas, qtdDespesas == 1 ? "saída" : "saídas"));
        }
        if (lblResumoFinanceiro != null) {
            lblResumoFinanceiro.setText(String.format("%d %s",
                total, total == 1 ? "lançamento exibido" : "lançamentos exibidos"));
        }
    }

    @FXML
    private void handleNovaReceita() {
        abrirDialogoTransacao(AppConstants.TIPO_RECEITA, null);
    }

    @FXML
    private void handleNovaDespesa() {
        abrirDialogoTransacao(AppConstants.TIPO_DESPESA, null);
    }

    @FXML
    private void handleDuplicarTransacao() {
        Transacao selecionada = tabelaFinanceiro.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma transação para duplicar.");
            return;
        }
        abrirDialogoTransacao(selecionada.getTipo(), selecionada);
    }

    @FXML
    private void handleEditarTransacao() {
        Transacao selecionada = tabelaFinanceiro.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma transação para editar.");
            return;
        }
        abrirDialogoEdicao(selecionada);
    }

    @FXML
    private void handleRemoverTransacao() {
        Transacao selecionada = tabelaFinanceiro.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma transação para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção",
            "Tem certeza que deseja remover a transação:\n'" + selecionada.getDescricao() + "' ("
                + NumberParser.formatCurrency(selecionada.getValor()) + ")?");

        if (confirmado) {
            try {
                financeiroDAO.removerTransacao(selecionada.getId());
                atualizarListaTransacoes();
                AlertUtil.showSuccessToast("Transação removida.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao remover transação.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover a transação: " + e.getMessage());
            }
        }
    }

    @FXML
    private void handleExportarCsv() {
        if (dadosTabela.isEmpty()) {
            AlertUtil.showWarningToast("A tabela está vazia. Não há dados para exportar.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Salvar Relatório Financeiro (Filtrado)");
        fileChooser.setInitialFileName("Relatorio_Financeiro_Filtrado.csv");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));

        File file = fileChooser.showSaveDialog(tabelaFinanceiro.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter writer = new PrintWriter(file, "UTF-8")) {
            writer.write("\uFEFF");
            StringBuilder sb = new StringBuilder();
            sb.append("ID;Data Evento;Data Lancamento;Descricao;Categoria;Fornecedor;Empresa;Tipo;Entrada (R$);Saida (R$)\n");

            for (Transacao t : dadosTabela) {
                double entrada = t.getValor() > 0 ? t.getValor() : 0.0;
                double saida = t.getValor() < 0 ? -t.getValor() : 0.0;
                String nomeFornec = t.getFornecedorNome();
                if (nomeFornec == null || nomeFornec.isBlank()) nomeFornec = parseInfoFromDesc(t.getDescricao(), "(Fornec:");
                String empFornec = t.getFornecedorEmpresa();
                if (empFornec == null || empFornec.isBlank()) empFornec = parseInfoFromDesc(t.getDescricao(), "(Empresa:");

                sb.append(String.format(Locale.US, "%d;%s;%s;\"%s\";\"%s\";\"%s\";\"%s\";%s;%.2f;%.2f\n",
                    t.getId(),
                    t.getData(),
                    t.getDataHoraCriacao(),
                    t.getDescricao().replace("\"", "\"\""),
                    (t.getCategoria() != null ? t.getCategoria() : "Geral").replace("\"", "\"\""),
                    nomeFornec != null ? nomeFornec.replace("\"", "\"\"") : "",
                    empFornec != null ? empFornec.replace("\"", "\"\"") : "",
                    t.getTipo(),
                    entrada,
                    saida
                ));
            }

            sb.append("\n--- Resumo do Periodo Filtrado ---\n");
            sb.append("Total Receitas;").append(lblTotalReceitasPeriodo.getText()).append("\n");
            sb.append("Total Despesas;").append(lblTotalDespesasPeriodo.getText()).append("\n");
            sb.append("Balanco;").append(lblBalancoPeriodo.getText()).append("\n");

            writer.write(sb.toString());
            AlertUtil.showSuccessToast("CSV exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV financeiro.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }

    @FXML
    private void handleExportarPdf() {
        if (dadosTabela.isEmpty()) {
            AlertUtil.showWarningToast("A tabela está vazia. Não há dados para exportar.");
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Extrato Financeiro em PDF");
        fc.setInitialFileName("Extrato_Financeiro_" + LocalDate.now() + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos PDF (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(tabelaFinanceiro.getScene().getWindow());
        if (file == null) return;

        try {
            PdfReportService.gerarRelatorioFinanceiroPdf(
                new ArrayList<>(dadosTabela),
                filtroDataInicio.getValue(),
                filtroDataFim.getValue(),
                ultimoTotalReceitas,
                ultimoTotalDespesas,
                ultimoBalanco,
                file);
            AlertUtil.showSuccessToast("PDF gerado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao gerar PDF financeiro.", e);
            AlertUtil.showError("Erro ao Exportar PDF", "Não foi possível gerar o PDF: " + e.getMessage());
        }
    }

    private void abrirDialogoTransacao(String tipo, Transacao modelo) {
        boolean isReceita = AppConstants.TIPO_RECEITA.equals(tipo);
        boolean duplicando = modelo != null;

        Dialog<Transacao> dialog = new Dialog<>();
        dialog.setTitle(duplicando
            ? (isReceita ? "Duplicar Receita" : "Duplicar Despesa")
            : (isReceita ? "Adicionar Nova Receita" : "Adicionar Nova Despesa"));
        dialog.setHeaderText(duplicando
            ? "Revise os dados copiados para o novo lançamento."
            : "Preencha os dados da transação.");

        ButtonType adicionarButtonType = new ButtonType("Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(adicionarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField descField = new TextField(duplicando && modelo.getDescricao() != null ? modelo.getDescricao() : "");
        descField.setPromptText(isReceita ? "Ex: Venda de Soja" : "Ex: Compra de Diesel");
        TextField valorField = new TextField(duplicando ? String.format(Locale.US, "%.2f", Math.abs(modelo.getValor())) : "");
        valorField.setPromptText("Ex: 5000.00");
        DatePicker dataPicker = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataPicker);
        ComboBox<String> categoriaCombo = new ComboBox<>(FXCollections.observableArrayList(
            isReceita ? AppConstants.CATEGORIAS_RECEITA : AppConstants.CATEGORIAS_DESPESA));
        if (duplicando && modelo.getCategoria() != null && categoriaCombo.getItems().contains(modelo.getCategoria())) {
            categoriaCombo.setValue(modelo.getCategoria());
        } else {
            categoriaCombo.getSelectionModel().selectFirst();
        }
        TextField fornNomeField = new TextField(duplicando && modelo.getFornecedorNome() != null ? modelo.getFornecedorNome() : "");
        fornNomeField.setPromptText("Opcional");
        TextField fornEmpField = new TextField(duplicando && modelo.getFornecedorEmpresa() != null ? modelo.getFornecedorEmpresa() : "");
        fornEmpField.setPromptText("Opcional");

        grid.add(new Label("Descrição:"), 0, 0);          grid.add(descField, 1, 0);
        grid.add(new Label("Valor (R$):"), 0, 1);         grid.add(valorField, 1, 1);
        grid.add(new Label("Data Evento:"), 0, 2);        grid.add(dataPicker, 1, 2);
        grid.add(new Label("Categoria:"), 0, 3);          grid.add(categoriaCombo, 1, 3);
        grid.add(new Label("Fornecedor/Cliente:"), 0, 4); grid.add(fornNomeField, 1, 4);
        grid.add(new Label("Empresa:"), 0, 5);            grid.add(fornEmpField, 1, 5);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == adicionarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    double valor = NumberParser.parseMoney(valorField.getText());
                    LocalDate data = dataPicker.getValue();

                    if (desc.isEmpty() || data == null || valor <= 0) {
                        AlertUtil.showError("Erro de Validação", "Descrição, data e valor positivo são obrigatórios.");
                        return null;
                    }

                    double valorFinal = isReceita ? valor : -valor;
                    return new Transacao(desc, valorFinal, data.format(dateFormatter), tipo,
                        categoriaCombo.getValue(), fornNomeField.getText().trim(), fornEmpField.getText().trim());
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor inválido.");
                    return null;
                }
            }
            return null;
        });

        Optional<Transacao> result = dialog.showAndWait();
        result.ifPresent(transacao -> {
            try {
                financeiroDAO.addTransacao(transacao);
                atualizarListaTransacoes();
                AlertUtil.showSuccessToast("Transação adicionada com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar transação.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível adicionar a transação: " + e.getMessage());
            }
        });
    }

    private void abrirDialogoEdicao(Transacao transacao) {
        boolean isReceita = AppConstants.TIPO_RECEITA.equals(transacao.getTipo());

        Dialog<Transacao> dialog = new Dialog<>();
        dialog.setTitle("Editar Lançamento");
        dialog.setHeaderText("Modifique os dados da transação.");

        ButtonType salvarButtonType = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(salvarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField descField = new TextField(transacao.getDescricao());
        TextField valorField = new TextField(String.format(Locale.US, "%.2f", Math.abs(transacao.getValor())));
        DatePicker dataPicker = new DatePicker(LocalDate.parse(transacao.getData(), dateFormatter));
        UiUtil.configureDatePickerBr(dataPicker);
        ComboBox<String> categoriaCombo = new ComboBox<>(FXCollections.observableArrayList(
            isReceita ? AppConstants.CATEGORIAS_RECEITA : AppConstants.CATEGORIAS_DESPESA));
        if (transacao.getCategoria() != null && categoriaCombo.getItems().contains(transacao.getCategoria())) {
            categoriaCombo.setValue(transacao.getCategoria());
        } else {
            categoriaCombo.getSelectionModel().selectFirst();
        }
        TextField fornNomeField = new TextField(transacao.getFornecedorNome() != null ? transacao.getFornecedorNome() : "");
        TextField fornEmpField = new TextField(transacao.getFornecedorEmpresa() != null ? transacao.getFornecedorEmpresa() : "");

        grid.add(new Label("Descrição:"), 0, 0);          grid.add(descField, 1, 0);
        grid.add(new Label("Valor (R$):"), 0, 1);         grid.add(valorField, 1, 1);
        grid.add(new Label("Data Evento:"), 0, 2);        grid.add(dataPicker, 1, 2);
        grid.add(new Label("Categoria:"), 0, 3);          grid.add(categoriaCombo, 1, 3);
        grid.add(new Label("Fornecedor/Cliente:"), 0, 4); grid.add(fornNomeField, 1, 4);
        grid.add(new Label("Empresa:"), 0, 5);            grid.add(fornEmpField, 1, 5);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == salvarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    double valorAbsoluto = NumberParser.parseMoney(valorField.getText());
                    LocalDate data = dataPicker.getValue();

                    if (desc.isEmpty() || data == null || valorAbsoluto <= 0) {
                        AlertUtil.showError("Erro de Validação", "Todos os campos são obrigatórios e o valor deve ser positivo.");
                        return null;
                    }

                    double valorFinal = isReceita ? valorAbsoluto : -valorAbsoluto;
                    return new Transacao(
                        transacao.getId(),
                        desc,
                        valorFinal,
                        data.format(dateFormatter),
                        transacao.getTipo(),
                        transacao.getDataHoraCriacao(),
                        transacao.getSafraId(),
                        transacao.getFuncionarioId(),
                        transacao.getPatrimonioId(),
                        transacao.getContaId(),
                        categoriaCombo.getValue(),
                        fornNomeField.getText().trim(),
                        fornEmpField.getText().trim()
                    );
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor inválido.");
                    return null;
                }
            }
            return null;
        });

        Optional<Transacao> result = dialog.showAndWait();
        result.ifPresent(transacaoEditada -> {
            try {
                financeiroDAO.updateTransacao(transacaoEditada);
                atualizarListaTransacoes();
                AlertUtil.showSuccessToast("Transação atualizada com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar transação.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar a transação: " + e.getMessage());
            }
        });
    }
}
