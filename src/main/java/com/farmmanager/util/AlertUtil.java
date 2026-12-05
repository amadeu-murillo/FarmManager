package com.farmmanager.util;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.net.URL;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Utilitário para exibir diálogos estilizados e notificações Toast globais.
 */
public final class AlertUtil {

    private static final Logger LOG = AppLogger.get(AlertUtil.class);
    private static Image APP_ICON;
    private static volatile BiConsumer<String, Boolean> toastHandler;

    private AlertUtil() {}

    /** Carrega o ícone uma vez na inicialização (App.start). */
    public static void loadAppIcon() {
        try {
            APP_ICON = new Image(
                AlertUtil.class.getResourceAsStream("/com/farmmanager/logo.png"));
        } catch (Exception e) {
            LOG.warning("Ícone 'logo.png' não encontrado para os diálogos.");
        }
    }

    public static void setToastHandler(BiConsumer<String, Boolean> handler) {
        toastHandler = handler;
    }

    public static void showSuccessToast(String message) {
        BiConsumer<String, Boolean> handler = toastHandler;
        if (handler != null) {
            handler.accept(message, true);
        } else {
            showInfo("Sucesso", message);
        }
    }

    public static void showWarningToast(String message) {
        BiConsumer<String, Boolean> handler = toastHandler;
        if (handler != null) {
            handler.accept(message, false);
        } else {
            showInfo("Aviso", message);
        }
    }

    /** Aplica o ícone e o stylesheet da aplicação a qualquer Dialog/Alert. */
    public static void setDialogIcon(Dialog<?> dialog) {
        if (dialog == null) return;
        try {
            URL cssUrl = AlertUtil.class.getResource("/com/farmmanager/styles.css");
            if (cssUrl != null) {
                String css = cssUrl.toExternalForm();
                if (!dialog.getDialogPane().getStylesheets().contains(css)) {
                    dialog.getDialogPane().getStylesheets().add(css);
                }
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "Não foi possível aplicar CSS ao diálogo.", e);
        }
        if (APP_ICON == null) return;
        try {
            Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
            if (!stage.getIcons().contains(APP_ICON)) {
                stage.getIcons().add(APP_ICON);
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "Não foi possível aplicar ícone ao diálogo.", e);
        }
    }

    public static void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        setDialogIcon(alert);
        alert.showAndWait();
    }

    public static void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        setDialogIcon(alert);
        alert.showAndWait();
    }

    /**
     * Diálogo de confirmação.
     * @return true se o usuário confirmou.
     */
    public static boolean showConfirmation(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        setDialogIcon(alert);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }
}
