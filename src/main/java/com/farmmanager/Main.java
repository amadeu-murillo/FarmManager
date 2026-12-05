package com.farmmanager;

import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppExecutor;
import com.farmmanager.util.AppLogger;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.logging.Logger;

/**
 * Ponto de entrada da aplicação.
 *
 * Responsabilidades:
 * 1. Garantir instância única via ServerSocket (porta definida em AppConstants).
 * 2. Registrar ShutdownHook para liberar o socket e encerrar o ExecutorService.
 * 3. Delegar a inicialização ao JavaFX (App.main).
 */
public class Main {

    private static final Logger LOG = AppLogger.get(Main.class);
    private static ServerSocket lockSocket;

    public static void main(String[] args) {
        try {
            lockSocket = new ServerSocket(AppConstants.LOCK_PORT);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    if (lockSocket != null && !lockSocket.isClosed()) {
                        lockSocket.close();
                    }
                } catch (IOException e) {
                    // silencioso — encerramento
                }
                AppExecutor.shutdown();
                LOG.info("FarmManager encerrado.");
            }, "shutdown-hook"));

            LOG.info("Lock adquirido. Iniciando FarmManager...");
            App.main(args);

        } catch (IOException e) {
            LOG.warning("FarmManager já está em execução. Encerrando segunda instância.");
            System.exit(0);
        }
    }
}
