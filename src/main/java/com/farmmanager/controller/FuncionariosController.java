package com.farmmanager.controller;

import com.farmmanager.model.FinanceiroDAO;
import com.farmmanager.model.Funcionario;
import com.farmmanager.model.FuncionarioDAO;
import com.farmmanager.model.Transacao;
import com.farmmanager.service.OperacoesService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.NumberParser;
import com.farmmanager.util.UiUtil;
import javafx.beans.property.SimpleObjectProperty;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para FuncionariosView.fxml.
 * Usa AppExecutor, OperacoesService (vínculo por funcionario_id),
 * validação de CPF e suporte completo à edição.
 */
public class FuncionariosController {

    private static final Logger LOG = AppLogger.get(FuncionariosController.class);
    private static final String TODOS_CARGOS = "Todos os cargos";

    @FXML private VBox contentVBox;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label lblKpiTotalFuncionarios;
    @FXML private Label lblKpiFolhaMensal;
    @FXML private Label lblKpiSalarioMedio;

    @FXML private TableView<Funcionario> tabelaFuncionarios;
    @FXML private TableColumn<Funcionario, Integer> colFuncId;
    @FXML private TableColumn<Funcionario, String>  colFuncNome;
    @FXML private TableColumn<Funcionario, String>  colFuncCargo;
    @FXML private TableColumn<Funcionario, Double>  colFuncSalario;
    @FXML private TableColumn<Funcionario, String>  colFuncDataInicio;
    @FXML private TableColumn<Funcionario, String>  colFuncCpf;
    @FXML private TableColumn<Funcionario, String>  colFuncTelefone;
    @FXML private TableColumn<Funcionario, String>  colFuncEndereco;

    @FXML private Button btnPagarSalario;
    @FXML private Button btnLancarOutroPagamento;
    @FXML private Button btnEditar;
    @FXML private Button btnRemover;
    @FXML private Button btnExportarCsv;
    @FXML private TextField filtroBusca;
    @FXML private ComboBox<String> filtroCargo;

    @FXML private SplitPane splitPane;
    @FXML private Label lblDetalhesTitulo;
    @FXML private TableView<Transacao> tabelaPagamentos;
    @FXML private TableColumn<Transacao, String> colPagData;
    @FXML private TableColumn<Transacao, String> colPagDesc;
    @FXML private TableColumn<Transacao, Double> colPagSaida;
    @FXML private Label lblTotalPagamentos;
    @FXML private Label lblResumoPagamentos;

    private final FuncionarioDAO   funcionarioDAO   = new FuncionarioDAO();
    private final FinanceiroDAO    financeiroDAO    = new FinanceiroDAO();
    private final OperacoesService operacoesService = new OperacoesService();

    private final List<Funcionario>           listaMestraFuncionarios = new ArrayList<>();
    private final ObservableList<Funcionario> dadosTabela             = FXCollections.observableArrayList();
    private final ObservableList<Transacao>   dadosTabelaPagamentos = FXCollections.observableArrayList();
    private final AtomicLong selectionRequestSeq = new AtomicLong(0);
    private boolean atualizandoFiltros = false;

    private static class PagamentosData {
        final List<Transacao> pagamentos;
        final double totalPago;
        PagamentosData(List<Transacao> pagamentos, double totalPago) {
            this.pagamentos = pagamentos;
            this.totalPago = totalPago;
        }
    }

    @FXML
    public void initialize() {
        colFuncId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colFuncNome.setCellValueFactory(new PropertyValueFactory<>("nome"));
        colFuncCargo.setCellValueFactory(new PropertyValueFactory<>("cargo"));
        colFuncSalario.setCellValueFactory(new PropertyValueFactory<>("salario"));
        colFuncDataInicio.setCellValueFactory(new PropertyValueFactory<>("dataInicio"));
        colFuncDataInicio.setCellFactory(c -> UiUtil.dateCell());
        colFuncCpf.setCellValueFactory(new PropertyValueFactory<>("cpf"));
        colFuncCpf.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setText(null);
                } else {
                    setText(NumberParser.formatCpf(item));
                    setAlignment(Pos.CENTER);
                }
            }
        });
        colFuncTelefone.setCellValueFactory(new PropertyValueFactory<>("telefone"));
        colFuncEndereco.setCellValueFactory(new PropertyValueFactory<>("endereco"));

        colFuncSalario.setCellFactory(col -> new TableCell<>() {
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

        tabelaFuncionarios.setItems(dadosTabela);
        tabelaFuncionarios.setPlaceholder(new Label("Nenhum funcionário cadastrado."));

        btnPagarSalario.disableProperty().bind(tabelaFuncionarios.getSelectionModel().selectedItemProperty().isNull());
        btnLancarOutroPagamento.disableProperty().bind(tabelaFuncionarios.getSelectionModel().selectedItemProperty().isNull());
        btnEditar.disableProperty().bind(tabelaFuncionarios.getSelectionModel().selectedItemProperty().isNull());
        if (btnRemover != null) {
            btnRemover.disableProperty().bind(tabelaFuncionarios.getSelectionModel().selectedItemProperty().isNull());
        }
        btnExportarCsv.disableProperty().bind(tabelaFuncionarios.getSelectionModel().selectedItemProperty().isNull());

        colPagData.setCellValueFactory(new PropertyValueFactory<>("data"));
        colPagData.setCellFactory(c -> UiUtil.dateCell());
        colPagDesc.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        colPagSaida.setCellValueFactory(cellData ->
            new SimpleObjectProperty<>(Math.abs(cellData.getValue().getValor())));
        colPagSaida.setCellFactory(col -> new TableCell<>() {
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

        tabelaPagamentos.setItems(dadosTabelaPagamentos);
        tabelaPagamentos.setPlaceholder(new Label("Nenhum pagamento registrado para este funcionário."));

        tabelaFuncionarios.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldSelection, newSelection) -> handleFuncionarioSelectionChanged(newSelection)
        );
        if (filtroBusca != null) {
            filtroBusca.textProperty().addListener((o, ov, nv) -> aplicarFiltro());
        }
        if (filtroCargo != null) {
            filtroCargo.setItems(FXCollections.observableArrayList(TODOS_CARGOS));
            filtroCargo.getSelectionModel().select(TODOS_CARGOS);
            filtroCargo.valueProperty().addListener((o, ov, nv) -> {
                if (!atualizandoFiltros) aplicarFiltro();
            });
        }

        tabelaFuncionarios.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case F5 -> {
                    Funcionario sel = tabelaFuncionarios.getSelectionModel().getSelectedItem();
                    carregarDadosDaTabela(sel != null ? sel.getId() : null);
                }
                case DELETE -> {
                    if (tabelaFuncionarios.getSelectionModel().getSelectedItem() != null) {
                        handleRemover();
                    }
                }
                default -> {}
            }
        });

        UiUtil.installDoubleClick(tabelaFuncionarios, f -> handleEditar());

        ContextMenu ctx = new ContextMenu();
        MenuItem itemSalario = new MenuItem("💸  Lançar Salário");
        itemSalario.setOnAction(e -> handlePagarSalarioPadrao());
        MenuItem itemOutro = new MenuItem("💵  Outro Pagamento");
        itemOutro.setOnAction(e -> handleLancarOutroPagamento());
        MenuItem itemEditar = new MenuItem("✏  Editar");
        itemEditar.setOnAction(e -> handleEditar());
        MenuItem itemCsv = new MenuItem("⬇  Exportar CSV");
        itemCsv.setOnAction(e -> handleExportarCsv());
        MenuItem itemRemover = new MenuItem("🗑  Remover");
        itemRemover.setOnAction(e -> handleRemover());
        ctx.getItems().addAll(itemSalario, itemOutro, itemEditar, itemCsv, new SeparatorMenuItem(), itemRemover);
        ctx.setOnShowing(e -> {
            boolean vazio = tabelaFuncionarios.getSelectionModel().getSelectedItem() == null;
            itemSalario.setDisable(vazio);
            itemOutro.setDisable(vazio);
            itemEditar.setDisable(vazio);
            itemCsv.setDisable(vazio);
            itemRemover.setDisable(vazio);
        });
        tabelaFuncionarios.setContextMenu(ctx);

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
        Task<List<Funcionario>> task = new Task<>() {
            @Override
            protected List<Funcionario> call() throws SQLException {
                return funcionarioDAO.listFuncionarios();
            }
        };

        task.setOnSucceeded(e -> {
            listaMestraFuncionarios.clear();
            listaMestraFuncionarios.addAll(task.getValue());
            atualizarKpis();
            popularFiltroCargos();
            aplicarFiltro();

            Funcionario restaurado = null;
            if (selectId != null) {
                restaurado = dadosTabela.stream()
                    .filter(f -> f.getId() == selectId)
                    .findFirst()
                    .orElse(null);
                if (restaurado != null) {
                    tabelaFuncionarios.getSelectionModel().select(restaurado);
                }
            }
            if (restaurado == null) {
                limparDetalhes();
            }
            showLoading(false);
        });

        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar funcionários.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar os funcionários.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(task);
    }

    private void atualizarKpis() {
        int total = listaMestraFuncionarios.size();
        double folha = listaMestraFuncionarios.stream().mapToDouble(Funcionario::getSalario).sum();
        double media = total > 0 ? folha / total : 0.0;
        if (lblKpiTotalFuncionarios != null) lblKpiTotalFuncionarios.setText(String.valueOf(total));
        if (lblKpiFolhaMensal != null)       lblKpiFolhaMensal.setText(NumberParser.formatCurrency(folha));
        if (lblKpiSalarioMedio != null)      lblKpiSalarioMedio.setText(NumberParser.formatCurrency(media));
    }

    private void popularFiltroCargos() {
        if (filtroCargo == null) return;
        atualizandoFiltros = true;
        try {
            String atual = filtroCargo.getValue();
            List<String> cargos = listaMestraFuncionarios.stream()
                .map(Funcionario::getCargo)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
            filtroCargo.getItems().setAll(TODOS_CARGOS);
            filtroCargo.getItems().addAll(cargos);
            if (atual != null && filtroCargo.getItems().contains(atual)) {
                filtroCargo.setValue(atual);
            } else {
                filtroCargo.getSelectionModel().select(TODOS_CARGOS);
            }
        } finally {
            atualizandoFiltros = false;
        }
    }

    @FXML
    private void handleLimparFiltros() {
        atualizandoFiltros = true;
        try {
            if (filtroBusca != null) filtroBusca.clear();
            if (filtroCargo != null) filtroCargo.getSelectionModel().select(TODOS_CARGOS);
        } finally {
            atualizandoFiltros = false;
        }
        aplicarFiltro();
    }

    private void aplicarFiltro() {
        String q = filtroBusca != null ? filtroBusca.getText().toLowerCase().trim() : "";
        String cargoFiltro = filtroCargo != null ? filtroCargo.getValue() : TODOS_CARGOS;
        dadosTabela.setAll(listaMestraFuncionarios.stream().filter(f -> {
            if (cargoFiltro != null && !TODOS_CARGOS.equals(cargoFiltro)) {
                if (f.getCargo() == null || !f.getCargo().equalsIgnoreCase(cargoFiltro)) {
                    return false;
                }
            }
            if (q.isEmpty()) return true;
            return (f.getNome() != null && f.getNome().toLowerCase().contains(q))
                || (f.getCargo() != null && f.getCargo().toLowerCase().contains(q))
                || (f.getCpf() != null && f.getCpf().toLowerCase().contains(q));
        }).collect(Collectors.toList()));
    }

    private void limparDetalhes() {
        lblDetalhesTitulo.setText("Detalhes: (Selecione um funcionário)");
        dadosTabelaPagamentos.clear();
        lblTotalPagamentos.setText("Total Pago: R$ 0,00");
        if (lblResumoPagamentos != null) {
            lblResumoPagamentos.setText("0 pagamentos registrados");
        }
    }

    private void handleFuncionarioSelectionChanged(Funcionario selecionado) {
        final long reqId = selectionRequestSeq.incrementAndGet();
        if (selecionado == null) {
            limparDetalhes();
            return;
        }

        lblDetalhesTitulo.setText("Histórico de Pagamentos: " + selecionado.getNome());

        Task<PagamentosData> task = new Task<>() {
            @Override
            protected PagamentosData call() throws SQLException {
                List<Transacao> pagamentos = financeiroDAO.listTransacoesPorFuncionario(
                    selecionado.getId(), selecionado.getNome());
                double totalPago = 0.0;
                for (Transacao t : pagamentos) {
                    totalPago += Math.abs(t.getValor());
                }
                return new PagamentosData(pagamentos, totalPago);
            }
        };

        task.setOnSucceeded(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            PagamentosData data = task.getValue();
            dadosTabelaPagamentos.setAll(data.pagamentos);
            lblTotalPagamentos.setText("Total Pago: " + NumberParser.formatCurrency(data.totalPago));
            if (lblResumoPagamentos != null) {
                int qtd = data.pagamentos.size();
                lblResumoPagamentos.setText(String.format("%d %s",
                    qtd, qtd == 1 ? "pagamento registrado" : "pagamentos registrados"));
            }
        });

        task.setOnFailed(e -> {
            if (reqId != selectionRequestSeq.get()) return;
            LOG.log(Level.SEVERE, "Erro ao carregar pagamentos do funcionário.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar o histórico de pagamentos.");
            limparDetalhes();
        });

        AppExecutor.submit(task);
    }

    @FXML
    private void handleAdicionar() {
        abrirDialogoFuncionario(null).ifPresent(func -> {
            try {
                funcionarioDAO.addFuncionario(func);
                carregarDadosDaTabela(null);
                AlertUtil.showSuccessToast("Funcionário adicionado com sucesso.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar funcionário.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível adicionar o funcionário: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleEditar() {
        Funcionario selecionado = tabelaFuncionarios.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione um funcionário para editar.");
            return;
        }

        abrirDialogoFuncionario(selecionado).ifPresent(editado -> {
            try {
                funcionarioDAO.updateFuncionario(editado);
                carregarDadosDaTabela(editado.getId());
                AlertUtil.showSuccessToast("Dados do funcionário atualizados.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao atualizar funcionário.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível atualizar o funcionário: " + e.getMessage());
            }
        });
    }

    private java.util.Optional<Funcionario> abrirDialogoFuncionario(Funcionario existente) {
        boolean isEdicao = existente != null;
        Dialog<Funcionario> dialog = new Dialog<>();
        dialog.setTitle(isEdicao ? "Editar Funcionário" : "Adicionar Novo Funcionário");
        dialog.setHeaderText(isEdicao ? "Atualize os dados do funcionário." : "Preencha os dados do novo funcionário.");

        ButtonType okButton = new ButtonType(isEdicao ? "Salvar" : "Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okButton, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField = new TextField(isEdicao ? existente.getNome() : "");
        nomeField.setPromptText("Nome completo");
        TextField cargoField = new TextField(isEdicao && existente.getCargo() != null ? existente.getCargo() : "");
        cargoField.setPromptText("Cargo");
        TextField salarioField = new TextField(isEdicao ? String.format(Locale.US, "%.2f", existente.getSalario()) : "");
        salarioField.setPromptText("Salário (ex: 2500.50)");
        LocalDate dataIniVal = LocalDate.now();
        if (isEdicao && existente.getDataInicio() != null && !existente.getDataInicio().isBlank()) {
            try { dataIniVal = LocalDate.parse(existente.getDataInicio()); } catch (Exception ignored) {}
        }
        DatePicker dataInicioPicker = new DatePicker(dataIniVal);
        UiUtil.configureDatePickerBr(dataInicioPicker);
        TextField cpfField = new TextField(isEdicao && existente.getCpf() != null ? existente.getCpf() : "");
        cpfField.setPromptText("CPF (11 dígitos)");
        TextField telefoneField = new TextField(isEdicao && existente.getTelefone() != null ? existente.getTelefone() : "");
        telefoneField.setPromptText("Ex: (45) 99999-8888");
        TextField enderecoField = new TextField(isEdicao && existente.getEndereco() != null ? existente.getEndereco() : "");
        enderecoField.setPromptText("Ex: Rua Principal, 123");

        grid.add(new Label("Nome:"), 0, 0);           grid.add(nomeField, 1, 0);
        grid.add(new Label("Cargo:"), 0, 1);          grid.add(cargoField, 1, 1);
        grid.add(new Label("Salário (R$):"), 0, 2);   grid.add(salarioField, 1, 2);
        grid.add(new Label("Data de Início:"), 0, 3); grid.add(dataInicioPicker, 1, 3);
        grid.add(new Label("CPF:"), 0, 4);            grid.add(cpfField, 1, 4);
        grid.add(new Label("Telefone:"), 0, 5);       grid.add(telefoneField, 1, 5);
        grid.add(new Label("Endereço:"), 0, 6);       grid.add(enderecoField, 1, 6);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == okButton) {
                try {
                    String nome = nomeField.getText().trim();
                    String cargo = cargoField.getText().trim();
                    double salario = NumberParser.parseMoney(salarioField.getText());
                    LocalDate dataInicio = dataInicioPicker.getValue();
                    String cpfRaw = cpfField.getText().trim();
                    String telefone = telefoneField.getText().trim();
                    String endereco = enderecoField.getText().trim();

                    if (nome.isEmpty() || cargo.isEmpty() || cpfRaw.isEmpty()) {
                        AlertUtil.showError("Erro de Validação", "Nome, Cargo e CPF são obrigatórios.");
                        return null;
                    }
                    if (!NumberParser.isValidCpf(cpfRaw)) {
                        AlertUtil.showError("CPF Inválido", "Informe um CPF brasileiro válido com 11 dígitos.");
                        return null;
                    }
                    if (salario < 0) {
                        AlertUtil.showError("Erro de Validação", "O salário não pode ser negativo.");
                        return null;
                    }
                    if (dataInicio == null) {
                        AlertUtil.showError("Erro de Validação", "Data de início é obrigatória.");
                        return null;
                    }

                    String cpfFormatado = NumberParser.formatCpf(cpfRaw);
                    if (isEdicao) {
                        return new Funcionario(existente.getId(), nome, cargo, salario,
                            dataInicio.toString(), cpfFormatado, telefone, endereco);
                    }
                    return new Funcionario(nome, cargo, salario, dataInicio.toString(),
                        cpfFormatado, telefone, endereco);
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor do salário inválido.");
                    return null;
                }
            }
            return null;
        });

        return dialog.showAndWait();
    }

    @FXML
    private void handleRemover() {
        Funcionario selecionado = tabelaFuncionarios.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione um funcionário na tabela para remover.");
            return;
        }

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Remoção",
            "Tem certeza que deseja remover o funcionário '" + selecionado.getNome() + "'?");

        if (confirmado) {
            try {
                if (funcionarioDAO.removerFuncionario(selecionado.getId())) {
                    carregarDadosDaTabela(null);
                    AlertUtil.showSuccessToast("Funcionário removido com sucesso.");
                } else {
                    AlertUtil.showError("Erro ao Remover", "O funcionário não pôde ser removido.");
                }
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao remover funcionário.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível remover o funcionário: " + e.getMessage());
            }
        }
    }

    @FXML
    private void handlePagarSalarioPadrao() {
        Funcionario selecionado = tabelaFuncionarios.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione um funcionário para lançar o pagamento.");
            return;
        }

        LocalDate hoje = LocalDate.now();
        String desc = "Pagamento de salário: " + selecionado.getNome();

        boolean confirmado = AlertUtil.showConfirmation("Confirmar Pagamento",
            "Deseja lançar o pagamento de " + NumberParser.formatCurrency(selecionado.getSalario())
                + " para " + selecionado.getNome() + " com data de hoje (" + hoje + ")?");

        if (confirmado) {
            try {
                operacoesService.pagarFuncionario(selecionado, desc, selecionado.getSalario(), hoje);
                if (selecionado.equals(tabelaFuncionarios.getSelectionModel().getSelectedItem())) {
                    handleFuncionarioSelectionChanged(selecionado);
                }
                AlertUtil.showSuccessToast("Salário lançado no financeiro.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao lançar salário.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível lançar o pagamento: " + e.getMessage());
            }
        }
    }

    @FXML
    private void handleLancarOutroPagamento() {
        Funcionario selecionado = tabelaFuncionarios.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Por favor, selecione um funcionário para lançar um pagamento.");
            return;
        }

        Dialog<Transacao> dialog = new Dialog<>();
        dialog.setTitle("Lançar Outro Pagamento");
        dialog.setHeaderText("Lançar despesa para: " + selecionado.getNome());

        ButtonType lancarButtonType = new ButtonType("Lançar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(lancarButtonType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField descField = new TextField();
        descField.setPromptText("Ex: Adiantamento de salário");
        TextField valorField = new TextField();
        valorField.setPromptText("Ex: 500.00");
        DatePicker dataPicker = new DatePicker(LocalDate.now());
        UiUtil.configureDatePickerBr(dataPicker);

        grid.add(new Label("Descrição:"), 0, 0);          grid.add(descField, 1, 0);
        grid.add(new Label("Valor (R$):"), 0, 1);         grid.add(valorField, 1, 1);
        grid.add(new Label("Data do Pagamento:"), 0, 2);  grid.add(dataPicker, 1, 2);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == lancarButtonType) {
                try {
                    String desc = descField.getText().trim();
                    double valor = NumberParser.parseMoney(valorField.getText());
                    LocalDate data = dataPicker.getValue();

                    if (desc.isEmpty() || data == null || valor <= 0) {
                        AlertUtil.showError("Erro de Validação", "Descrição, data e valor (> 0) são obrigatórios.");
                        return null;
                    }

                    String descFinal = "Pgto. Funcionário (" + selecionado.getNome() + "): " + desc;
                    return new Transacao(descFinal, -valor, data.toString(), "despesa");
                } catch (NumberFormatException e) {
                    AlertUtil.showError("Erro de Formato", "Valor inválido.");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(t -> {
            try {
                operacoesService.pagarFuncionario(
                    selecionado, t.getDescricao(), Math.abs(t.getValor()), LocalDate.parse(t.getData()));
                if (selecionado.equals(tabelaFuncionarios.getSelectionModel().getSelectedItem())) {
                    handleFuncionarioSelectionChanged(selecionado);
                }
                AlertUtil.showSuccessToast("Pagamento lançado no financeiro.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao lançar pagamento customizado.", e);
                AlertUtil.showError("Erro de Banco de Dados", "Não foi possível lançar o pagamento: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleExportarCsv() {
        Funcionario selecionado = tabelaFuncionarios.getSelectionModel().getSelectedItem();
        if (selecionado == null) {
            AlertUtil.showError("Nenhuma Seleção", "Selecione um funcionário para exportar o relatório.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Salvar Relatório do Funcionário");
        fileChooser.setInitialFileName("Relatorio_Funcionario_" + selecionado.getNome().replace(" ", "_") + ".csv");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));

        File file = fileChooser.showSaveDialog(tabelaFuncionarios.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter writer = new PrintWriter(file, "UTF-8")) {
            writer.write("\uFEFF");
            StringBuilder sb = new StringBuilder();
            sb.append("Relatório do Funcionário\n");
            sb.append("ID;").append(selecionado.getId()).append("\n");
            sb.append("Nome;\"").append(selecionado.getNome()).append("\"\n");
            sb.append("Cargo;\"").append(selecionado.getCargo()).append("\"\n");
            sb.append("Salário (R$);").append(String.format(Locale.US, "%.2f", selecionado.getSalario())).append("\n");
            sb.append("Data de Início;").append(selecionado.getDataInicio()).append("\n");
            sb.append("CPF;").append(selecionado.getCpf()).append("\n");
            sb.append("Telefone;\"").append(selecionado.getTelefone()).append("\"\n");
            sb.append("Endereço;\"").append(selecionado.getEndereco()).append("\"\n\n");

            sb.append("Histórico de Pagamentos\n");
            sb.append("Data;Descrição;Valor Pago (R$)\n");
            for (Transacao pgto : dadosTabelaPagamentos) {
                sb.append(String.format(Locale.US, "%s;\"%s\";%.2f\n",
                    pgto.getData(),
                    pgto.getDescricao().replace("\"", "\"\""),
                    Math.abs(pgto.getValor())
                ));
            }
            sb.append("\nTotal Pago;").append(lblTotalPagamentos.getText().replace("Total Pago: ", "")).append("\n");

            writer.write(sb.toString());
            AlertUtil.showSuccessToast("CSV do funcionário exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV do funcionário.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }
}
