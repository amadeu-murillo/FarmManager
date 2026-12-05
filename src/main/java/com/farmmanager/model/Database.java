package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
import com.farmmanager.util.AppLogger;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Gerencia a conexão com o banco de dados SQLite, transações atômicas,
 * criação das tabelas, índices e migrações versionadas via PRAGMA user_version.
 */
public final class Database {

    private static final Logger LOG = AppLogger.get(Database.class);
    private static final String DEFAULT_DB_PATH =
        System.getProperty("user.home") + File.separator + "fazenda.db";

    private static volatile String dbPath = DEFAULT_DB_PATH;

    @FunctionalInterface
    public interface SqlTransaction<T> {
        T execute(Connection conn) throws SQLException;
    }

    private Database() {}

    public static synchronized void setDbPath(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Caminho do banco não pode ser vazio.");
        }
        dbPath = path;
    }

    public static synchronized String getDbPath() {
        return dbPath;
    }

    public static synchronized void resetDefaultDbPath() {
        dbPath = DEFAULT_DB_PATH;
    }

    /**
     * Retorna uma nova conexão com o banco de dados SQLite.
     * Ativa WAL, foreign keys e busy_timeout em cada conexão.
     */
    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("Driver SQLite não encontrado.", e);
        }
        String url = "jdbc:sqlite:" + dbPath;
        Connection conn = DriverManager.getConnection(url);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA foreign_keys=ON;");
            st.execute("PRAGMA busy_timeout=5000;");
        }
        return conn;
    }

    /**
     * Executa uma unidade de trabalho dentro de uma única transação SQLite.
     * Faz commit em caso de sucesso e rollback em caso de exceção.
     */
    public static <T> T inTransaction(SqlTransaction<T> work) throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
                throw e;
            }
        }
    }

    /**
     * Cria todas as tabelas, aplica migrações pendentes e garante os índices.
     * Chamado na inicialização da aplicação e em testes.
     */
    public static void initDb() throws SQLException {
        inTransaction(conn -> {
            int version = getUserVersion(conn);
            if (version < 1) {
                createBaseSchemaV1(conn);
                version = 1;
            }
            if (version < 2) {
                migrateV1ToV2(conn);
                version = 2;
            }
            setUserVersion(conn, AppConstants.SCHEMA_VERSION);
            LOG.info("Banco de dados SQLite inicializado em: " + dbPath + " (schema v" + version + ")");
            return null;
        });
    }

    private static int getUserVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA user_version;")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void setUserVersion(Connection conn, int version) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA user_version = " + version + ";");
        }
    }

    private static void createBaseSchemaV1(Connection conn) throws SQLException {
        String sqlFuncionarios =
            "CREATE TABLE IF NOT EXISTS funcionarios (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  nome TEXT NOT NULL," +
            "  cargo TEXT," +
            "  salario REAL," +
            "  data_inicio TEXT," +
            "  cpf TEXT," +
            "  telefone TEXT," +
            "  endereco TEXT," +
            "  data_criacao TEXT," +
            "  data_modificacao TEXT" +
            ");";

        String sqlTalhoes =
            "CREATE TABLE IF NOT EXISTS talhoes (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  nome TEXT NOT NULL UNIQUE," +
            "  area_hectares REAL NOT NULL," +
            "  data_criacao TEXT," +
            "  data_modificacao TEXT" +
            ");";

        String sqlSafras =
            "CREATE TABLE IF NOT EXISTS safras (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  cultura TEXT NOT NULL," +
            "  ano_inicio TEXT," +
            "  status TEXT NOT NULL DEFAULT 'Planejada'," +
            "  talhao_id INTEGER," +
            "  producao_total_kg REAL DEFAULT 0," +
            "  data_criacao TEXT," +
            "  data_modificacao TEXT," +
            "  FOREIGN KEY (talhao_id) REFERENCES talhoes(id)" +
            ");";

        String sqlEstoque =
            "CREATE TABLE IF NOT EXISTS estoque (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  item_nome TEXT NOT NULL UNIQUE," +
            "  quantidade REAL NOT NULL," +
            "  unidade TEXT NOT NULL," +
            "  valor_unitario REAL DEFAULT 0," +
            "  valor_total REAL DEFAULT 0," +
            "  fornecedor_nome TEXT," +
            "  fornecedor_empresa TEXT," +
            "  data_criacao TEXT," +
            "  data_modificacao TEXT" +
            ");";

        String sqlFinanceiro =
            "CREATE TABLE IF NOT EXISTS financeiro (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  descricao TEXT NOT NULL," +
            "  valor REAL NOT NULL," +
            "  data TEXT NOT NULL," +
            "  tipo TEXT NOT NULL," +
            "  data_hora_criacao TEXT," +
            "  data_modificacao TEXT" +
            ");";

        String sqlAtividadesSafra =
            "CREATE TABLE IF NOT EXISTS atividades_safra (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  safra_id INTEGER," +
            "  descricao TEXT NOT NULL," +
            "  data TEXT NOT NULL," +
            "  item_consumido_id INTEGER," +
            "  quantidade_consumida REAL," +
            "  custo_total_atividade REAL NOT NULL," +
            "  data_hora_criacao TEXT," +
            "  FOREIGN KEY (safra_id) REFERENCES safras(id) ON DELETE SET NULL," +
            "  FOREIGN KEY (item_consumido_id) REFERENCES estoque(id) ON DELETE SET NULL" +
            ");";

        String sqlPatrimonio =
            "CREATE TABLE IF NOT EXISTS patrimonio (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  nome TEXT NOT NULL," +
            "  tipo TEXT," +
            "  data_aquisicao TEXT," +
            "  valor_aquisicao REAL," +
            "  status TEXT," +
            "  data_criacao TEXT," +
            "  data_modificacao TEXT" +
            ");";

        String sqlManutencao =
            "CREATE TABLE IF NOT EXISTS manutencao_patrimonio (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  patrimonio_id INTEGER NOT NULL," +
            "  data TEXT NOT NULL," +
            "  descricao TEXT NOT NULL," +
            "  custo REAL NOT NULL," +
            "  data_hora_criacao TEXT," +
            "  FOREIGN KEY (patrimonio_id) REFERENCES patrimonio(id) ON DELETE CASCADE" +
            ");";

        String sqlContas =
            "CREATE TABLE IF NOT EXISTS contas (" +
            "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "  descricao TEXT NOT NULL," +
            "  valor REAL NOT NULL," +
            "  data_vencimento TEXT NOT NULL," +
            "  tipo TEXT NOT NULL," +
            "  status TEXT NOT NULL," +
            "  fornecedor_nome TEXT," +
            "  fornecedor_empresa TEXT," +
            "  data_criacao TEXT" +
            ");";

        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sqlFuncionarios);
            stmt.execute(sqlTalhoes);
            stmt.execute(sqlSafras);
            stmt.execute(sqlEstoque);
            stmt.execute(sqlFinanceiro);
            stmt.execute(sqlAtividadesSafra);
            stmt.execute(sqlPatrimonio);
            stmt.execute(sqlManutencao);
            stmt.execute(sqlContas);
        }
    }

    private static void migrateV1ToV2(Connection conn) throws SQLException {
        // Estoque
        addColumnIfMissing(conn, "estoque", "safra_origem_id", "INTEGER REFERENCES safras(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "estoque", "estoque_minimo", "REAL DEFAULT 10.0");

        // Financeiro
        addColumnIfMissing(conn, "financeiro", "safra_id", "INTEGER REFERENCES safras(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "financeiro", "funcionario_id", "INTEGER REFERENCES funcionarios(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "financeiro", "patrimonio_id", "INTEGER REFERENCES patrimonio(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "financeiro", "conta_id", "INTEGER REFERENCES contas(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "financeiro", "categoria", "TEXT DEFAULT 'Geral'");
        addColumnIfMissing(conn, "financeiro", "fornecedor_nome", "TEXT");
        addColumnIfMissing(conn, "financeiro", "fornecedor_empresa", "TEXT");

        // Contas
        addColumnIfMissing(conn, "contas", "safra_id", "INTEGER REFERENCES safras(id) ON DELETE SET NULL");
        addColumnIfMissing(conn, "contas", "categoria", "TEXT DEFAULT 'Geral'");
        addColumnIfMissing(conn, "contas", "parcela_atual", "INTEGER DEFAULT 1");
        addColumnIfMissing(conn, "contas", "total_parcelas", "INTEGER DEFAULT 1");
        addColumnIfMissing(conn, "contas", "grupo_parcelamento", "TEXT");

        // Patrimônio e Safras
        addColumnIfMissing(conn, "patrimonio", "horimetro_atual", "REAL DEFAULT 0.0");
        addColumnIfMissing(conn, "safras", "data_colheita", "TEXT");

        // Índices de performance
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_safras_status ON safras(status)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_safras_talhao ON safras(talhao_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_atividades_safra ON atividades_safra(safra_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_atividades_item ON atividades_safra(item_consumido_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_financeiro_data ON financeiro(data)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_financeiro_safra ON financeiro(safra_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_financeiro_func ON financeiro(funcionario_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_financeiro_tipo ON financeiro(tipo)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_financeiro_conta ON financeiro(conta_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_contas_status_venc ON contas(status, data_vencimento)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_contas_safra ON contas(safra_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_contas_grupo ON contas(grupo_parcelamento)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_manutencao_patrimonio ON manutencao_patrimonio(patrimonio_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_estoque_safra ON estoque(safra_origem_id)");

            // Backfill seguro para safras colhidas antigas
            stmt.execute(
                "UPDATE safras SET data_colheita = substr(data_modificacao, 1, 10) " +
                "WHERE status = 'Colhida' AND data_colheita IS NULL AND data_modificacao IS NOT NULL"
            );
        }
    }

    private static void addColumnIfMissing(Connection conn, String table, String column, String definition)
            throws SQLException {
        Set<String> existing = new HashSet<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ");")) {
            while (rs.next()) {
                existing.add(rs.getString("name").toLowerCase());
            }
        }
        if (!existing.contains(column.toLowerCase())) {
            String sql = "ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition + ";";
            try (Statement st = conn.createStatement()) {
                st.execute(sql);
            }
        }
    }
}
