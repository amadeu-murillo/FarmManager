package com.farmmanager.controller;

import com.farmmanager.model.ContaDAO;
import com.farmmanager.model.EstoqueDAO;
import com.farmmanager.service.BackupService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;
import com.farmmanager.util.UiUtil;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.time.LocalDate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Controller principal da aplicação (Shell com sidebar, badges, toast global e atalhos).
 */
public class MainViewController {

    private static final Logger LOG = AppLogger.get(MainViewController.class);
    private static final String CLASSE_BOTAO_ATIVO = "sidebar-button-selected";
    private static volatile MainViewController activeInstance;

    @FXML private StackPane rootStack;
    @FXML private StackPane contentArea;

    @FXML private Button btnDashboard;
    @FXML private Button btnContas;
    @FXML private Button btnFinanceiro;
    @FXML private Button btnSafras;
    @FXML private Button btnEstoque;
    @FXML private Button btnPatrimonio;
    @FXML private Button btnFuncionarios;
    @FXML private Button btnHistorico;
    @FXML private Button btnBackup;
    @FXML private Button btnFonteGrande;

    @FXML private Label badgeContasVencidas;
    @FXML private Label badgeEstoqueBaixo;
    @FXML private VBox  toastContainer;
    @FXML private Label lblGlobalToast;

    private final ContaDAO contaDAO = new ContaDAO();
    private final EstoqueDAO estoqueDAO = new EstoqueDAO();

    private Button botaoAtivoAtual;
    private boolean fonteGrande = false;
    private PauseTransition toastPause;
    private FadeTransition toastFade;

    @FXML
    public void initialize() {
        activeInstance = this;
        AlertUtil.setToastHandler(this::mostrarToastGlobal);

        // Atalhos globais Ctrl+1 a Ctrl+8
        rootStack.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                    if (!event.isControlDown()) return;
                    switch (event.getCode()) {
                        case DIGIT1, NUMPAD1 -> { handleShowDashboard(); event.consume(); }
                        case DIGIT2, NUMPAD2 -> { handleShowContas(); event.consume(); }
                        case DIGIT3, NUMPAD3 -> { handleShowFinanceiro(); event.consume(); }
                        case DIGIT4, NUMPAD4 -> { handleShowSafras(); event.consume(); }
                        case DIGIT5, NUMPAD5 -> { handleShowEstoque(); event.consume(); }
                        case DIGIT6, NUMPAD6 -> { handleShowPatrimonio(); event.consume(); }
                        case DIGIT7, NUMPAD7 -> { handleShowFuncionarios(); event.consume(); }
                        case DIGIT8, NUMPAD8 -> { handleShowHistoricoSafras(); event.consume(); }
                        default -> {}
                    }
                });
            }
        });

        setBotaoAtivo(btnDashboard);
        loadView("DashboardView.fxml");
        atualizarBadgesSidebar();
    }

    public static void refreshSidebarBadges() {
        MainViewController inst = activeInstance;
        if (inst != null) {
            inst.atualizarBadgesSidebar();
        }
    }

    public void atualizarBadgesSidebar() {
        AppExecutor.submit(() -> {
            try {
                int vencidas = contaDAO.getContagemContasVencidas();
                int estBaixo = estoqueDAO.getContagemItensEstoqueBaixo();
                Platform.runLater(() -> {
                    atualizarBadge(badgeContasVencidas, vencidas);
                    atualizarBadge(badgeEstoqueBaixo, estBaixo);
                });
            } catch (Exception ex) {
                LOG.log(Level.FINE, "Não foi possível atualizar badges da sidebar.", ex);
            }
        });
    }

    private void atualizarBadge(Label badge, int count) {
        if (badge == null) return;
        if (count > 0) {
            badge.setText(count > 99 ? "99+" : String.valueOf(count));
            badge.setVisible(true);
            badge.setManaged(true);
        } else {
            badge.setVisible(false);
            badge.setManaged(false);
        }
    }

    public void mostrarToastGlobal(String msg, boolean sucesso) {
        Platform.runLater(() -> {
            if (lblGlobalToast == null) return;
            if (toastPause != null) toastPause.stop();
            if (toastFade != null) toastFade.stop();

            lblGlobalToast.setText((sucesso ? "✔  " : "⚠  ") + msg);
            lblGlobalToast.getStyleClass().removeAll("toast-sucesso", "toast-aviso");
            lblGlobalToast.getStyleClass().add(sucesso ? "toast-sucesso" : "toast-aviso");
            lblGlobalToast.setOpacity(1.0);
            lblGlobalToast.setVisible(true);
            lblGlobalToast.setManaged(true);

            toastPause = new PauseTransition(Duration.seconds(3.2));
            toastPause.setOnFinished(e -> {
                toastFade = new FadeTransition(Duration.millis(450), lblGlobalToast);
                toastFade.setFromValue(1.0);
                toastFade.setToValue(0.0);
                toastFade.setOnFinished(f -> {
                    lblGlobalToast.setVisible(false);
                    lblGlobalToast.setManaged(false);
                });
                toastFade.play();
            });
            toastPause.play();
        });
    }

    private void setBotaoAtivo(Button novoBotaoAtivo) {
        if (botaoAtivoAtual != null) {
            botaoAtivoAtual.getStyleClass().remove(CLASSE_BOTAO_ATIVO);
        }
        if (novoBotaoAtivo != null) {
            novoBotaoAtivo.getStyleClass().add(CLASSE_BOTAO_ATIVO);
        }
        botaoAtivoAtual = novoBotaoAtivo;
    }

    @FXML
    public void handleShowDashboard() {
        setBotaoAtivo(btnDashboard);
        loadView("DashboardView.fxml");
    }

    @FXML
    public void handleShowContas() {
        setBotaoAtivo(btnContas);
        loadView("ContasView.fxml");
    }

    @FXML
    public void handleShowFinanceiro() {
        setBotaoAtivo(btnFinanceiro);
        loadView("FinanceiroView.fxml");
    }

    @FXML
    public void handleShowEstoque() {
        setBotaoAtivo(btnEstoque);
        loadView("EstoqueView.fxml");
    }

    @FXML
    public void handleShowPatrimonio() {
        setBotaoAtivo(btnPatrimonio);
        loadView("PatrimonioView.fxml");
    }

    @FXML
    public void handleShowFuncionarios() {
        setBotaoAtivo(btnFuncionarios);
        loadView("FuncionariosView.fxml");
    }

    @FXML
    public void handleShowSafras() {
        setBotaoAtivo(btnSafras);
        loadView("SafrasView.fxml");
    }

    @FXML
    public void handleShowHistoricoSafras() {
        setBotaoAtivo(btnHistorico);
        loadView("HistoricoSafrasView.fxml");
    }

    @FXML
    public void handleToggleFonteGrande() {
        fonteGrande = !fonteGrande;
        if (fonteGrande) {
            if (!rootStack.getStyleClass().contains("font-scale-large")) {
                rootStack.getStyleClass().add("font-scale-large");
            }
            btnFonteGrande.setText("Fonte: Grande");
            mostrarToastGlobal("Modo de fonte ampliada ativado.", true);
        } else {
            rootStack.getStyleClass().remove("font-scale-large");
            btnFonteGrande.setText("Fonte: Normal");
            mostrarToastGlobal("Modo de fonte padrão restaurado.", true);
        }
    }

    @FXML
    public void handleBackupMenu() {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Backup e Segurança dos Dados");
        dialog.setHeaderText("Gerencie cópias de segurança do banco de dados da fazenda.");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16));
        box.setPrefWidth(420);

        Label info = new Label(
            "Backups automáticos diários são salvos em:\n" +
            BackupService.getAutoBackupDir().getAbsolutePath());
        info.setWrapText(true);
        info.getStyleClass().add("summary-label");

        Button btnCriar = new Button("💾  Criar Backup Agora (escolher local)");
        btnCriar.setMaxWidth(Double.MAX_VALUE);
        btnCriar.getStyleClass().addAll("module-button", "success");
        btnCriar.setOnAction(e -> executarCriarBackup());

        Button btnRestaurar = new Button("♻  Restaurar a partir de um Backup");
        btnRestaurar.setMaxWidth(Double.MAX_VALUE);
        btnRestaurar.getStyleClass().addAll("module-button", "warning");
        btnRestaurar.setOnAction(e -> {
            if (executarRestaurarBackup()) {
                dialog.close();
            }
        });

        Button btnAbrirPasta = new Button("📂  Abrir Pasta de Backups Automáticos");
        btnAbrirPasta.setMaxWidth(Double.MAX_VALUE);
        btnAbrirPasta.getStyleClass().addAll("module-button", "secondary");
        btnAbrirPasta.setOnAction(e -> abrirPastaBackups());

        box.getChildren().addAll(info, btnCriar, btnRestaurar, btnAbrirPasta);
        dialog.getDialogPane().setContent(box);
        AlertUtil.setDialogIcon(dialog);
        dialog.showAndWait();
    }

    private void executarCriarBackup() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar Backup do Banco de Dados");
        fc.setInitialFileName("fazenda_backup_" + LocalDate.now() + ".db");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Banco SQLite (*.db)", "*.db"));
        File destino = fc.showSaveDialog(contentArea.getScene().getWindow());
        if (destino == null) return;

        try {
            BackupService.criarBackup(destino);
            AlertUtil.showSuccessToast("Backup salvo com sucesso: " + destino.getName());
        } catch (Exception ex) {
            LOG.log(Level.SEVERE, "Erro ao criar backup.", ex);
            AlertUtil.showError("Erro no Backup", "Não foi possível criar o backup: " + ex.getMessage());
        }
    }

    private boolean executarRestaurarBackup() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Selecionar Arquivo de Backup para Restaurar");
        File dir = BackupService.getAutoBackupDir();
        if (dir.exists()) {
            fc.setInitialDirectory(dir);
        }
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Banco SQLite (*.db)", "*.db"));
        File origem = fc.showOpenDialog(contentArea.getScene().getWindow());
        if (origem == null) return false;

        boolean confirmar = AlertUtil.showConfirmation("Confirmar Restauração",
            "Tem certeza que deseja restaurar os dados de:\n" + origem.getName() +
            "\n\nUma cópia preventiva do estado atual será salva antes da restauração.");
        if (!confirmar) return false;

        try {
            BackupService.restaurarBackup(origem);
            AlertUtil.showSuccessToast("Backup restaurado com sucesso.");
            handleShowDashboard();
            return true;
        } catch (Exception ex) {
            LOG.log(Level.SEVERE, "Erro ao restaurar backup.", ex);
            AlertUtil.showError("Erro na Restauração",
                "Não foi possível restaurar o backup: " + ex.getMessage());
            return false;
        }
    }

    private void abrirPastaBackups() {
        File dir = BackupService.getAutoBackupDir();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir);
            } else {
                AlertUtil.showInfo("Pasta de Backups", dir.getAbsolutePath());
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Não foi possível abrir pasta de backups.", ex);
            AlertUtil.showInfo("Pasta de Backups", dir.getAbsolutePath());
        }
    }

    private void loadView(String fxmlFileName) {
        try {
            URL fxmlUrl = getClass().getResource("/com/farmmanager/" + fxmlFileName);
            if (fxmlUrl == null) {
                throw new IOException("Não foi possível encontrar o FXML: " + fxmlFileName);
            }

            FXMLLoader loader = new FXMLLoader(fxmlUrl);
            Node view = loader.load();

            Object controller = loader.getController();
            if (controller instanceof DashboardController) {
                ((DashboardController) controller).setMainViewController(this);
            }

            contentArea.getChildren().setAll(view);
            UiUtil.fadeIn(view);
            atualizarBadgesSidebar();

        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Erro ao carregar módulo: " + fxmlFileName, e);
            AlertUtil.showError("Erro ao Carregar Tela", "Não foi possível carregar o módulo: " + fxmlFileName);
        }
    }
}
