package com.farmmanager.model;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseMigrationTest {

    @AfterEach
    void restoreDbPath() {
        Database.resetDefaultDbPath();
    }

    @Test
    void migraBancoLegadoV1ParaV2PreservandoDados(@TempDir Path tempDir) throws Exception {
        Path dbFile = tempDir.resolve("legacy_fazenda.db");

        // 1. Cria schema legado v1 manualmente (user_version = 0) com registros prévios
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile);
             Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE funcionarios (id INTEGER PRIMARY KEY AUTOINCREMENT, nome TEXT NOT NULL, cargo TEXT, salario REAL, data_inicio TEXT, cpf TEXT, telefone TEXT, endereco TEXT, data_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE talhoes (id INTEGER PRIMARY KEY AUTOINCREMENT, nome TEXT NOT NULL UNIQUE, area_hectares REAL NOT NULL, data_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE safras (id INTEGER PRIMARY KEY AUTOINCREMENT, cultura TEXT NOT NULL, ano_inicio TEXT, status TEXT NOT NULL DEFAULT 'Planejada', talhao_id INTEGER, producao_total_kg REAL DEFAULT 0, data_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE estoque (id INTEGER PRIMARY KEY AUTOINCREMENT, item_nome TEXT NOT NULL UNIQUE, quantidade REAL NOT NULL, unidade TEXT NOT NULL, valor_unitario REAL DEFAULT 0, valor_total REAL DEFAULT 0, fornecedor_nome TEXT, fornecedor_empresa TEXT, data_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE financeiro (id INTEGER PRIMARY KEY AUTOINCREMENT, descricao TEXT NOT NULL, valor REAL NOT NULL, data TEXT NOT NULL, tipo TEXT NOT NULL, data_hora_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE atividades_safra (id INTEGER PRIMARY KEY AUTOINCREMENT, safra_id INTEGER, descricao TEXT NOT NULL, data TEXT NOT NULL, item_consumido_id INTEGER, quantidade_consumida REAL, custo_total_atividade REAL NOT NULL, data_hora_criacao TEXT)");
            st.execute("CREATE TABLE patrimonio (id INTEGER PRIMARY KEY AUTOINCREMENT, nome TEXT NOT NULL, tipo TEXT, data_aquisicao TEXT, valor_aquisicao REAL, status TEXT, data_criacao TEXT, data_modificacao TEXT)");
            st.execute("CREATE TABLE manutencao_patrimonio (id INTEGER PRIMARY KEY AUTOINCREMENT, patrimonio_id INTEGER NOT NULL, data TEXT NOT NULL, descricao TEXT NOT NULL, custo REAL NOT NULL, data_hora_criacao TEXT)");
            st.execute("CREATE TABLE contas (id INTEGER PRIMARY KEY AUTOINCREMENT, descricao TEXT NOT NULL, valor REAL NOT NULL, data_vencimento TEXT NOT NULL, tipo TEXT NOT NULL, status TEXT NOT NULL, fornecedor_nome TEXT, fornecedor_empresa TEXT, data_criacao TEXT)");

            st.execute("INSERT INTO talhoes (nome, area_hectares) VALUES ('Talhão Antigo', 50.0)");
            st.execute("INSERT INTO safras (cultura, ano_inicio, status, talhao_id, producao_total_kg, data_modificacao) VALUES ('Soja', '2024/1', 'Colhida', 1, 180000, '2024-03-15 10:00:00')");
            st.execute("INSERT INTO financeiro (descricao, valor, data, tipo) VALUES ('Venda antiga', 10000.0, '2024-03-20', 'receita')");
        }

        // 2. Executa initDb() no banco legado
        Database.setDbPath(dbFile.toString());
        Database.initDb();

        // 3. Verifica versão, novas colunas, índices e preservação dos dados
        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement()) {

            try (ResultSet rs = st.executeQuery("PRAGMA user_version;")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1));
            }

            Set<String> colsFinanceiro = listColumns(st, "financeiro");
            assertTrue(colsFinanceiro.contains("safra_id"));
            assertTrue(colsFinanceiro.contains("funcionario_id"));
            assertTrue(colsFinanceiro.contains("patrimonio_id"));
            assertTrue(colsFinanceiro.contains("conta_id"));
            assertTrue(colsFinanceiro.contains("categoria"));

            Set<String> colsContas = listColumns(st, "contas");
            assertTrue(colsContas.contains("parcela_atual"));
            assertTrue(colsContas.contains("total_parcelas"));
            assertTrue(colsContas.contains("grupo_parcelamento"));

            Set<String> colsEstoque = listColumns(st, "estoque");
            assertTrue(colsEstoque.contains("safra_origem_id"));
            assertTrue(colsEstoque.contains("estoque_minimo"));

            Set<String> colsSafras = listColumns(st, "safras");
            assertTrue(colsSafras.contains("data_colheita"));

            try (ResultSet rs = st.executeQuery("SELECT data_colheita FROM safras WHERE id = 1")) {
                assertTrue(rs.next());
                assertEquals("2024-03-15", rs.getString("data_colheita"));
            }

            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM financeiro")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }

            Set<String> indexes = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type='index'")) {
                while (rs.next()) {
                    indexes.add(rs.getString("name"));
                }
            }
            assertTrue(indexes.contains("idx_financeiro_safra"));
            assertTrue(indexes.contains("idx_contas_status_venc"));
            assertTrue(indexes.contains("idx_estoque_safra"));
        }
    }

    private Set<String> listColumns(Statement st, String table) throws Exception {
        Set<String> cols = new HashSet<>();
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ");")) {
            while (rs.next()) {
                cols.add(rs.getString("name").toLowerCase());
            }
        }
        return cols;
    }
}
