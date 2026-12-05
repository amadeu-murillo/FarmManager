package com.farmmanager.model;

import com.farmmanager.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO para gerenciar a tabela 'atividades_safra'.
 * Suporta execução dentro de transações externas (Connection).
 */
public class AtividadeSafraDAO {

    public static class ConsumoHistoricoInfo {
        private final String data;
        private final String itemNome;
        private final double quantidadeConsumida;
        private final String unidade;
        private final String descricaoAtividade;
        private final String safraDestino;

        public ConsumoHistoricoInfo(String data, String itemNome, double quantidadeConsumida,
                                    String unidade, String descricaoAtividade,
                                    String culturaSafra, String anoSafra) {
            this.data = data;
            this.itemNome = itemNome;
            this.quantidadeConsumida = quantidadeConsumida;
            this.unidade = unidade;
            this.descricaoAtividade = descricaoAtividade;
            if (culturaSafra == null || anoSafra == null) {
                this.safraDestino = "Uso Interno / Avulso";
            } else {
                this.safraDestino = culturaSafra + " (" + anoSafra + ")";
            }
        }

        public String getData()               { return data; }
        public String getItemNome()           { return itemNome; }
        public double getQuantidadeConsumida(){ return quantidadeConsumida; }
        public String getUnidade()            { return unidade; }
        public String getDescricaoAtividade() { return descricaoAtividade; }
        public String getSafraDestino()       { return safraDestino; }
    }

    public boolean addAtividade(AtividadeSafra atividade) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return addAtividade(conn, atividade);
        }
    }

    public boolean addAtividade(Connection conn, AtividadeSafra atividade) throws SQLException {
        String sql = "INSERT INTO atividades_safra (safra_id, descricao, data, item_consumido_id, " +
                     "quantidade_consumida, custo_total_atividade, data_hora_criacao) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            if (atividade.getSafraId() != null) {
                pstmt.setInt(1, atividade.getSafraId());
            } else {
                pstmt.setNull(1, Types.INTEGER);
            }
            pstmt.setString(2, atividade.getDescricao());
            pstmt.setString(3, atividade.getData());
            if (atividade.getItemConsumidoId() != null) {
                pstmt.setInt(4, atividade.getItemConsumidoId());
                pstmt.setDouble(5, atividade.getQuantidadeConsumida());
            } else {
                pstmt.setNull(4, Types.INTEGER);
                pstmt.setDouble(5, 0.0);
            }
            pstmt.setDouble(6, atividade.getCustoTotalAtividade());
            pstmt.setString(7, DateTimeUtil.getCurrentTimestamp());
            return pstmt.executeUpdate() > 0;
        }
    }

    public List<AtividadeSafra> listAtividadesPorSafra(int safraId) throws SQLException {
        List<AtividadeSafra> atividades = new ArrayList<>();
        String sql = "SELECT * FROM atividades_safra WHERE safra_id = ? ORDER BY data DESC, id DESC";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, safraId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Object itemObj = rs.getObject("item_consumido_id");
                    Integer itemConsumidoId = itemObj != null ? ((Number) itemObj).intValue() : null;
                    Object safraObj = rs.getObject("safra_id");
                    Integer safraIdLido = safraObj != null ? ((Number) safraObj).intValue() : null;

                    atividades.add(new AtividadeSafra(
                        rs.getInt("id"),
                        safraIdLido,
                        rs.getString("descricao"),
                        rs.getString("data"),
                        itemConsumidoId,
                        rs.getDouble("quantidade_consumida"),
                        rs.getDouble("custo_total_atividade")
                    ));
                }
            }
        }
        return atividades;
    }

    public List<ConsumoHistoricoInfo> listConsumoHistorico() throws SQLException {
        List<ConsumoHistoricoInfo> historico = new ArrayList<>();
        String sql = "SELECT a.data, e.item_nome, a.quantidade_consumida, e.unidade, a.descricao, s.cultura, s.ano_inicio "
                   + "FROM atividades_safra a "
                   + "JOIN estoque e ON a.item_consumido_id = e.id "
                   + "LEFT JOIN safras s ON a.safra_id = s.id "
                   + "WHERE a.item_consumido_id IS NOT NULL "
                   + "ORDER BY a.data_hora_criacao DESC, a.id DESC";

        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                historico.add(new ConsumoHistoricoInfo(
                    rs.getString("data"),
                    rs.getString("item_nome"),
                    rs.getDouble("quantidade_consumida"),
                    rs.getString("unidade"),
                    rs.getString("descricao"),
                    rs.getString("cultura"),
                    rs.getString("ano_inicio")
                ));
            }
        }
        return historico;
    }

    /**
     * Busca uma atividade específica pelo ID dentro de uma conexão/transação.
     */
    public AtividadeSafra getAtividadeById(Connection conn, int id) throws SQLException {
        String sql = "SELECT id, safra_id, descricao, data, item_consumido_id, quantidade_consumida, custo_total_atividade FROM atividades_safra WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Object safraObj = rs.getObject("safra_id");
                    Integer safraId = safraObj != null ? ((Number) safraObj).intValue() : null;
                    Object itemObj = rs.getObject("item_consumido_id");
                    Integer itemId = itemObj != null ? ((Number) itemObj).intValue() : null;
                    return new AtividadeSafra(
                        rs.getInt("id"),
                        safraId,
                        rs.getString("descricao"),
                        rs.getString("data"),
                        itemId,
                        rs.getDouble("quantidade_consumida"),
                        rs.getDouble("custo_total_atividade")
                    );
                }
            }
        }
        return null;
    }

    /**
     * Remove uma atividade de safra pelo ID dentro de uma conexão/transação.
     */
    public void removerAtividade(Connection conn, int id) throws SQLException {
        String sql = "DELETE FROM atividades_safra WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
        }
    }

    public double getCustoTotalPorSafra(int safraId) throws SQLException {
        String sql = "SELECT SUM(custo_total_atividade) AS custo_total FROM atividades_safra WHERE safra_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, safraId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("custo_total");
                }
            }
        }
        return 0.0;
    }
}
