package com.farmmanager.service;

import com.farmmanager.model.Database;
import com.farmmanager.util.AppLogger;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Serviço de backup seguro (via VACUUM INTO) e restauração do banco SQLite.
 */
public final class BackupService {

    private static final Logger LOG = AppLogger.get(BackupService.class);
    private static final int MAX_AUTO_BACKUPS = 14;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private BackupService() {}

    public static File getAutoBackupDir() {
        return new File(System.getProperty("user.home"), "FarmManagerBackups");
    }

    /**
     * Cria uma cópia consistente do banco de dados atual usando VACUUM INTO.
     */
    public static void criarBackup(File destino) throws SQLException, IOException {
        if (destino == null) {
            throw new IllegalArgumentException("Arquivo de destino não informado.");
        }
        File atual = new File(Database.getDbPath());
        if (atual.exists() && destino.getCanonicalPath().equals(atual.getCanonicalPath())) {
            throw new IOException("O destino do backup não pode ser o próprio arquivo do banco ativo.");
        }

        File parent = destino.getParentFile();
        if (parent != null) {
            Files.createDirectories(parent.toPath());
        }
        Files.deleteIfExists(destino.toPath());

        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, destino.getAbsolutePath());
            ps.execute();
        }
        LOG.info("Backup criado com sucesso em: " + destino.getAbsolutePath());
    }

    /**
     * Cria um backup automático diário (se ainda não existir hoje)
     * e mantém apenas os últimos 14 arquivos automáticos.
     */
    public static File criarBackupAutomatico() throws SQLException, IOException {
        File dir = getAutoBackupDir();
        Files.createDirectories(dir.toPath());

        String nomeHoje = "fazenda_backup_" + LocalDate.now() + ".db";
        File arquivoHoje = new File(dir, nomeHoje);
        if (!arquivoHoje.exists()) {
            criarBackup(arquivoHoje);
        }

        File[] backups = dir.listFiles((d, name) ->
            name.startsWith("fazenda_backup_") && name.endsWith(".db"));
        if (backups != null && backups.length > MAX_AUTO_BACKUPS) {
            Arrays.sort(backups, Comparator.comparing(File::getName).reversed());
            for (int i = MAX_AUTO_BACKUPS; i < backups.length; i++) {
                Files.deleteIfExists(backups[i].toPath());
            }
        }
        return arquivoHoje;
    }

    /**
     * Restaura um backup SQLite após validar integridade básica das tabelas
     * e criar um backup preventivo do banco atual.
     */
    public static void restaurarBackup(File origem) throws SQLException, IOException {
        if (origem == null || !origem.isFile() || origem.length() == 0) {
            throw new IOException("Arquivo de backup inválido ou inexistente.");
        }

        File atual = new File(Database.getDbPath());
        if (atual.exists() && origem.getCanonicalPath().equals(atual.getCanonicalPath())) {
            throw new IOException("O arquivo selecionado já é o banco ativo.");
        }

        validarArquivoBackup(origem);

        // Backup preventivo antes de sobrescrever
        if (atual.exists()) {
            File dir = getAutoBackupDir();
            Files.createDirectories(dir.toPath());
            File preRestore = new File(dir, "fazenda_pre_restore_" + LocalDateTime.now().format(TS_FMT) + ".db");
            criarBackup(preRestore);
        }

        // Remove arquivos auxiliares do modo WAL se existirem
        Files.deleteIfExists(Path.of(Database.getDbPath() + "-wal"));
        Files.deleteIfExists(Path.of(Database.getDbPath() + "-shm"));

        if (atual.getParentFile() != null) {
            Files.createDirectories(atual.getParentFile().toPath());
        }
        Files.copy(origem.toPath(), atual.toPath(), StandardCopyOption.REPLACE_EXISTING);

        // Garante que o banco restaurado esteja migrado para a versão atual do schema
        Database.initDb();
        LOG.info("Banco de dados restaurado a partir de: " + origem.getAbsolutePath());
    }

    private static void validarArquivoBackup(File origem) throws SQLException, IOException {
        Set<String> tabelas = new HashSet<>();
        String url = "jdbc:sqlite:file:" + origem.getAbsolutePath() + "?mode=ro";
        try (Connection conn = DriverManager.getConnection(url);
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT name FROM sqlite_master WHERE type='table'");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tabelas.add(rs.getString("name").toLowerCase());
            }
        }
        if (!tabelas.contains("safras") || !tabelas.contains("financeiro") || !tabelas.contains("estoque")) {
            throw new IOException("O arquivo selecionado não é um backup válido do FarmManager.");
        }
    }
}
