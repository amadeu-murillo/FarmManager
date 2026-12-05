package com.farmmanager.controller;

import com.farmmanager.model.*;
import com.farmmanager.model.AtividadeSafraDAO.ConsumoHistoricoInfo;
import com.farmmanager.service.OperacoesService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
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
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Pair;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Controller para EstoqueView.fxml.
 */
public class EstoqueController {

    private static final Logger LOG = AppLogger.get(EstoqueController.class);

    @FXML private TableView<EstoqueItem> tabelaEstoque;
    @FXML private TableColumn<EstoqueItem, Integer> colItemId;
    @FXML private TableColumn<EstoqueItem, String>  colItemNome;
    @FXML private TableColumn<EstoqueItem, Double>  colItemQtd;
    @FXML private TableColumn<EstoqueItem, String>  colItemUnidade;
    @FXML private TableColumn<EstoqueItem, Double>  colItemMinimo;
    @FXML private TableColumn<EstoqueItem, String>  colItemStatus;
    @FXML private TableColumn<EstoqueItem, Double>  colItemValorUnit;
    @FXML private TableColumn<EstoqueItem, Double>  colItemValorTotal;
    @FXML private TableColumn<EstoqueItem, String>  colItemFornecedorNome;
    @FXML private TableColumn<EstoqueItem, String>  colItemFornecedorEmpresa;
    @FXML private TableColumn<EstoqueItem, String>  colDataCriacao;
    @FXML private TableColumn<EstoqueItem, String>  colDataModificacao;
    @FXML private TextField filtroNome;
    @FXML private CheckBox  chkSomenteBaixo;
    @FXML private Button    btnVenderItem;
    @FXML private Button    btnConsumirItem;
    @FXML private Button    btnEditarItem;
    @FXML private Button    btnRemoverItem;
    @FXML private Button    btnExportarEstoqueCsv;
    @FXML private Label     lblResumoEstoque;

    @FXML private TableView<ConsumoHistoricoInfo> tabelaHistoricoConsumo;
    @FXML private TableColumn<ConsumoHistoricoInfo, String> colHistData;
    @FXML private TableColumn<ConsumoHistoricoInfo, String> colHistItem;
    @FXML private TableColumn<ConsumoHistoricoInfo, Double> colHistQtd;
    @FXML private TableColumn<ConsumoHistoricoInfo, String> colHistUnidade;
    @FXML private TableColumn<ConsumoHistoricoInfo, String> colHistDestino;
    @FXML private TableColumn<ConsumoHistoricoInfo, String> colHistSafra;
    @FXML private TextField   filtroHistoricoNome;
    @FXML private DatePicker  filtroHistoricoDataInicio;
    @FXML private DatePicker  filtroHistoricoDataFim;
    @FXML private Button      btnLimparHistorico;
    @FXML private Button      btnExportarHistoricoCsv;

    @FXML private Label            lblValorTotalEstoque;
    @FXML private Label            lblTotalItensEstoque;
    @FXML private Label            lblItensEstoqueBaixo;
    @FXML private Label            lblTotalMovimentacoes;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private VBox             contentVBox;

    private final EstoqueDAO        estoqueDAO        = new EstoqueDAO();
    private final AtividadeSafraDAO atividadeSafraDAO = new AtividadeSafraDAO();
    private final OperacoesService  operacoesService  = new OperacoesService();

    private final ObservableList<EstoqueItem>          dadosTabelaFiltrada  = FXCollections.observableArrayList();
    private final ObservableList<ConsumoHistoricoInfo> dadosTabelaHistorico = FXCollections.observableArrayList();
    private final List<EstoqueItem>          listaMestraEstoque  = new ArrayList<>();
    private final List<ConsumoHistoricoInfo> listaMestraHistorico = new ArrayList<>();

    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private boolean isUpdating = false;

    private static class EstoquePageData {
        final List<EstoqueItem> items;
        final double valorTotal;
        final List<ConsumoHistoricoInfo> historico;
        EstoquePageData(List<EstoqueItem> i, double v, List<ConsumoHistoricoInfo> h) {
            items = i; valorTotal = v; historico = h;
        }
    }

    @FXML
    public void initialize() {
        colItemId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colItemNome.setCellValueFactory(new PropertyValueFactory<>("itemNome"));
        colItemQtd.setCellValueFactory(new PropertyValueFactory<>("quantidade"));
        colItemQtd.setCellFactory(col -> decimalCell());
        colItemUnidade.setCellValueFactory(new PropertyValueFactory<>("unidade"));
        colItemMinimo.setCellValueFactory(new PropertyValueFactory<>("estoqueMinimo"));
        colItemMinimo.setCellFactory(col -> decimalCell());
        colItemStatus.setCellValueFactory(new PropertyValueFactory<>("unidade"));
        colItemStatus.setCellFactory(c -> UiUtil.statusBadgeCell(
            item -> {
                if (item.getQuantidade() <= 0) return "Zerado";
                if (item.getQuantidade() <= item.getEstoqueMinimo()) return "Baixo";
                return "Normal";
            },
            item -> {
                if (item.getQuantidade() <= 0) return "badge-inativo";
                if (item.getQuantidade() <= item.getEstoqueMinimo()) return "badge-atencao";
                return "badge-ativo";
            }
        ));
        colItemValorUnit.setCellValueFactory(new PropertyValueFactory<>("valorUnitario"));
        colItemValorTotal.setCellValueFactory(new PropertyValueFactory<>("valorTotal"));
        colItemFornecedorNome.setCellValueFactory(new PropertyValueFactory<>("fornecedorNome"));
        colItemFornecedorEmpresa.setCellValueFactory(new PropertyValueFactory<>("fornecedorEmpresa"));
        colDataCriacao.setCellValueFactory(new PropertyValueFactory<>("dataCriacao"));
        colDataModificacao.setCellValueFactory(new PropertyValueFactory<>("dataModificacao"));

        colItemValorUnit.setCellFactory(col -> currencyCell());
        colItemValorTotal.setCellFactory(col -> currencyCell());
        colDataCriacao.setCellFactory(col -> UiUtil.dateTimeCell());
        colDataModificacao.setCellFactory(col -> UiUtil.dateTimeCell());
        tabelaEstoque.setItems(dadosTabelaFiltrada);

        tabelaEstoque.setPlaceholder(new Label(
            "Nenhum item no estoque.\nClique em '+ Entrada de Insumo' para registrar sua primeira entrada."));
        tabelaHistoricoConsumo.setPlaceholder(new Label(
            "Nenhuma movimentação registrada ainda."));

        tabelaEstoque.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(EstoqueItem item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("warning-row");
                if (!empty && item != null && item.getQuantidade() <= item.getEstoqueMinimo()) {
                    getStyleClass().add("warning-row");
                }
            }
        });

        colHistData.setCellValueFactory(new PropertyValueFactory<>("data"));
        colHistData.setCellFactory(col -> UiUtil.dateCell());
        colHistItem.setCellValueFactory(new PropertyValueFactory<>("itemNome"));
        colHistQtd.setCellValueFactory(new PropertyValueFactory<>("quantidadeConsumida"));
        colHistQtd.setCellFactory(col -> decimalCell());
        colHistUnidade.setCellValueFactory(new PropertyValueFactory<>("unidade"));
        colHistDestino.setCellValueFactory(new PropertyValueFactory<>("descricaoAtividade"));
        colHistSafra.setCellValueFactory(new PropertyValueFactory<>("safraDestino"));
        tabelaHistoricoConsumo.setItems(dadosTabelaHistorico);

        UiUtil.configureDatePickerBr(filtroHistoricoDataInicio);
        UiUtil.configureDatePickerBr(filtroHistoricoDataFim);

        filtroNome.textProperty().addListener((o, ov, nv) -> aplicarFiltro());
        if (chkSomenteBaixo != null) {
            chkSomenteBaixo.selectedProperty().addListener((o, ov, nv) -> aplicarFiltro());
        }
        filtroHistoricoNome.textProperty().addListener((o, ov, nv) -> aplicarFiltroHistorico());
        filtroHistoricoDataInicio.valueProperty().addListener((o, ov, nv) -> aplicarFiltroHistorico());
        filtroHistoricoDataFim.valueProperty().addListener((o, ov, nv) -> aplicarFiltroHistorico());

        tabelaEstoque.getSelectionModel().selectedItemProperty().addListener(
            (o, ov, nv) -> atualizarEstadoBotoes()
        );
        atualizarEstadoBotoes();

        tabelaEstoque.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case F5 -> carregarDadosMestres();
                case DELETE -> {
                    if (tabelaEstoque.getSelectionModel().getSelectedItem() != null) {
                        handleRemoverItem();
                    }
                }
                default -> {}
            }
        });

        UiUtil.installDoubleClick(tabelaEstoque, item -> handleEditarItem());

        ContextMenu ctx = new ContextMenu();
        MenuItem itemVender = new MenuItem("💰  Vender");
        itemVender.setOnAction(e -> handleVenderItem());
        MenuItem itemConsumir = new MenuItem("⚙  Consumo Interno");
        itemConsumir.setOnAction(e -> handleConsumirItem());
        MenuItem itemEditar = new MenuItem("✏  Editar");
        itemEditar.setOnAction(e -> handleEditarItem());
        MenuItem itemRemover = new MenuItem("🗑  Remover");
        itemRemover.setOnAction(e -> handleRemoverItem());
        ctx.getItems().addAll(itemVender, itemConsumir, new SeparatorMenuItem(), itemEditar, itemRemover);
        ctx.setOnShowing(e -> {
            EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
            boolean vazio = sel == null;
            boolean semSaldo = sel == null || sel.getQuantidade() <= 0;
            itemVender.setDisable(semSaldo);
            itemConsumir.setDisable(semSaldo);
            itemEditar.setDisable(vazio);
            itemRemover.setDisable(vazio);
        });
        tabelaEstoque.setContextMenu(ctx);

        carregarDadosMestres();
    }

    private <T> TableCell<T, Double> decimalCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                } else {
                    setText(NumberParser.formatDecimal(value));
                    setAlignment(Pos.CENTER_RIGHT);
                }
            }
        };
    }

    private void atualizarEstadoBotoes() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        boolean vazio = sel == null;
        boolean semSaldo = sel == null || sel.getQuantidade() <= 0;
        if (btnVenderItem != null)   btnVenderItem.setDisable(semSaldo);
        if (btnConsumirItem != null) btnConsumirItem.setDisable(semSaldo);
        if (btnEditarItem != null)   btnEditarItem.setDisable(vazio);
        if (btnRemoverItem != null)  btnRemoverItem.setDisable(vazio);
    }

    private TableCell<EstoqueItem, Double> currencyCell() {
        return new TableCell<>() {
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
        };
    }

    private void showLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
        contentVBox.setDisable(loading);
        contentVBox.setOpacity(loading ? 0.5 : 1.0);
    }

    private void carregarDadosMestres() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        carregarDadosMestres(sel != null ? sel.getId() : null);
    }

    private void carregarDadosMestres(Integer selectId) {
        Task<EstoquePageData> task = new Task<>() {
            @Override
            protected EstoquePageData call() throws SQLException {
                return new EstoquePageData(
                    estoqueDAO.listEstoque(),
                    estoqueDAO.getValorTotalEmEstoque(),
                    atividadeSafraDAO.listConsumoHistorico()
                );
            }
        };

        task.setOnSucceeded(e -> {
            EstoquePageData data = task.getValue();
            listaMestraEstoque.clear();
            listaMestraEstoque.addAll(data.items);
            listaMestraHistorico.clear();
            listaMestraHistorico.addAll(data.historico);

            lblValorTotalEstoque.setText(NumberParser.formatCurrency(data.valorTotal));
            if (lblTotalItensEstoque != null) {
                lblTotalItensEstoque.setText(String.valueOf(data.items.size()));
            }
            if (lblItensEstoqueBaixo != null) {
                long baixos = data.items.stream()
                    .filter(i -> i.getQuantidade() <= i.getEstoqueMinimo())
                    .count();
                lblItensEstoqueBaixo.setText(String.valueOf(baixos));
                lblItensEstoqueBaixo.getStyleClass().removeAll("positivo-text", "negativo-text");
                lblItensEstoqueBaixo.getStyleClass().add(baixos > 0 ? "negativo-text" : "positivo-text");
            }
            if (lblTotalMovimentacoes != null) {
                lblTotalMovimentacoes.setText(String.valueOf(data.historico.size()));
            }

            aplicarFiltro();
            aplicarFiltroHistorico();

            if (selectId != null) {
                dadosTabelaFiltrada.stream()
                    .filter(i -> i.getId() == selectId)
                    .findFirst()
                    .ifPresent(i -> tabelaEstoque.getSelectionModel().select(i));
            }
            atualizarEstadoBotoes();
            MainViewController.refreshSidebarBadges();
            showLoading(false);
        });

        task.setOnFailed(e -> {
            LOG.log(Level.SEVERE, "Erro ao carregar estoque.", task.getException());
            AlertUtil.showError("Erro de Banco de Dados", "Não foi possível carregar o estoque.");
            showLoading(false);
        });

        showLoading(true);
        AppExecutor.submit(task);
    }

    private void aplicarFiltro() {
        String f = filtroNome.getText() != null ? filtroNome.getText().toLowerCase().trim() : "";
        boolean somenteBaixo = chkSomenteBaixo != null && chkSomenteBaixo.isSelected();

        List<EstoqueItem> filtrado = listaMestraEstoque.stream().filter(i -> {
            if (somenteBaixo && i.getQuantidade() > i.getEstoqueMinimo()) {
                return false;
            }
            if (f.isEmpty()) return true;
            boolean nomeMatch = i.getItemNome() != null && i.getItemNome().toLowerCase().contains(f);
            boolean fornMatch = i.getFornecedorNome() != null && i.getFornecedorNome().toLowerCase().contains(f);
            boolean empMatch = i.getFornecedorEmpresa() != null && i.getFornecedorEmpresa().toLowerCase().contains(f);
            return nomeMatch || fornMatch || empMatch;
        }).collect(Collectors.toList());

        dadosTabelaFiltrada.setAll(filtrado);
        double valorFiltrado = filtrado.stream().mapToDouble(EstoqueItem::getValorTotal).sum();
        if (lblResumoEstoque != null) {
            lblResumoEstoque.setText(String.format("%d %s • Total exibido: %s",
                filtrado.size(),
                filtrado.size() == 1 ? "item exibido" : "itens exibidos",
                NumberParser.formatCurrency(valorFiltrado)));
        }
    }

    @FXML
    private void handleLimparFiltroEstoque() {
        if (filtroNome != null) filtroNome.clear();
        if (chkSomenteBaixo != null) chkSomenteBaixo.setSelected(false);
        aplicarFiltro();
    }

    @FXML
    private void handleExportarEstoqueCsv() {
        if (dadosTabelaFiltrada.isEmpty()) {
            AlertUtil.showWarningToast("Não há itens de estoque exibidos para exportar.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar Estoque Atual (CSV)");
        fc.setInitialFileName("Estoque_Atual_" + LocalDate.now() + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivos CSV (*.csv)", "*.csv"));
        File file = fc.showSaveDialog(tabelaEstoque.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
            w.write("\uFEFF");
            w.println("ID;Insumo;Quantidade;Unidade;Estoque Minimo;Situacao;Valor Unitario (R$);Valor Total (R$);Fornecedor;Empresa");
            for (EstoqueItem item : dadosTabelaFiltrada) {
                String sit = item.getQuantidade() <= 0
                    ? "Zerado"
                    : (item.getQuantidade() <= item.getEstoqueMinimo() ? "Baixo" : "Normal");
                String forn = item.getFornecedorNome() != null ? item.getFornecedorNome() : "";
                String emp = item.getFornecedorEmpresa() != null ? item.getFornecedorEmpresa() : "";
                w.printf(Locale.US, "%d;\"%s\";%.2f;\"%s\";%.2f;%s;%.2f;%.2f;\"%s\";\"%s\"%n",
                    item.getId(),
                    (item.getItemNome() != null ? item.getItemNome() : "").replace("\"", "\"\""),
                    item.getQuantidade(),
                    (item.getUnidade() != null ? item.getUnidade() : "").replace("\"", "\"\""),
                    item.getEstoqueMinimo(),
                    sit,
                    item.getValorUnitario(),
                    item.getValorTotal(),
                    forn.replace("\"", "\"\""),
                    emp.replace("\"", "\"\""));
            }
            AlertUtil.showSuccessToast("CSV de estoque exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV do estoque.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo CSV: " + e.getMessage());
        }
    }

    @FXML
    private void aplicarFiltroHistorico() {
        String fn = filtroHistoricoNome.getText().toLowerCase().trim();
        LocalDate di = filtroHistoricoDataInicio.getValue();
        LocalDate df = filtroHistoricoDataFim.getValue();

        dadosTabelaHistorico.setAll(
            listaMestraHistorico.stream().filter(item -> {
                boolean nomeOk = fn.isEmpty() || item.getItemNome().toLowerCase().contains(fn);
                boolean dataOk = true;
                try {
                    LocalDate d = LocalDate.parse(item.getData(), dateFormatter);
                    if (di != null && d.isBefore(di)) dataOk = false;
                    if (df != null && d.isAfter(df))  dataOk = false;
                } catch (Exception ex) {
                    dataOk = false;
                }
                return nomeOk && dataOk;
            }).collect(Collectors.toList())
        );
    }

    @FXML
    private void handleLimparFiltroHistorico() {
        filtroHistoricoNome.clear();
        filtroHistoricoDataInicio.setValue(null);
        filtroHistoricoDataFim.setValue(null);
    }

    @FXML
    private void handleExportarHistoricoCsv() {
        if (dadosTabelaHistorico.isEmpty()) {
            AlertUtil.showWarningToast("A tabela de histórico está vazia.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Histórico de Consumo");
        fc.setInitialFileName("Relatorio_Consumo_Insumos.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV (*.csv)", "*.csv"));
        File file = fc.showSaveDialog(tabelaEstoque.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
            w.write("\uFEFF");
            w.println("Data;Item Consumido;Qtd.;Unidade;Destino;Safra");
            for (ConsumoHistoricoInfo info : dadosTabelaHistorico) {
                w.printf(Locale.US, "%s;\"%s\";%.2f;\"%s\";\"%s\";\"%s\"%n",
                    info.getData(),
                    info.getItemNome().replace("\"", "\"\""),
                    info.getQuantidadeConsumida(),
                    info.getUnidade().replace("\"", "\"\""),
                    info.getDescricaoAtividade().replace("\"", "\"\""),
                    info.getSafraDestino().replace("\"", "\"\""));
            }
            AlertUtil.showSuccessToast("CSV exportado: " + file.getName());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Erro ao exportar CSV de histórico.", e);
            AlertUtil.showError("Erro ao Exportar", "Não foi possível gerar o arquivo: " + e.getMessage());
        }
    }

    @FXML
    private void handleAdicionarItem() {
        Dialog<Pair<CompraInfo, Boolean>> dialog = new Dialog<>();
        dialog.setTitle("Adicionar Item ao Estoque");
        dialog.setHeaderText("Preencha os dados da entrada.\nSe o item já existir, os valores serão somados (custo médio).");
        dialog.setResizable(true);

        ButtonType btnAdicionar = new ButtonType("Adicionar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnAdicionar, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField           = new TextField();      nomeField.setPromptText("Ex: Semente de Milho");
        TextField qtdField            = new TextField();      qtdField.setPromptText("Ex: 50.0");
        TextField unidadeField        = new TextField();      unidadeField.setPromptText("Ex: Sacos");
        TextField estoqueMinField     = new TextField("10.0");
        TextField valorUnitField      = new TextField();      valorUnitField.setPromptText("Ex: 150.00");
        TextField valorTotalField     = new TextField();      valorTotalField.setPromptText("Ex: 7500.00");
        TextField fornNomeField       = new TextField();      fornNomeField.setPromptText("Ex: João da Silva");
        TextField fornEmpresaField    = new TextField();      fornEmpresaField.setPromptText("Ex: Agropecuária XYZ");
        CheckBox  registrarFinCheck   = new CheckBox("Registrar no financeiro (como compra)?");
        registrarFinCheck.setSelected(true);
        ComboBox<String> categoriaCombo = new ComboBox<>(FXCollections.observableArrayList(AppConstants.CATEGORIAS_DESPESA));
        categoriaCombo.getSelectionModel().select("Insumos e Sementes");
        ComboBox<String> tipoPagCombo = new ComboBox<>(FXCollections.observableArrayList("À Vista", "A Prazo"));
        tipoPagCombo.getSelectionModel().select(0);
        Label vencLabel = new Label("1º Vencimento:");
        DatePicker vencPicker = new DatePicker(LocalDate.now().plusDays(30));
        UiUtil.configureDatePickerBr(vencPicker);
        Label parcelasLabel = new Label("Parcelas:");
        Spinner<Integer> parcelasSpinner = new Spinner<>(1, 24, 1);
        parcelasSpinner.setEditable(true);

        grid.add(new Label("Nome:"), 0, 0);                  grid.add(nomeField, 1, 0);
        grid.add(new Label("Quantidade:"), 0, 1);            grid.add(qtdField, 1, 1);
        grid.add(new Label("Unidade:"), 0, 2);               grid.add(unidadeField, 1, 2);
        grid.add(new Label("Estoque Mínimo:"), 0, 3);        grid.add(estoqueMinField, 1, 3);
        grid.add(new Label("Valor Unitário (R$):"), 0, 4);   grid.add(valorUnitField, 1, 4);
        grid.add(new Label("Valor Total (R$):"), 0, 5);      grid.add(valorTotalField, 1, 5);
        grid.add(new Label("Fornecedor (Nome):"), 0, 6);     grid.add(fornNomeField, 1, 6);
        grid.add(new Label("Fornecedor (Empresa):"), 0, 7);  grid.add(fornEmpresaField, 1, 7);
        grid.add(registrarFinCheck, 0, 8, 2, 1);
        grid.add(new Label("Categoria:"), 0, 9);             grid.add(categoriaCombo, 1, 9);
        grid.add(new Label("Tipo de Pagamento:"), 0, 10);    grid.add(tipoPagCombo, 1, 10);
        grid.add(vencLabel, 0, 11);                          grid.add(vencPicker, 1, 11);
        grid.add(parcelasLabel, 0, 12);                      grid.add(parcelasSpinner, 1, 12);

        qtdField.textProperty().addListener((o, ov, nv) -> calcularTotal(qtdField, valorUnitField, valorTotalField));
        valorUnitField.textProperty().addListener((o, ov, nv) -> calcularTotal(qtdField, valorUnitField, valorTotalField));
        valorTotalField.textProperty().addListener((o, ov, nv) -> calcularUnitario(qtdField, valorUnitField, valorTotalField));

        vencLabel.setVisible(false); vencLabel.setManaged(false);
        vencPicker.setVisible(false); vencPicker.setManaged(false);
        parcelasLabel.setVisible(false); parcelasLabel.setManaged(false);
        parcelasSpinner.setVisible(false); parcelasSpinner.setManaged(false);

        Runnable toggleFin = () -> {
            boolean reg = registrarFinCheck.isSelected();
            boolean aPrazo = "A Prazo".equals(tipoPagCombo.getValue()) && reg;
            categoriaCombo.setDisable(!reg);
            tipoPagCombo.setDisable(!reg);
            vencLabel.setVisible(aPrazo); vencLabel.setManaged(aPrazo);
            vencPicker.setVisible(aPrazo); vencPicker.setManaged(aPrazo);
            parcelasLabel.setVisible(aPrazo); parcelasLabel.setManaged(aPrazo);
            parcelasSpinner.setVisible(aPrazo); parcelasSpinner.setManaged(aPrazo);
        };
        tipoPagCombo.valueProperty().addListener((o, ov, nv) -> toggleFin.run());
        registrarFinCheck.selectedProperty().addListener((o, ov, nv) -> toggleFin.run());

        ScrollPane sp = new ScrollPane(grid);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        sp.setPrefHeight(460);
        dialog.getDialogPane().setContent(sp);
        AlertUtil.setDialogIcon(dialog);

        Node btnNode = dialog.getDialogPane().lookupButton(btnAdicionar);
        btnNode.setDisable(true);
        Runnable validar = () -> {
            boolean ok;
            try {
                double qtd = NumberParser.parseMoney(qtdField.getText());
                double total = NumberParser.parseMoneyOrZero(valorTotalField.getText());
                double estMin = NumberParser.parseMoneyOrZero(estoqueMinField.getText());
                ok = !nomeField.getText().isBlank()
                  && !unidadeField.getText().isBlank()
                  && qtd > 0
                  && estMin >= 0
                  && (registrarFinCheck.isSelected() ? total > 0 : total >= 0);
            } catch (NumberFormatException e) { ok = false; }
            btnNode.setDisable(!ok);
        };
        nomeField.textProperty().addListener((o, ov, nv) -> validar.run());
        unidadeField.textProperty().addListener((o, ov, nv) -> validar.run());
        qtdField.textProperty().addListener((o, ov, nv) -> validar.run());
        estoqueMinField.textProperty().addListener((o, ov, nv) -> validar.run());
        valorTotalField.textProperty().addListener((o, ov, nv) -> validar.run());
        registrarFinCheck.selectedProperty().addListener((o, ov, nv) -> validar.run());
        validar.run();

        dialog.setResultConverter(btn -> {
            if (btn != btnAdicionar) return null;
            try {
                double qtd = NumberParser.parseMoney(qtdField.getText());
                double unit = NumberParser.parseMoneyOrZero(valorUnitField.getText());
                double total = NumberParser.parseMoneyOrZero(valorTotalField.getText());
                double estMin = NumberParser.parseMoneyOrZero(estoqueMinField.getText());
                EstoqueItem item = new EstoqueItem(
                    nomeField.getText().trim(), qtd, unidadeField.getText().trim(),
                    unit, total, fornNomeField.getText().trim(), fornEmpresaField.getText().trim(),
                    null, estMin
                );
                return new Pair<>(
                    new CompraInfo(item, tipoPagCombo.getValue(), vencPicker.getValue(),
                        parcelasSpinner.getValue(), categoriaCombo.getValue()),
                    registrarFinCheck.isSelected());
            } catch (NumberFormatException e) {
                AlertUtil.showError("Erro de Formato", "Valores de quantidade ou R$ inválidos.");
                return null;
            }
        });

        dialog.showAndWait().ifPresent(pair -> {
            try {
                CompraInfo info = pair.getKey();
                boolean registrar = pair.getValue();
                operacoesService.registrarCompraEstoque(
                    info.item, registrar, info.tipoPagamento, info.dataVencimento,
                    info.parcelas, info.categoria);

                carregarDadosMestres();
                MainViewController.refreshSidebarBadges();
                if (registrar) {
                    AlertUtil.showSuccessToast(
                        "À Vista".equals(info.tipoPagamento)
                            ? "Compra à vista registrada no estoque e financeiro."
                            : "Compra a prazo registrada (" + info.parcelas + "x em Contas a Pagar).");
                } else {
                    AlertUtil.showSuccessToast("Item adicionado ao estoque.");
                }
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao adicionar item ao estoque.", e);
                AlertUtil.showError("Erro de Banco de Dados", e.getMessage());
            }
        });
    }

    @FXML
    private void handleVenderItem() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        if (sel == null) { AlertUtil.showError("Nenhuma Seleção", "Selecione um item para vender."); return; }

        Dialog<VendaInfo> dialog = new Dialog<>();
        dialog.setTitle("Vender Item");
        dialog.setHeaderText("Item: " + sel.getItemNome() + " (Disponível: " + sel.getQuantidade() + " " + sel.getUnidade() + ")");
        dialog.setResizable(true);

        ButtonType btnVender = new ButtonType("Vender", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnVender, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField qtdField = new TextField("1.0");
        Button btnMax = new Button("MAX");
        btnMax.setOnAction(e -> qtdField.setText(String.format(Locale.US, "%.2f", sel.getQuantidade())));
        HBox qtdBox = new HBox(5, qtdField, btnMax);
        qtdBox.setAlignment(Pos.CENTER_LEFT);

        TextField precoField = new TextField(String.format(Locale.US, "%.2f", sel.getValorUnitario()));
        Label lblTotal = new Label("Total da Venda: R$ 0,00");
        ComboBox<String> tipoPagCombo = new ComboBox<>(FXCollections.observableArrayList("À Vista", "A Prazo"));
        tipoPagCombo.getSelectionModel().select(0);
        Label vencLabel = new Label("1º Vencimento:");
        DatePicker vencPicker = new DatePicker(LocalDate.now().plusDays(30));
        UiUtil.configureDatePickerBr(vencPicker);
        Label parcelasLabel = new Label("Parcelas:");
        Spinner<Integer> parcelasSpinner = new Spinner<>(1, 24, 1);
        parcelasSpinner.setEditable(true);
        TextField clienteNomeField    = new TextField(); clienteNomeField.setPromptText("Cliente (opcional)");
        TextField clienteEmpresaField = new TextField(); clienteEmpresaField.setPromptText("Empresa do cliente");

        vencLabel.setVisible(false); vencLabel.setManaged(false);
        vencPicker.setVisible(false); vencPicker.setManaged(false);
        parcelasLabel.setVisible(false); parcelasLabel.setManaged(false);
        parcelasSpinner.setVisible(false); parcelasSpinner.setManaged(false);

        tipoPagCombo.valueProperty().addListener((o, ov, nv) -> {
            boolean ap = "A Prazo".equals(nv);
            vencLabel.setVisible(ap); vencLabel.setManaged(ap);
            vencPicker.setVisible(ap); vencPicker.setManaged(ap);
            parcelasLabel.setVisible(ap); parcelasLabel.setManaged(ap);
            parcelasSpinner.setVisible(ap); parcelasSpinner.setManaged(ap);
        });

        grid.add(new Label("Quantidade:"), 0, 0);         grid.add(qtdBox, 1, 0);
        grid.add(new Label("Preço unitário (R$):"), 0, 1); grid.add(precoField, 1, 1);
        grid.add(new Label("Recebimento:"), 0, 2);        grid.add(tipoPagCombo, 1, 2);
        grid.add(vencLabel, 0, 3);                        grid.add(vencPicker, 1, 3);
        grid.add(parcelasLabel, 0, 4);                    grid.add(parcelasSpinner, 1, 4);
        grid.add(new Label("Cliente (Nome):"), 0, 5);     grid.add(clienteNomeField, 1, 5);
        grid.add(new Label("Cliente (Empresa):"), 0, 6);  grid.add(clienteEmpresaField, 1, 6);
        grid.add(lblTotal, 1, 7);

        Node btnNode = dialog.getDialogPane().lookupButton(btnVender);
        btnNode.setDisable(true);
        Runnable validar = () -> {
            boolean ok;
            try {
                double qtd = NumberParser.parseMoney(qtdField.getText());
                double preco = NumberParser.parseMoney(precoField.getText());
                boolean vencOk = !"A Prazo".equals(tipoPagCombo.getValue()) || vencPicker.getValue() != null;
                ok = qtd > 0 && qtd <= sel.getQuantidade() && preco >= 0 && vencOk;
                lblTotal.setText("Total da Venda: " + NumberParser.formatCurrency(qtd * preco));
            } catch (NumberFormatException e) { ok = false; lblTotal.setText("Total: ---"); }
            btnNode.setDisable(!ok);
        };
        qtdField.textProperty().addListener((o, ov, nv) -> validar.run());
        precoField.textProperty().addListener((o, ov, nv) -> validar.run());
        tipoPagCombo.valueProperty().addListener((o, ov, nv) -> validar.run());
        vencPicker.valueProperty().addListener((o, ov, nv) -> validar.run());
        validar.run();

        ScrollPane sp = new ScrollPane(grid);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        sp.setPrefHeight(420);
        dialog.getDialogPane().setContent(sp);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(btn -> {
            if (btn != btnVender) return null;
            try {
                return new VendaInfo(
                    NumberParser.parseMoney(qtdField.getText()),
                    NumberParser.parseMoney(precoField.getText()),
                    tipoPagCombo.getValue(),
                    vencPicker.getValue(),
                    parcelasSpinner.getValue(),
                    clienteNomeField.getText().trim(),
                    clienteEmpresaField.getText().trim());
            } catch (NumberFormatException e) {
                AlertUtil.showError("Erro", "Valores inválidos."); return null;
            }
        });

        dialog.showAndWait().ifPresent(v -> {
            try {
                operacoesService.registrarVendaEstoque(
                    sel, v.qtd, v.preco, v.tipo, v.vencimento, v.parcelas,
                    v.clienteNome, v.clienteEmpresa);
                carregarDadosMestres();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast(
                    "À Vista".equals(v.tipo)
                        ? "Venda à vista registrada no caixa."
                        : "Venda a prazo registrada (" + v.parcelas + "x em Contas a Receber).");
            } catch (IllegalStateException e) {
                AlertUtil.showError("Estoque Insuficiente", e.getMessage());
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao registrar venda.", e);
                AlertUtil.showError("Erro de Banco de Dados", e.getMessage());
            }
        });
    }

    @FXML
    private void handleConsumirItem() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        if (sel == null) { AlertUtil.showError("Nenhuma Seleção", "Selecione um item para consumir."); return; }

        Dialog<Pair<Double, String>> dialog = new Dialog<>();
        dialog.setTitle("Consumir Item (Uso Interno)");
        dialog.setHeaderText("Item: " + sel.getItemNome() + " (Disponível: " + sel.getQuantidade() + " " + sel.getUnidade() + ")");

        ButtonType btnConsumir = new ButtonType("Consumir", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnConsumir, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField qtdField  = new TextField("1.0");
        TextField descField = new TextField(); descField.setPromptText("Ex: Manutenção do trator");

        grid.add(new Label("Quantidade:"), 0, 0); grid.add(qtdField, 1, 0);
        grid.add(new Label("Descrição:"),   0, 1); grid.add(descField, 1, 1);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(btn -> {
            if (btn != btnConsumir) return null;
            try {
                double qtd = NumberParser.parseMoney(qtdField.getText());
                String desc = descField.getText().trim();
                if (qtd <= 0) { AlertUtil.showError("Valor Inválido", "Quantidade deve ser positiva."); return null; }
                if (desc.isEmpty()) { AlertUtil.showError("Obrigatório", "Informe uma descrição de uso."); return null; }
                if (qtd > sel.getQuantidade()) { AlertUtil.showError("Estoque Insuficiente", "Disponível: " + sel.getQuantidade()); return null; }
                return new Pair<>(qtd, desc);
            } catch (NumberFormatException e) {
                AlertUtil.showError("Erro de Formato", "Quantidade inválida."); return null;
            }
        });

        dialog.showAndWait().ifPresent(pair -> {
            try {
                operacoesService.registrarConsumoInterno(sel, pair.getKey(), pair.getValue());
                carregarDadosMestres();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Consumo registrado no histórico.");
            } catch (IllegalStateException e) {
                AlertUtil.showError("Estoque Insuficiente", e.getMessage());
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao consumir item.", e);
                AlertUtil.showError("Erro de Banco de Dados", e.getMessage());
            }
        });
    }

    @FXML
    private void handleEditarItem() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        if (sel == null) { AlertUtil.showError("Nenhuma Seleção", "Selecione um item para editar."); return; }

        Dialog<EstoqueItem> dialog = new Dialog<>();
        dialog.setTitle("Editar Item");
        dialog.setHeaderText("Editar: " + sel.getItemNome());

        ButtonType btnSalvar = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnSalvar, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        TextField nomeField        = new TextField(sel.getItemNome());
        TextField unidField        = new TextField(sel.getUnidade());
        TextField estoqueMinField  = new TextField(String.format(Locale.US, "%.2f", sel.getEstoqueMinimo()));
        TextField fornNomeField    = new TextField(sel.getFornecedorNome() != null ? sel.getFornecedorNome() : "");
        TextField fornEmpresaField = new TextField(sel.getFornecedorEmpresa() != null ? sel.getFornecedorEmpresa() : "");

        grid.add(new Label("Nome:"), 0, 0);                  grid.add(nomeField, 1, 0);
        grid.add(new Label("Unidade:"), 0, 1);               grid.add(unidField, 1, 1);
        grid.add(new Label("Estoque Mínimo:"), 0, 2);        grid.add(estoqueMinField, 1, 2);
        grid.add(new Label("Fornecedor (Nome):"), 0, 3);     grid.add(fornNomeField, 1, 3);
        grid.add(new Label("Fornecedor (Empresa):"), 0, 4);  grid.add(fornEmpresaField, 1, 4);

        dialog.getDialogPane().setContent(grid);
        AlertUtil.setDialogIcon(dialog);

        dialog.setResultConverter(btn -> {
            if (btn != btnSalvar) return null;
            try {
                double estMin = NumberParser.parseMoneyOrZero(estoqueMinField.getText());
                return new EstoqueItem(
                    nomeField.getText().trim(), 0, unidField.getText().trim(), 0, 0,
                    fornNomeField.getText().trim(), fornEmpresaField.getText().trim(),
                    sel.getSafraOrigemId(), estMin);
            } catch (NumberFormatException e) {
                AlertUtil.showError("Erro de Formato", "Estoque mínimo inválido.");
                return null;
            }
        });

        dialog.showAndWait().ifPresent(item -> {
            try {
                estoqueDAO.updateEstoqueItem(sel.getId(), item.getItemNome(), item.getUnidade(),
                    item.getFornecedorNome(), item.getFornecedorEmpresa(), item.getEstoqueMinimo());
                carregarDadosMestres();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Item atualizado.");
            } catch (SQLException e) {
                LOG.log(Level.SEVERE, "Erro ao editar item.", e);
                AlertUtil.showError("Erro de Banco de Dados", e.getMessage());
            }
        });
    }

    @FXML
    private void handleRemoverItem() {
        EstoqueItem sel = tabelaEstoque.getSelectionModel().getSelectedItem();
        if (sel == null) { AlertUtil.showError("Nenhuma Seleção", "Selecione um item para remover."); return; }
        if (!AlertUtil.showConfirmation("Confirmar Remoção",
            "Remover '" + sel.getItemNome() + "'? Esta ação não lança transação financeira.")) return;
        try {
            if (estoqueDAO.removerItem(sel.getId())) {
                carregarDadosMestres();
                MainViewController.refreshSidebarBadges();
                AlertUtil.showSuccessToast("Item removido do estoque.");
            }
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Erro ao remover item de estoque.", e);
            AlertUtil.showError("Erro de Banco de Dados", e.getMessage());
        }
    }

    private void calcularTotal(TextField qtdF, TextField unitF, TextField totalF) {
        if (isUpdating) return; isUpdating = true;
        try {
            double q = NumberParser.parseMoney(qtdF.getText());
            double u = NumberParser.parseMoney(unitF.getText());
            if (q > 0 && u > 0) totalF.setText(String.format(Locale.US, "%.2f", q * u));
        } catch (NumberFormatException ignored) {}
        isUpdating = false;
    }

    private void calcularUnitario(TextField qtdF, TextField unitF, TextField totalF) {
        if (isUpdating) return; isUpdating = true;
        try {
            double q = NumberParser.parseMoney(qtdF.getText());
            double t = NumberParser.parseMoney(totalF.getText());
            if (q > 0 && t > 0) unitF.setText(String.format(Locale.US, "%.2f", t / q));
        } catch (NumberFormatException ignored) {}
        isUpdating = false;
    }

    private static class CompraInfo {
        final EstoqueItem item;
        final String tipoPagamento;
        final LocalDate dataVencimento;
        final int parcelas;
        final String categoria;
        CompraInfo(EstoqueItem i, String t, LocalDate d, int p, String c) {
            item = i; tipoPagamento = t; dataVencimento = d; parcelas = p; categoria = c;
        }
    }

    private static class VendaInfo {
        final double qtd, preco;
        final String tipo, clienteNome, clienteEmpresa;
        final LocalDate vencimento;
        final int parcelas;
        VendaInfo(double q, double p, String t, LocalDate v, int parc, String cn, String ce) {
            qtd = q; preco = p; tipo = t; vencimento = v; parcelas = parc;
            clienteNome = cn; clienteEmpresa = ce;
        }
    }
}
