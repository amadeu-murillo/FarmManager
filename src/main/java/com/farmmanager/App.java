package com.farmmanager;

import com.farmmanager.model.Database;
import com.farmmanager.service.BackupService;
import com.farmmanager.util.AlertUtil;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Classe principal do JavaFX.
 *
 * Ordem de inicialização:
 * 1. Carrega ícone da aplicação.
 * 2. Inicializa banco de dados e aplica migrações.
 * 3. Agenda backup automático diário em background.
 * 4. Carrega a cena principal maximizada.
 */
public class App extends Application {

    private static final Logger LOG = AppLogger.get(App.class);
    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws IOException {
        primaryStage = stage;

        AlertUtil.loadAppIcon();

        try {
            Database.initDb();
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Falha fatal ao inicializar banco de dados.", e);
            AlertUtil.showError("Erro de Banco de Dados",
                "Não foi possível criar ou conectar ao banco de dados em:\n" + Database.getDbPath() +
                "\n\nVerifique as permissões de escrita na pasta do usuário.\n\nErro: " + e.getMessage());
            Platform.exit();
            System.exit(1);
            return;
        }

        AppExecutor.submit(() -> {
            try {
                BackupService.criarBackupAutomatico();
            } catch (Exception ex) {
                LOG.log(Level.WARNING, "Falha ao executar backup automático diário.", ex);
            }
        });

        URL fxmlUrl = getClass().getResource("/com/farmmanager/MainView.fxml");
        if (fxmlUrl == null) {
            LOG.severe("MainView.fxml não encontrado.");
            return;
        }

        Parent root = FXMLLoader.load(fxmlUrl);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(root, bounds.getWidth(), bounds.getHeight());

        URL cssUrl = getClass().getResource("/com/farmmanager/styles.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        } else {
            LOG.warning("styles.css não encontrado.");
        }

        stage.setTitle("FarmManager — Sistema de Gestão de Fazenda");
        stage.setScene(scene);

        try {
            Image icon = new Image(
                getClass().getResourceAsStream("/com/farmmanager/logo.png"));
            stage.getIcons().add(icon);
        } catch (Exception e) {
            LOG.warning("Ícone logo.png não carregado: " + e.getMessage());
        }

        stage.setMaximized(true);
        stage.show();
    }

    public static Stage getPrimaryStage() { return primaryStage; }

    public static void focusStage() {
        if (primaryStage != null) {
            Platform.runLater(() -> {
                primaryStage.toFront();
                primaryStage.requestFocus();
            });
        }
    }

    public static void main(String[] args) { launch(args); }
}
