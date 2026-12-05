package com.farmmanager.model;

import com.farmmanager.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO para gerenciar a tabela 'patrimonio'.
 */
public class PatrimonioDAO {

    public boolean addPatrimonio(Patrimonio patrimonio) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return addPatrimonio(conn, patrimonio) > 0;
        }
    }

    /**
     * Insere um novo ativo e retorna o ID gerado.
     */
    public int addPatrimonio(Connection conn, Patrimonio patrimonio) throws SQLException {
        String sql = "INSERT INTO patrimonio(nome, tipo, data_aquisicao, valor_aquisicao, status, data_criacao, data_modificacao) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            String now = DateTimeUtil.getCurrentTimestamp();
            pstmt.setString(1, patrimonio.getNome());
            pstmt.setString(2, patrimonio.getTipo());
            pstmt.setString(3, patrimonio.getDataAquisicao());
            pstmt.setDouble(4, patrimonio.getValorAquisicao());
            pstmt.setString(5, patrimonio.getStatus());
            pstmt.setString(6, now);
            pstmt.setString(7, now);

            int affected = pstmt.executeUpdate();
            if (affected == 0) {
                return 0;
            }
            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
            return 1;
        }
    }

    public boolean updatePatrimonio(Patrimonio patrimonio) throws SQLException {
        String sql = "UPDATE patrimonio SET nome = ?, tipo = ?, data_aquisicao = ?, valor_aquisicao = ?, status = ?, data_modificacao = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, patrimonio.getNome());
            pstmt.setString(2, patrimonio.getTipo());
            pstmt.setString(3, patrimonio.getDataAquisicao());
            pstmt.setDouble(4, patrimonio.getValorAquisicao());
            pstmt.setString(5, patrimonio.getStatus());
            pstmt.setString(6, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(7, patrimonio.getId());
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean updateStatus(int id, String novoStatus) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return updateStatus(conn, id, novoStatus);
        }
    }

    public boolean updateStatus(Connection conn, int id, String novoStatus) throws SQLException {
        String sql = "UPDATE patrimonio SET status = ?, data_modificacao = ? WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, novoStatus);
            pstmt.setString(2, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(3, id);
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean removerPatrimonio(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return removerPatrimonio(conn, id);
        }
    }

    public boolean removerPatrimonio(Connection conn, int id) throws SQLException {
        String sql = "DELETE FROM patrimonio WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        }
    }

    public List<Patrimonio> listPatrimonio() throws SQLException {
        List<Patrimonio> lista = new ArrayList<>();
        String sql = "SELECT * FROM patrimonio ORDER BY nome ASC";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                lista.add(new Patrimonio(
                    rs.getInt("id"),
                    rs.getString("nome"),
                    rs.getString("tipo"),
                    rs.getString("data_aquisicao"),
                    rs.getDouble("valor_aquisicao"),
                    rs.getString("status"),
                    rs.getString("data_criacao"),
                    rs.getString("data_modificacao")
                ));
            }
        }
        return lista;
    }

    public int getContagemPatrimonioPorStatus(String status) throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM patrimonio WHERE status = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, status);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("total");
                }
            }
        }
        return 0;
    }

    public double getValorTotalPatrimonio() throws SQLException {
        String sql = "SELECT SUM(valor_aquisicao) AS valor_total FROM patrimonio";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                return rs.getDouble("valor_total");
            }
        }
        return 0.0;
    }
}
