package com.farmmanager.util;

import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Helpers reutilizáveis de UX para células de tabelas, badges de status,
 * DatePickers em padrão brasileiro, duplo clique e transições suaves.
 */
public final class UiUtil {

    private static final DateTimeFormatter BR_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private UiUtil() {}

    public static <T> TableCell<T, String> dateCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(DateTimeUtil.formatBrDate(item));
                    setAlignment(Pos.CENTER);
                }
            }
        };
    }

    public static <T> TableCell<T, String> dateTimeCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(DateTimeUtil.formatBrDateTime(item));
                    setAlignment(Pos.CENTER);
                }
            }
        };
    }

    public static <T> TableCell<T, String> statusBadgeCell(Function<T, String> labelFn,
                                                             Function<T, String> cssClassFn) {
        return new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    return;
                }
                T rowItem = getTableRow().getItem();
                String text = labelFn.apply(rowItem);
                String cssClass = cssClassFn.apply(rowItem);
                if (text == null || text.isBlank()) {
                    setGraphic(null);
                    return;
                }
                badge.setText(text);
                badge.getStyleClass().removeAll("badge-ativo", "badge-atencao", "badge-inativo", "badge-neutro");
                if (cssClass != null && !cssClass.isBlank()) {
                    badge.getStyleClass().add(cssClass);
                }
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        };
    }

    public static void configureDatePickerBr(DatePicker picker) {
        if (picker == null) return;
        picker.setPromptText("dd/mm/aaaa");
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date != null ? BR_FMT.format(date) : "";
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) return null;
                String trimmed = text.trim();
                try {
                    return LocalDate.parse(trimmed, BR_FMT);
                } catch (DateTimeParseException e1) {
                    try {
                        return LocalDate.parse(trimmed, ISO_FMT);
                    } catch (DateTimeParseException e2) {
                        return null;
                    }
                }
            }
        });
    }

    public static <T> void installDoubleClick(TableView<T> table, Consumer<T> action) {
        if (table == null || action == null) return;
        table.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                T selected = table.getSelectionModel().getSelectedItem();
                if (selected != null) {
                    action.accept(selected);
                }
            }
        });
    }

    public static void fadeIn(Node node) {
        if (node == null) return;
        node.setOpacity(0.0);
        FadeTransition ft = new FadeTransition(Duration.millis(150), node);
        ft.setFromValue(0.0);
        ft.setToValue(1.0);
        ft.play();
    }
}
