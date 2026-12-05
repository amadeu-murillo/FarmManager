package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
import com.farmmanager.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO para a tabela 'safras'.
 * Inclui carregamento agregado de resumos financeiros (sem N+1 queries).
 */
public class SafraDAO {

    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public DateTimeFormatter getDateFormatter() {
        return dateFormatter;
    }

    public boolean addSafra(Safra safra) throws SQLException {
        String sql = "INSERT INTO safras(cultura, ano_inicio, talhao_id, status, data_criacao, data_modificacao) VALUES(?, ?, ?, ?, ?, ?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String now = DateTimeUtil.getCurrentTimestamp();
            pstmt.setString(1, safra.getCultura());
            pstmt.setString(2, safra.getAnoInicio());
            pstmt.setInt(3, safra.getTalhaoId());
            pstmt.setString(4, safra.getStatus());
            pstmt.setString(5, now);
            pstmt.setString(6, now);
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean updateProducaoSafra(int safraId, double producaoKg) throws SQLException {
        return updateProducaoSafra(safraId, producaoKg, DateTimeUtil.getCurrentDate());
    }

    public boolean updateProducaoSafra(int safraId, double producaoKg, String dataColheita) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return updateProducaoSafra(conn, safraId, producaoKg, dataColheita);
        }
    }

    public boolean updateProducaoSafra(Connection conn, int safraId, double producaoKg, String dataColheita) throws SQLException {
        String sql = "UPDATE safras SET producao_total_kg = ?, status = 'Colhida', data_colheita = ?, data_modificacao = ? WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String colheita = (dataColheita != null && !dataColheita.isBlank())
                ? dataColheita : DateTimeUtil.getCurrentDate();
            pstmt.setDouble(1, producaoKg);
            pstmt.setString(2, colheita);
            pstmt.setString(3, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(4, safraId);
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean updateStatusSafra(int safraId, String novoStatus) throws SQLException {
        String sql = "UPDATE safras SET status = ?, data_modificacao = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, novoStatus);
            pstmt.setString(2, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(3, safraId);
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean removerSafra(int safraId) throws SQLException {
        String sql = "DELETE FROM safras WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, safraId);
            return pstmt.executeUpdate() > 0;
        }
    }

    public List<SafraInfo> listSafrasComInfo() throws SQLException {
        List<SafraInfo> safras = new ArrayList<>();
        String sql = "SELECT s.id, s.cultura, s.ano_inicio, s.producao_total_kg, " +
                     "t.nome AS talhao_nome, t.area_hectares, s.status, s.data_modificacao, " +
                     "COALESCE(s.data_colheita, substr(s.data_modificacao, 1, 10)) AS data_colheita " +
                     "FROM safras s " +
                     "JOIN talhoes t ON s.talhao_id = t.id";

        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                safras.add(new SafraInfo(
                    rs.getInt("id"),
                    rs.getString("cultura"),
                    rs.getString("ano_inicio"),
                    rs.getString("talhao_nome"),
                    rs.getDouble("producao_total_kg"),
                    rs.getDouble("area_hectares"),
                    rs.getString("status"),
                    rs.getString("data_modificacao"),
                    rs.getString("data_colheita")
                ));
            }
        }
        return safras;
    }

    /**
     * Retorna em uma única consulta SQL os resumos financeiros de todas as safras colhidas,
     * evitando N+1 queries no Histórico de Safras.
     */
    public Map<Integer, SafraResumoFinanceiro> listResumosSafrasColhidas() throws SQLException {
        Map<Integer, SafraResumoFinanceiro> resumos = new LinkedHashMap<>();
        String sql =
            "SELECT s.id AS safra_id, s.producao_total_kg, t.area_hectares, " +
            "  COALESCE(a.custo_total, 0) AS custo_total, " +
            "  COALESCE(f.receita_avista, 0) AS receita_avista, " +
            "  COALESCE(c.receita_prazo, 0) AS receita_prazo, " +
            "  COALESCE(e.valor_estoque, 0) AS valor_estoque " +
            "FROM safras s " +
            "JOIN talhoes t ON s.talhao_id = t.id " +
            "LEFT JOIN (SELECT safra_id, SUM(custo_total_atividade) AS custo_total " +
            "           FROM atividades_safra WHERE safra_id IS NOT NULL GROUP BY safra_id) a ON a.safra_id = s.id " +
            "LEFT JOIN (SELECT safra_id, SUM(valor) AS receita_avista " +
            "           FROM financeiro WHERE tipo = 'receita' AND conta_id IS NULL AND safra_id IS NOT NULL GROUP BY safra_id) f ON f.safra_id = s.id " +
            "LEFT JOIN (SELECT safra_id, SUM(valor) AS receita_prazo " +
            "           FROM contas WHERE tipo = 'receber' AND safra_id IS NOT NULL GROUP BY safra_id) c ON c.safra_id = s.id " +
            "LEFT JOIN (SELECT safra_origem_id, SUM(valor_total) AS valor_estoque " +
            "           FROM estoque WHERE safra_origem_id IS NOT NULL GROUP BY safra_origem_id) e ON e.safra_origem_id = s.id " +
            "WHERE LOWER(s.status) = 'colhida'";

        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                int safraId = rs.getInt("safra_id");
                double prodKg = rs.getDouble("producao_total_kg");
                double area = rs.getDouble("area_hectares");
                double custo = rs.getDouble("custo_total");
                double receita = rs.getDouble("receita_avista") + rs.getDouble("receita_prazo");
                double estoque = rs.getDouble("valor_estoque");
                double lucro = (receita + estoque) - custo;
                double sacos = prodKg / AppConstants.KG_POR_SACO;

                resumos.put(safraId, new SafraResumoFinanceiro(
                    safraId, custo, receita, estoque, lucro, area, sacos
                ));
            }
        }
        return resumos;
    }

    public int getContagemSafrasAtivas() throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM safras WHERE status != 'Colhida'";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("total");
            }
        }
        return 0;
    }

    public Map<String, Integer> getContagemCulturasAtivas() throws SQLException {
        Map<String, Integer> contagemCulturas = new LinkedHashMap<>();
        String sql = "SELECT cultura, COUNT(*) AS total FROM safras WHERE status != 'Colhida' GROUP BY cultura ORDER BY total DESC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                contagemCulturas.put(rs.getString("cultura"), rs.getInt("total"));
            }
        }
        return contagemCulturas;
    }
}
