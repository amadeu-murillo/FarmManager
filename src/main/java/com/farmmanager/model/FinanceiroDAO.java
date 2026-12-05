package com.farmmanager.model;

import com.farmmanager.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO para a tabela 'financeiro'.
 * Suporta transações externas (Connection), chaves estrangeiras, categoria e fornecedor.
 */
public class FinanceiroDAO {

    public boolean addTransacao(Transacao transacao) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return addTransacao(conn, transacao);
        }
    }

    public boolean addTransacao(Connection conn, Transacao transacao) throws SQLException {
        String sql = "INSERT INTO financeiro(descricao, valor, data, tipo, data_hora_criacao, data_modificacao, " +
                     "safra_id, funcionario_id, patrimonio_id, conta_id, categoria, fornecedor_nome, fornecedor_empresa) " +
                     "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String now = DateTimeUtil.getCurrentTimestamp();
            pstmt.setString(1, transacao.getDescricao());
            pstmt.setDouble(2, transacao.getValor());
            pstmt.setString(3, transacao.getData());
            pstmt.setString(4, transacao.getTipo());
            pstmt.setString(5, now);
            pstmt.setString(6, now);
            setNullableInt(pstmt, 7, transacao.getSafraId());
            setNullableInt(pstmt, 8, transacao.getFuncionarioId());
            setNullableInt(pstmt, 9, transacao.getPatrimonioId());
            setNullableInt(pstmt, 10, transacao.getContaId());
            pstmt.setString(11, transacao.getCategoria() != null ? transacao.getCategoria() : "Geral");
            pstmt.setString(12, transacao.getFornecedorNome());
            pstmt.setString(13, transacao.getFornecedorEmpresa());
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean updateTransacao(Transacao transacao) throws SQLException {
        String sql = "UPDATE financeiro SET descricao = ?, valor = ?, data = ?, tipo = ?, " +
                     "categoria = ?, fornecedor_nome = ?, fornecedor_empresa = ?, data_modificacao = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, transacao.getDescricao());
            pstmt.setDouble(2, transacao.getValor());
            pstmt.setString(3, transacao.getData());
            pstmt.setString(4, transacao.getTipo());
            pstmt.setString(5, transacao.getCategoria() != null ? transacao.getCategoria() : "Geral");
            pstmt.setString(6, transacao.getFornecedorNome());
            pstmt.setString(7, transacao.getFornecedorEmpresa());
            pstmt.setString(8, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(9, transacao.getId());
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean removerTransacao(int id) throws SQLException {
        String sql = "DELETE FROM financeiro WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        }
    }

    public List<Transacao> listTransacoes() throws SQLException {
        List<Transacao> transacoes = new ArrayList<>();
        String sql = "SELECT * FROM financeiro ORDER BY data_hora_criacao DESC, id DESC";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                transacoes.add(mapRow(rs));
            }
        }
        return transacoes;
    }

    public Transacao getTransacaoPorDescricao(String descricao) throws SQLException {
        String sql = "SELECT * FROM financeiro WHERE descricao = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, descricao);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public List<Transacao> listTransacoesPorDescricaoLike(String partialDesc) throws SQLException {
        List<Transacao> transacoes = new ArrayList<>();
        String sql = "SELECT * FROM financeiro WHERE descricao LIKE ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, partialDesc + "%");
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    transacoes.add(mapRow(rs));
                }
            }
        }
        return transacoes;
    }

    public List<Transacao> listTransacoesPorDescricaoContendo(String nome) throws SQLException {
        List<Transacao> transacoes = new ArrayList<>();
        String sql = "SELECT * FROM financeiro WHERE descricao LIKE ? ORDER BY data DESC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, "%" + nome + "%");
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    transacoes.add(mapRow(rs));
                }
            }
        }
        return transacoes;
    }

    /**
     * Lista pagamentos vinculados ao funcionário por FK (funcionario_id),
     * com fallback para registros legados sem funcionario_id.
     */
    public List<Transacao> listTransacoesPorFuncionario(int funcionarioId, String fallbackNome) throws SQLException {
        List<Transacao> transacoes = new ArrayList<>();
        String sql = "SELECT * FROM financeiro WHERE funcionario_id = ? " +
                     "OR (funcionario_id IS NULL AND descricao LIKE ?) ORDER BY data DESC, id DESC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, funcionarioId);
            pstmt.setString(2, fallbackNome != null ? "%" + fallbackNome + "%" : "");
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    transacoes.add(mapRow(rs));
                }
            }
        }
        return transacoes;
    }

    /**
     * Soma receitas à vista (conta_id IS NULL, evitando dupla contagem com Contas)
     * para uma safra, com fallback legado quando safra_id IS NULL.
     */
    public double getReceitaAVistaPorSafra(int safraId, String legacyPrefix) throws SQLException {
        String sql = (legacyPrefix != null && !legacyPrefix.isBlank())
            ? "SELECT COALESCE(SUM(valor), 0) AS total FROM financeiro " +
              "WHERE tipo = 'receita' AND conta_id IS NULL AND (safra_id = ? OR (safra_id IS NULL AND descricao LIKE ?))"
            : "SELECT COALESCE(SUM(valor), 0) AS total FROM financeiro " +
              "WHERE tipo = 'receita' AND conta_id IS NULL AND safra_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, safraId);
            if (legacyPrefix != null && !legacyPrefix.isBlank()) {
                pstmt.setString(2, legacyPrefix + "%");
            }
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("total");
                }
            }
        }
        return 0.0;
    }

    public List<Transacao> listVendasAVistaPorSafra(int safraId, String legacyPrefix) throws SQLException {
        List<Transacao> lista = new ArrayList<>();
        String sql = (legacyPrefix != null && !legacyPrefix.isBlank())
            ? "SELECT * FROM financeiro WHERE tipo = 'receita' AND conta_id IS NULL " +
              "AND (safra_id = ? OR (safra_id IS NULL AND descricao LIKE ?)) ORDER BY data ASC"
            : "SELECT * FROM financeiro WHERE tipo = 'receita' AND conta_id IS NULL " +
              "AND safra_id = ? ORDER BY data ASC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, safraId);
            if (legacyPrefix != null && !legacyPrefix.isBlank()) {
                pstmt.setString(2, legacyPrefix + "%");
            }
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapRow(rs));
                }
            }
        }
        return lista;
    }

    public double getBalançoFinanceiro() throws SQLException {
        String sql = "SELECT SUM(valor) AS balanco FROM financeiro";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getDouble("balanco");
            }
        }
        return 0.0;
    }

    public Map<String, Double> getTotaisReceitaDespesa() throws SQLException {
        Map<String, Double> totais = new LinkedHashMap<>();

        String sqlReceita = "SELECT SUM(valor) AS total FROM financeiro WHERE tipo = 'receita'";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sqlReceita);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                totais.put("receita", rs.getDouble("total"));
            }
        }

        String sqlDespesa = "SELECT ABS(SUM(valor)) AS total FROM financeiro WHERE tipo = 'despesa'";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sqlDespesa);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                totais.put("despesa", rs.getDouble("total"));
            }
        }
        return totais;
    }

    public Map<String, Double> getBalancoPorDia() throws SQLException {
        Map<String, Double> balancoDiario = new LinkedHashMap<>();
        String sql = "SELECT data, SUM(valor) as balanco_dia FROM financeiro GROUP BY data ORDER BY data ASC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                balancoDiario.put(rs.getString("data"), rs.getDouble("balanco_dia"));
            }
        }
        return balancoDiario;
    }

    /**
     * Retorna os totais mensais de receitas e despesas (valores positivos)
     * para os últimos N meses até o mês atual, em ordem cronológica (YYYY-MM).
     * Cada entrada contém double[]{receitas, despesas}.
     */
    public Map<String, double[]> getTotaisMensais(int meses) throws SQLException {
        int n = Math.max(1, meses);
        Map<String, double[]> resultado = new LinkedHashMap<>();
        YearMonth atual = YearMonth.now();
        YearMonth inicio = atual.minusMonths(n - 1);
        for (int i = 0; i < n; i++) {
            resultado.put(inicio.plusMonths(i).toString(), new double[]{0.0, 0.0});
        }

        String dataInicio = inicio.atDay(1).toString();
        String sql =
            "SELECT substr(data, 1, 7) AS ym, " +
            "  COALESCE(SUM(CASE WHEN tipo = 'receita' THEN valor ELSE 0 END), 0) AS receitas, " +
            "  COALESCE(SUM(CASE WHEN tipo = 'despesa' THEN ABS(valor) ELSE 0 END), 0) AS despesas " +
            "FROM financeiro " +
            "WHERE data >= ? " +
            "GROUP BY substr(data, 1, 7) " +
            "ORDER BY ym ASC";

        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, dataInicio);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    String ym = rs.getString("ym");
                    if (resultado.containsKey(ym)) {
                        resultado.put(ym, new double[]{
                            rs.getDouble("receitas"),
                            rs.getDouble("despesas")
                        });
                    }
                }
            }
        }
        return resultado;
    }

    /**
     * Retorna o total de despesas agrupado por categoria (ordenado do maior para o menor)
     * nos últimos N meses (ou todas se meses <= 0).
     */
    public Map<String, Double> getDespesasPorCategoria(int meses) throws SQLException {
        Map<String, Double> categorias = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder(
            "SELECT COALESCE(NULLIF(TRIM(categoria), ''), 'Geral') AS cat, " +
            "  COALESCE(SUM(ABS(valor)), 0) AS total " +
            "FROM financeiro WHERE tipo = 'despesa' ");
        if (meses > 0) {
            sql.append("AND data >= ? ");
        }
        sql.append("GROUP BY cat ORDER BY total DESC");

        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql.toString())) {
            if (meses > 0) {
                String dataInicio = YearMonth.now().minusMonths(meses - 1).atDay(1).toString();
                pstmt.setString(1, dataInicio);
            }
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    double total = rs.getDouble("total");
                    if (total > 0) {
                        categorias.put(rs.getString("cat"), total);
                    }
                }
            }
        }
        return categorias;
    }

    // --- Helpers ---
    private Transacao mapRow(ResultSet rs) throws SQLException {
        return new Transacao(
            rs.getInt("id"),
            rs.getString("descricao"),
            rs.getDouble("valor"),
            rs.getString("data"),
            rs.getString("tipo"),
            rs.getString("data_hora_criacao"),
            getNullableInt(rs, "safra_id"),
            getNullableInt(rs, "funcionario_id"),
            getNullableInt(rs, "patrimonio_id"),
            getNullableInt(rs, "conta_id"),
            rs.getString("categoria"),
            rs.getString("fornecedor_nome"),
            rs.getString("fornecedor_empresa")
        );
    }

    private Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val != null ? ((Number) val).intValue() : null;
    }

    private void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value != null) {
            ps.setInt(index, value);
        } else {
            ps.setNull(index, Types.INTEGER);
        }
    }
}
