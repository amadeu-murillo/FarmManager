package com.farmmanager.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * ExecutorService compartilhado para tasks em background.
 *
 * Substitui os "new Thread(task).start()" espalhados pelos controllers,
 * adicionando:
 *  - Threads daemon (morrem com a JVM — sem travar o shutdown)
 *  - Nomes descritivos para debugging
 *  - Pool de tamanho controlado (evita criar threads ilimitadas)
 */
public final class AppExecutor {

    private static final Logger LOG = AppLogger.get(AppExecutor.class);

    private static final ExecutorService EXECUTOR =
        Executors.newCachedThreadPool(new DaemonThreadFactory("farmmanager-bg"));

    private AppExecutor() {}

    /**
     * Submete uma task para execução em background.
     * Use sempre no lugar de "new Thread(task).start()".
     */
    public static void submit(Runnable task) {
        EXECUTOR.submit(task);
    }

    /**
     * Desliga o executor ordenadamente.
     * Chamado pelo ShutdownHook em Main.java.
     */
    public static void shutdown() {
        EXECUTOR.shutdown();
        LOG.info("AppExecutor encerrado.");
    }

    // --- ThreadFactory interna ---

    private static final class DaemonThreadFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        DaemonThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, prefix + "-" + counter.getAndIncrement());
            t.setDaemon(true);        // morre com a JVM
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        }
    }
}
