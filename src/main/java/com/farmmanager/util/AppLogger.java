package com.farmmanager.util;

import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Fábrica centralizada de loggers.
 * Usa java.util.logging (sem dependência extra).
 * Grava no console E em arquivo ~/farmmanager.log.
 */
public final class AppLogger {

    private static final String LOG_FILE =
        System.getProperty("user.home") + "/farmmanager.log";

    private static FileHandler fileHandler;

    static {
        try {
            fileHandler = new FileHandler(LOG_FILE, /* append= */ true);
            fileHandler.setFormatter(new SimpleFormatter());
            fileHandler.setLevel(Level.ALL);
        } catch (Exception e) {
            System.err.println("Aviso: não foi possível criar arquivo de log: " + e.getMessage());
        }
    }

    private AppLogger() {}

    /**
     * Retorna um Logger configurado para a classe informada.
     */
    public static Logger get(Class<?> clazz) {
        Logger logger = Logger.getLogger(clazz.getName());
        logger.setLevel(Level.ALL);

        // Evita adicionar handlers duplicados se o método for chamado várias vezes
        if (logger.getHandlers().length == 0) {
            ConsoleHandler ch = new ConsoleHandler();
            ch.setLevel(Level.WARNING);
            logger.addHandler(ch);

            if (fileHandler != null) {
                logger.addHandler(fileHandler);
            }
            logger.setUseParentHandlers(false);
        }
        return logger;
    }
}
