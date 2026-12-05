package com.farmmanager.controller;

import com.farmmanager.model.Conta;
import com.farmmanager.model.ContaDAO;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.DateTimeUtil;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ReadOnlyObjectProperty;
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
import javafx.scene.paint.Color;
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
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para ContasView.fxml (Contas a Pagar/Receber).
 */
public class ContasController {

    private static final Logger LOG = AppLogger.get(ContasController.class);

    @FXML private TableView<Conta> tabelaContas;
    @FXML private TableColumn<Conta, Integer> colId;
    @FXML private TableColumn<Conta, String> colDescricao;
    @FXML private TableColumn<Conta, String> colCategoria;
    @FXML private TableColumn<Conta, String> colFornecedorNome;
    @FXML private TableColumn<Conta, String> colFornecedorEmpresa;
    @FXML private TableColumn<Conta, String> colDataVencimento;
    @FXML private TableColumn<Conta, String> colTipo;
    @FXML private TableColumn<Conta, String> colParcela;
    @FXML private TableColumn<Conta, Double> colValor;
    @FXML private TableColumn<Conta, String> colStatus;
    @FXML private TableColumn<Conta, String> colDataCriacao;

    @FXML private Label lblTotalReceber;
    @FXML private Label lblTotalPagar;
    @FXML private Label lblSaldoProjetado;
    @FXML private Label lblContasVencidas;
    @FXML private Label lblResumoTabela;
    @FXML private ComboBox<String> filtroStatus;
    @FXML private ComboBox<String> filtroTipo;
    @FXML private TextField filtroBusca;
    @FXML private Button btnLiquidar;
    @FXML private Button btnRemover;
    @FXML private Button btnEditar;
    @FXML private Button btnExportarCsv;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private VBox contentVBox;

    private final ContaDAO contaDAO = new ContaDAO();
    private final List<Conta> listaMestraContas = new ArrayList<>();
    private final ObservableList<Conta> dadosTabela = FXCollections.observableArrayList();

    private static class ContasData {
        final List<Conta> contas;
        final double totalPagar;
        final double totalReceber;
        final int qtdVencidas;
        final double valorVencidas;

        ContasData(List<Conta> contas, double totalPagar, double totalReceber, int qtdVencidas, double valorVencidas) {
            this.contas = contas;
            this.totalPagar = totalPagar;
            this.totalReceber = totalReceber;
            this.qtdVencidas = qtdVencidas;
            this.valorVencidas = valorVencidas;
        }
    }

    @FXML
    public void initialize() {
        colId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colDescricao.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        colCategoria.setCellValueFactory(cell -> {
            String cat = cell.getValue().getCategoria();
            return new SimpleStringProperty(cat != null && !cat.isBlank() ? cat : "Geral");
        });
        colFornecedorNome.setCellValueFactory(new PropertyValueFactory<>("fornecedorNome"));
        colFornecedorEmpresa.setCellValueFactory(new PropertyValueFactory<>("fornecedorEmpresa"));
        colDataVencimento.setCellValueFactory(new PropertyValueFactory<>("dataVencimento"));
        colTipo.setCellValueFactory(new PropertyValueFactory<>("tipo"));
        colParcela.setCellValueFactory(new PropertyValueFactory<>("parcelaDisplay"));
        colValor.setCellValueFactory(new PropertyValueFactory<>("valor"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colDataCriacao.setCellValueFactory(new PropertyValueFactory<>("dataCriacao"));

        colDataVencimento.setCellFactory(c -> UiUtil.dateCell());
        colDataCriacao.setCellFactory(c -> UiUtil.dateTimeCell());

        colStatus.setCellFactory(c -> UiUtil.statusBadgeCell(
            conta -> {
                if (AppConstants.STATUS_CONTA_PAGO.equalsIgnoreCase(conta.getStatus())) {
                    return "Pago";
                }
                return isVencida(conta) ? "Vencida" : "Pendente";
            },
            conta -> {
                if (AppConstants.STATUS_CONTA_PAGO.equalsIgnoreCase(conta.getStatus())) {
                    return "badge-ativo";
                }
                return isVencida(conta) ? "badge-inativo" : "badge-atencao";
            }
        ));

        tabelaContas.setItems(dadosTabela);
        tabelaContas.setPlaceholder(new Label("Nenhuma conta encontrada para o filtro selecionado."));

        colValor.setCellFactory(col -> new TableCell<>() {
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

        colTipo.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTextFill(Color.BLACK);
                } else {
                    setText(item.equalsIgnoreCase("pagar") ? "A Pagar" : "A Receber");
                    setTextFill(item.equalsIgnoreCase("pagar")
                        ? Color.web("#E53E3E") : Color.web("#38A169"));
                }
            }
        });

        tabelaContas.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Conta item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("danger-row", "warning-row");

                if (!empty && item != null && AppConstants.STATUS_CONTA_PENDENTE.equalsIgnoreCase(item.getStatus())) {
                    try {
                        LocalDate venc = LocalDate.parse(item.getDataVencimento());
                        LocalDate hoje = LocalDate.now();
                        if (venc.isBefore(hoje)) {
                            getStyleClass().add("danger-row");
                        } else if (!venc.isAfter(hoje.plusDays(AppConstants.DIAS_ALERTA_VENCIMENTO))) {
                            getStyleClass().add("warning-row");
                        }
                    } catch (Exception ignored) {
                        // Data fora do padrão ISO
                    }
                }
            }
        });

        filtroStatus.setItems(FXCollections.observableArrayList("Pendente", "Vencidas", "Próx. 7 dias", "Pago", "Todos"));
        filtroStatus.getSelectionModel().select("Pendente");
        filtroStatus.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldV, newV) -> aplicarFiltros());

        if (filtroTipo != null) {
            filtroTipo.setItems(FXCollections.observableArrayList("Todos", "A Pagar", "A Receber"));
            filtroTipo.getSelectionModel().select("Todos");
            filtroTipo.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldV, newV) -> aplicarFiltros());
        }

        if (filtroBusca != null) {
            filtroBusca.textProperty().addListener((obs, oldV, newV) -> aplicarFiltros());
        }

        tabelaContas.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case F5 -> carregarDados();
                case DELETE -> {
                    if (tabelaContas.getSelectionModel().getSelectedItem() != null) {
                        handleRemover();
                    }
                }
                default -> {}
            }
        });

        btnRemover.disableProperty().bind(tabelaContas.getSelectionModel().selectedItemProperty().isNull());

        ReadOnlyObjectProperty<Conta> selectedItem = tabelaContas.getSelectionModel().selectedItemProperty();
        BooleanBinding disableEditAndLiquidar = Bindings.createBooleanBinding(() -> {
            Conta conta = selectedItem.get();
            return conta == null || !AppConstants.STATUS_CONTA_PENDENTE.equals(conta.getStatus());
        }, selectedItem);

        btnEditar.disableProperty().bind(disableEditAndLiquidar);
        btnLiquidar.disableProperty().bind(disableEditAndLiquidar);

        // Duplo clique para editar conta pendente
        UiUtil.installDoubleClick(tabelaContas, conta -> {
            if (AppConstants.STATUS_CONTA_PENDENTE.equals(conta.getStatus())) {
                abrirDialogoEdicao(conta);
            }
        });

        // Menu de contexto
        ContextMenu ctx = new ContextMenu();
        MenuItem itemLiquidar = new MenuItem("✔  Liquidar");
        itemLiquidar.setOnAction(e -> handleLiquidar());
        MenuItem itemEditar = new MenuItem("✏  Editar");
        itemEditar.setOnAction(e -> handleEditarConta());
        MenuItem itemRemover = new MenuItem("🗑  Remover");
        itemRemover.setOnAction(e -> handleRemover());
        ctx.getItems().addAll(itemLiquidar, itemEditar, new SeparatorMenuItem(), itemRemover);
        ctx.setOnShowing(e -> {
            Conta sel = tabelaContas.getSelectionModel().getSelectedItem();
            boolean pendente = sel != null && AppConstants.STATUS_CONTA_PENDENTE.equals(sel.getStatus());
            itemLiquidar.setDisable(!pendente);
            itemEditar.setDisable(!pendente);
            itemRemover.setDisable(sel == null);
        });
        tabelaContas.setContextMenu(ctx);

        carregarDados();
    }

    private boolean isVencida(Conta conta) {
        if (conta == null || conta.getDataVencimento() == null) return false;
        try {
            return LocalDate.parse(conta.getDataVencimento()).isBefore(LocalDate.now());
        } catch (Exception e) {
            return false;
        }
    }

    private void showLoading(boolean isLoading) {
        loadingIndicator.setVisible(isLoading);
        loadingIndicator.setManaged(isLoading);
        contentVBox.setDisable(isLoading);
        contentVBox.setOpacity(isLoading ? 0.5 : 1.0);
    }

    private void carregarDados() {
        Conta selecionada = tabelaContas.getSelectionModel().getSelectedItem();
        carregarDados(selecionada != null ? selecionada.getId() : null);
    }

    private void carregarDados(Integer selectId) {
        Task<ContasData> carregarTask = new Task<>() {
            @Override
            protected ContasData call() throws Exception {
                List<Conta> lista = contaDAO.listContas("Todos");
                double totalPagar = contaDAO.getTotalPendente(AppConstants.TIPO_PAGAR);
                double totalReceber = contaDAO.getTotalPendente(AppConstants.TIPO_RECEBER);
                int qtdVencidas = 0;
                double valorVencidas = 0.0;
                for (Conta c : lista) {
                    if (AppConstants.STATUS_CONTA_PENDENTE.equalsIgnoreCase(c.getStatus()) && isVencida(c)) {
                        qtdVencidas++;
                        valorVencidas += c.getValor();
                    }
                }
                return new ContasData(lista, totalPagar, totalReceber, qtdVencidas, valorVencidas);
            }
        };

        carregarTask.setOnSucceeded(e -> {
            ContasData data = carregarTask.getValue();
            listaMestraContas.clear();
            listaMestraContas.addAll(data.contas);
            aplicarFiltros();

            if (selectId != null) {
                dadosTabela.stream()
                    .filter(c -> c.getId() == selectId)
                    .findFirst()
                    .ifPresent(c -> tabelaContas.getSelectionModel().select(c));
            }

            lblTotalPagar.setText(NumberParser.formatCurrency(data.totalPagar));
            lblTotalReceber.setText(NumberParser.formatCurrency(data.totalReceber));

            double saldo = data.totalReceber - data.totalPagar;
            lblSaldoProjetado.setText(NumberParser.formatCurrency(saldo));
            lblSaldoProjetado.getStyleClass().removeAll("positivo-text", "negativo-text");
            lblSaldoProjetado.getStyleClass().add(saldo >= 0 ? "positivo-text" : "negativo-text");

            lblContasVencidas.getStyleClass().removeAll("positivo-text", "negativo-text");
            if (data.qtdVencidas > 0) {
                lblContasVencidas.setText(String.format("%d vencida(s) • %s",
                    data.qtdVencidas, NumberParser.formatCurrency(data.valorVencidas)));
                lblContasVencidas.getStyleClass().add("negativo-text");
            } else {
                lblContasVencidas.setText("Nenhuma vencida");
                lblContasVencidas.getStyleClass().add("positivo-text");
            }

            MainViewController.refreshSidebarBadges();
            showLoading(false);
        });

        carregarTask.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar contas.", carregarTask.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar as contas.");
            dadosTabela.clear();
            lblTotalPagar.setText("Erro");
            lblTotalReceber.setText("Erro");
            lblSaldoProjetado.setText("Erro");
            lblContasVencidas.setText("Erro");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(carregarTask);
    }

    private void aplicarFiltros() {
        String st = filtroStatus != null && filtroStatus.getValue() != null ? filtroStatus.getValue() : "Pendente";
        String tipoFiltro = filtroTipo != null && filtroTipo.getValue() != null ? filtroTipo.getValue() : "Todos";
        String q = filtroBusca != null ? filtroBusca.getText().toLowerCase().trim() : "";
        LocalDate hoje = LocalDate.now();
        LocalDate limite7Dias = hoje.plusDays(AppConstants.DIAS_ALERTA_VENCIMENTO);

        List<Conta> filtrada = listaMestraContas.stream().filter(c -> {
            boolean pendente = AppConstants.STATUS_CONTA_PENDENTE.equalsIgnoreCase(c.getStatus());
            boolean pago = AppConstants.STATUS_CONTA_PAGO.equalsIgnoreCase(c.getStatus());

            boolean statusOk = switch (st) {
                case "Pendente" -> pendente;
                case "Pago" -> pago;
                case "Vencidas" -> pendente && isVencida(c);
                case "Próx. 7 dias" -> {
                    if (!pendente || c.getDataVencimento() == null) yield false;
                    try {
                        LocalDate venc = LocalDate.parse(c.getDataVencimento());
                        yield !venc.isBefore(hoje) && !venc.isAfter(limite7Dias);
                    } catch (Exception ex) {
                        yield false;
                    }
                }
                default -> true;
            };
            if (!statusOk) return false;

            if ("A Pagar".equals(tipoFiltro) && !AppConstants.TIPO_PAGAR.equalsIgnoreCase(c.getTipo())) {
                return false;
            }
            if ("A Receber".equals(tipoFiltro) && !AppConstants.TIPO_RECEBER.equalsIgnoreCase(c.getTipo())) {
                return false;
            }

            if (q.isEmpty()) return true;
            String desc = c.getDescricao() != null ? c.getDescricao().toLowerCase() : "";
            String fn = c.getFornecedorNome() != null ? c.getFornecedorNome().toLowerCase() : "";
            String fe = c.getFornecedorEmpresa() != null ? c.getFornecedorEmpresa().toLowerCase() : "";
            String cat = c.getCategoria() != null ? c.getCategoria().toLowerCase() : "";
            return desc.contains(q) || fn.contains(q) || fe.contains(q) || cat.contains(q);
        }).collect(Collectors.toList());

        dadosTabela.setAll(filtrada);

        double somaListada = filtrada.stream().mapToDouble(Conta::getValor).sum();
        if (lblResumoTabela != null) {
            lblResumoTabela.setText(String.format("%d %s • Soma exibida: %s",
                filtrada.size(),
                filtrada.size() == 1 ? "conta exibida" : "contas exibidas",
                NumberParser.formatCurrency(somaListada)));
        }
    }

    @FXML
    private void handleLimparFiltros() {
        filtroStatus.getSelectionModel().select("Pendente");
        if (filtroTipo != null) {
            filtroTipo.getSelectionModel().select("Todos");
        }
        if (filtroBusca != null) {
            filtroBusca.clear();
        }
        aplicarFiltros();
    }

    @FXML
    private void handleExportarCsv() {
        if (dadosTabela.isEmpty()) {
            AlertUtil.showWarningToast("Não há contas exibidas para exportar.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar Contas (CSV)");
        fc.setInitialFileName("Contas_" + LocalDate.now() + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));
        File file = fc.showSaveDialog(tabelaContas.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
            w.write("\uFEFF");
            w.println("ID;Descrição;Categoria;Fornecedor/Cliente;Empresa;Vencimento;Tipo;Parcela;Valor (R$);Situação");
            for (Conta c : dadosTabela) {
                String cat = c.getCategoria() != null && !c.getCategoria().isBlank() ? c.getCategoria() : "Geral";
                String forn = c.getFornecedorNome() != null ? c.getFornecedorNome() : "";
                String emp = c.getFornecedorEmpresa() != null ? c.getFornecedorEmpresa() : "";
                String tipoStr = AppConstants.TIPO_PAGAR.equalsIgnoreCase(c.getTipo()) ? "A Pagar" : "A Receber";
                String sit = AppConstants.STATUS_CONTA_PAGO.equalsIgnoreCase(c.getStatus())
                    ? "Pago" : (isVencida(c) ? "Vencida" : "Pendente");
                String vencBr = c.getDataVencimento() != null ? DateTimeUtil.formatBrDate(c.getDataVencimento()) : "";
                w.printf(Locale.US, "%d;\"%s\";\"%s\";\"%s\";\"%s\";%s;%s;\"%s\";%.2f;%s%n",
                    c.getId(),
                    (c.getDescricao() != null ? c.getDescricao() : "").replace("\"", "\"\""),
                    cat.replace("\"", "\"\""),
                    forn.replace("\"", "\"\""),
                    emp.replace("\"", "\"\""),
                    vencBr,
                    tipoStr,
                    (c.getParcelaDisplay() != null ? c.getParcelaDisplay() : "").replace("\"", "\"\""),
                    c.getValor(),
                    sit);
            }
            AlertUtil.showSuccessToast("CSV de contas exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV de contas.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }

    @FXML
    private void handleAdicionarPagar() {
        abrirDialogoCadastro(AppConstants.TIPO_PAGAR);
    }

    @FXML
    private void handleAdicionarReceber() {
        abrirDialogoCadastro(AppConstants.TIPO_RECEBER);
    }

    private void abrirDialogoCadastro(String tipo) {
        boolean isPagar = AppConstants.TIPO_PAGAR.equals(tipo);
        Dialog<Pair<Conta, Integer>> dialog = new Dialog<>();
        dialog.setTitle(isPagar ? "Nova Conta a Pagar" : "Nova Conta a Receber");
        dialog.setHeaderText("Preencha os dados do lançamento futuro (permite parcelamento).");

        ButtonType adicionarButtonType = new ButtonType("Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(adicionarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField descField = new TextField();
        descField.setPromptText("Ex: Compra de fertilizante / Venda futura");
        TextField valorField = new TextField();
        valorField.setPromptText("Ex: 1500.00 (valor total)");
        DatePicker dataVencimentoPicker = new DatePicker(LocalDate.now().plusDays(30));
        UiUtil.configureDatePickerBr(dataVencimentoPicker);
        Spinner<Integer> parcelasSpinner = new Spinner<>(1, 36, 1);
        parcelasSpinner.setEditable(true);
        ComboBox<String> categoriaCombo = new ComboBox<>(FXCollections.observableArrayList(
            isPagar ? AppConstants.CATEGORIAS_DESPESA : AppConstants.CATEGORIAS_RECEITA));
        categoriaCombo.getSelectionModel().selectFirst();
        TextField fornecedorNomeField = new TextField();
        fornecedorNomeField.setPromptText("Ex: João da Silva (Opcional)");
        TextField fornecedorEmpresaField = new TextField();
        fornecedorEmpresaField.setPromptText("Ex: Agropecuária XYZ (Opcional)");

        grid.add(new Label("Descrição:"), 0, 0);            grid.add(descField, 1, 0);
        grid.add(new Label("Valor Total (R$):"), 0, 1);     grid.add(valorField, 1, 1);
        grid.add(new Label("1º Vencimento:"), 0, 2);        grid.add(dataVencimentoPicker, 1, 2);
        grid.add(new Label("Parcelas (mensais):"), 0, 3);   grid.add(parcelasSpinner, 1, 3);
        grid.add(new Label("Categoria:"), 0, 4);            grid.add(categoriaCombo, 1, 4);
        grid.add(new Label("Fornecedor/Cliente:"), 0, 5);   grid.add(fornecedorNomeField, 1, 5);
        grid.add(new Label("Empresa:"), 0, 6);              grid.add(fornecedorEmpresaField, 1, 6);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == adicionarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    double valor = NumberParser.parseMoney(valorField.getText());
                    LocalDate data = dataVencimentoPicker.getValue();
                    int parcelas = parcelasSpinner.getValue() != null ? parcelasSpinner.getValue() : 1;

                    if (desc.isEmpty() || data == null || valor <= 0) {
                        AlertUtil.showError("Erro de Validação", "Descrição, Data e Valor (> 0) são obrigatórios.");
                        return null;
                    }

                    Conta c = new Conta(desc, valor, data.toString(), tipo, AppConstants.STATUS_CONTA_PENDENTE,
                        fornecedorNomeField.getText().trim(), fornecedorEmpresaField.getText().trim());
                    c.setCategoria(categoriaCombo.getValue());
                    return new Pair<>(c, parcelas);
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor inválido.");
                    return null;
                }
            }
            return null;
        });

        Optional<Pair<Conta, Integer>> result = dialog.showAndWait();
        result.ifPresent(pair -> {
            try {
                contaDAO.addContasParceladas(pair.getKey(), pair.getValue());
                carregarDados();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast(
                    pair.getValue() > 1
                        ? pair.getValue() + " parcelas adicionadas com sucesso."
                        : "Conta adicionada com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar conta.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível adicionar a conta: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleEditarConta() {
        Conta selecionada = tabelaContas.getSelectionModel().getSelectedItem();
        if (selecionada == null || !AppConstants.STATUS_CONTA_PENDENTE.equals(selecionada.getStatus())) {
            AlertUtil.showError("Ação Inválida", "Selecione uma conta 'pendente' para editar.");
            return;
        }
        abrirDialogoEdicao(selecionada);
    }

    private void abrirDialogoEdicao(Conta conta) {
        Dialog<Conta> dialog = new Dialog<>();
        dialog.setTitle("Editar Lançamento");
        dialog.setHeaderText("Modifique os dados da conta pendente.");

        ButtonType salvarButtonType = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(salvarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField descField = new TextField(conta.getDescricao());
        TextField valorField = new TextField(String.format(Locale.US, "%.2f", conta.getValor()));
        DatePicker dataVencimentoPicker = new DatePicker(LocalDate.parse(conta.getDataVencimento()));
        UiUtil.configureDatePickerBr(dataVencimentoPicker);
        ComboBox<String> tipoCombo = new ComboBox<>(FXCollections.observableArrayList(
            AppConstants.TIPO_PAGAR, AppConstants.TIPO_RECEBER));
        tipoCombo.setValue(conta.getTipo());

        ComboBox<String> categoriaCombo = new ComboBox<>();
        Runnable atualizarCategorias = () -> {
            boolean pagar = AppConstants.TIPO_PAGAR.equals(tipoCombo.getValue());
            categoriaCombo.setItems(FXCollections.observableArrayList(
                pagar ? AppConstants.CATEGORIAS_DESPESA : AppConstants.CATEGORIAS_RECEITA));
            if (conta.getCategoria() != null && categoriaCombo.getItems().contains(conta.getCategoria())) {
                categoriaCombo.setValue(conta.getCategoria());
            } else {
                categoriaCombo.getSelectionModel().selectFirst();
            }
        };
        atualizarCategorias.run();
        tipoCombo.valueProperty().addListener((o, ov, nv) -> atualizarCategorias.run());

        TextField fornecedorNomeField = new TextField(conta.getFornecedorNome() != null ? conta.getFornecedorNome() : "");
        TextField fornecedorEmpresaField = new TextField(conta.getFornecedorEmpresa() != null ? conta.getFornecedorEmpresa() : "");

        grid.add(new Label("Descrição:"), 0, 0);          grid.add(descField, 1, 0);
        grid.add(new Label("Valor (R$):"), 0, 1);         grid.add(valorField, 1, 1);
        grid.add(new Label("Data Vencimento:"), 0, 2);    grid.add(dataVencimentoPicker, 1, 2);
        grid.add(new Label("Tipo:"), 0, 3);               grid.add(tipoCombo, 1, 3);
        grid.add(new Label("Categoria:"), 0, 4);          grid.add(categoriaCombo, 1, 4);
        grid.add(new Label("Fornecedor/Cliente:"), 0, 5); grid.add(fornecedorNomeField, 1, 5);
        grid.add(new Label("Empresa:"), 0, 6);            grid.add(fornecedorEmpresaField, 1, 6);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == salvarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    double valor = NumberParser.parseMoney(valorField.getText());
                    LocalDate data = dataVencimentoPicker.getValue();

                    if (desc.isEmpty() || data == null || valor <= 0) {
                        AlertUtil.showError("Erro de Validação", "Todos os campos são obrigatórios e o valor deve ser positivo.");
                        return null;
                    }

                    conta.setDescricao(desc);
                    conta.setValor(valor);
                    conta.setDataVencimento(data.toString());
                    conta.setTipo(tipoCombo.getValue());
                    conta.setCategoria(categoriaCombo.getValue());
                    conta.setFornecedorNome(fornecedorNomeField.getText().trim());
                    conta.setFornecedorEmpresa(fornecedorEmpresaField.getText().trim());
                    return conta;
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor inválido.");
                    return null;
                }
            }
            return null;
        });

        Optional<Conta> result = dialog.showAndWait();
        result.ifPresent(contaEditada -> {
            try {
                contaDAO.updateConta(contaEditada);
                carregarDados();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Conta atualizada com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar conta.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar a conta: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleLiquidar() {
        Conta selecionada = tabelaContas.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma conta para liquidar.");
            return;
        }
        if (AppConstants.STATUS_CONTA_PAGO.equalsIgnoreCase(selecionada.getStatus())) {
            AlertUtil.showInfo("Ação Inválida", "Esta conta já foi paga/recebida.");
            return;
        }

        DatePickerDialog dialog = new DatePickerDialog();
        AlertUtil.setDialogIcon(dialog);
        Optional<LocalDate> result = dialog.showAndWait();

        if (result.isPresent()) {
            try {
                String dataPagamento = result.get().toString();
                contaDAO.liquidarConta(selecionada.getId(), dataPagamento);
                carregarDados();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Conta liquidada e lançada no Financeiro.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao liquidar conta.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível liquidar a conta: " + e.getMessage());
            }
        }
    }

    @FXML
    private void handleRemover() {
        Conta selecionada = tabelaContas.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione uma conta para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção (Ajuste)",
            "Tem certeza que deseja remover este lançamento?\n\nEsta ação é um AJUSTE e não afetará o caixa.");

        if (confirmado) {
            try {
                contaDAO.removerConta(selecionada.getId());
                carregarDados();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Lançamento removido.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao remover conta.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover: " + e.getMessage());
            }
        }
    }

    private static class DatePickerDialog extends Dialog<LocalDate> {
        public DatePickerDialog() {
            setTitle("Data da Liquidação");
            setHeaderText("Quando esta conta foi paga/recebida?");

            ButtonType liquidarButtonType = new ButtonType("Liquidar", ButtonBar.ButtonData.OK_DONE);
            getDialogPane().getButtonTypes().addAll(liquidarButtonType, ButtonType.CANCEL);

            DatePicker datePicker = new DatePicker(LocalDate.now());
            UiUtil.configureDatePickerBr(datePicker);
            getDialogPane().setContent(datePicker);

            setResultConverter(dialogButton -> dialogButton == liquidarButtonType ? datePicker.getValue() : null);
        }
    }
}
