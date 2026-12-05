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
 * DAO para a tabela 'funcionarios'.
 */
public class FuncionarioDAO {

    public boolean addFuncionario(Funcionario funcionario) throws SQLException {
        String sql = "INSERT INTO funcionarios(nome, cargo, salario, data_inicio, cpf, telefone, endereco, data_criacao, data_modificacao) " +
                     "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String now = DateTimeUtil.getCurrentTimestamp();
            pstmt.setString(1, funcionario.getNome());
            pstmt.setString(2, funcionario.getCargo());
            pstmt.setDouble(3, funcionario.getSalario());
            pstmt.setString(4, funcionario.getDataInicio());
            pstmt.setString(5, funcionario.getCpf());
            pstmt.setString(6, funcionario.getTelefone());
            pstmt.setString(7, funcionario.getEndereco());
            pstmt.setString(8, now);
            pstmt.setString(9, now);
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean updateFuncionario(Funcionario f) throws SQLException {
        String sql = "UPDATE funcionarios SET nome = ?, cargo = ?, salario = ?, data_inicio = ?, " +
                     "cpf = ?, telefone = ?, endereco = ?, data_modificacao = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, f.getNome());
            pstmt.setString(2, f.getCargo());
            pstmt.setDouble(3, f.getSalario());
            pstmt.setString(4, f.getDataInicio());
            pstmt.setString(5, f.getCpf());
            pstmt.setString(6, f.getTelefone());
            pstmt.setString(7, f.getEndereco());
            pstmt.setString(8, DateTimeUtil.getCurrentTimestamp());
            pstmt.setInt(9, f.getId());
            return pstmt.executeUpdate() > 0;
        }
    }

    public boolean removerFuncionario(int id) throws SQLException {
        String sql = "DELETE FROM funcionarios WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            return pstmt.executeUpdate() > 0;
        }
    }

    public List<Funcionario> listFuncionarios() throws SQLException {
        List<Funcionario> funcionarios = new ArrayList<>();
        String sql = "SELECT id, nome, cargo, salario, data_inicio, cpf, telefone, endereco FROM funcionarios ORDER BY nome ASC";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                funcionarios.add(new Funcionario(
                    rs.getInt("id"),
                    rs.getString("nome"),
                    rs.getString("cargo"),
                    rs.getDouble("salario"),
                    rs.getString("data_inicio"),
                    rs.getString("cpf"),
                    rs.getString("telefone"),
                    rs.getString("endereco")
                ));
            }
        }
        return funcionarios;
    }

    public int getContagemFuncionarios() throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM funcionarios";
        try (Connection conn = Database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("total");
            }
        }
        return 0;
    }
}
