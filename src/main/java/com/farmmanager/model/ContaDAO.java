package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
import com.farmmanager.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DAO para a tabela 'contas' (Contas a Pagar/Receber).
 * Suporta parcelamento automático com precisão de centavos, transações externas
 * e liquidação atômica com vínculo ao lançamento financeiro.
 */
public class ContaDAO {

    public boolean addConta(Conta conta) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return addConta(conn, conta);
        }
    }

    public boolean addConta(Connection conn, Conta conta) throws SQLException {
        String sql = "INSERT INTO contas(descricao, valor, data_vencimento, tipo, status," +
                     " fornecedor_nome, fornecedor_empresa, data_criacao, safra_id, categoria," +
                     " parcela_atual, total_parcelas, grupo_parcelamento)" +
                     " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, conta.getDescricao());
            ps.setDouble(2, conta.getValor());
            ps.setString(3, conta.getDataVencimento());
            ps.setString(4, conta.getTipo());
            ps.setString(5, conta.getStatus());
            ps.setString(6, conta.getFornecedorNome());
            ps.setString(7, conta.getFornecedorEmpresa());
            ps.setString(8, DateTimeUtil.getCurrentTimestamp());
            if (conta.getSafraId() != null) {
                ps.setInt(9, conta.getSafraId());
            } else {
                ps.setNull(9, Types.INTEGER);
            }
            ps.setString(10, conta.getCategoria() != null ? conta.getCategoria() : "Geral");
            ps.setInt(11, conta.getParcelaAtual() > 0 ? conta.getParcelaAtual() : 1);
            ps.setInt(12, conta.getTotalParcelas() > 0 ? conta.getTotalParcelas() : 1);
            ps.setString(13, conta.getGrupoParcelamento());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cria contas parceladas em N parcelas mensais com divisão exata em centavos.
     */
    public void addContasParceladas(Conta base, int totalParcelas) throws SQLException {
        Database.inTransaction(conn -> {
            addContasParceladas(conn, base, totalParcelas);
            return null;
        });
    }

    public void addContasParceladas(Connection conn, Conta base, int totalParcelas) throws SQLException {
        if (totalParcelas <= 1) {
            base.setParcelaAtual(1);
            base.setTotalParcelas(1);
            addConta(conn, base);
            return;
        }

        long totalCents = Math.round(base.getValor() * 100.0);
        long baseCents = totalCents / totalParcelas;
        long remainder = totalCents - (baseCents * totalParcelas);
        String grupo = UUID.randomUUID().toString();
        LocalDate vencBase = LocalDate.parse(base.getDataVencimento());

        for (int i = 0; i < totalParcelas; i++) {
            long cents = (i == totalParcelas - 1) ? baseCents + remainder : baseCents;
            double parcelaValor = cents / 100.0;
            String descParcela = base.getDescricao() + " (" + (i + 1) + "/" + totalParcelas + ")";
            String venc = vencBase.plusMonths(i).toString();

            Conta parcela = new Conta(
                descParcela,
                parcelaValor,
                venc,
                base.getTipo(),
                base.getStatus(),
                base.getFornecedorNome(),
                base.getFornecedorEmpresa()
            );
            parcela.setSafraId(base.getSafraId());
            parcela.setCategoria(base.getCategoria());
            parcela.setParcelaAtual(i + 1);
            parcela.setTotalParcelas(totalParcelas);
            parcela.setGrupoParcelamento(grupo);
            addConta(conn, parcela);
        }
    }

    public boolean removerConta(int id) throws SQLException {
        String sql = "DELETE FROM contas WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateConta(Conta conta) throws SQLException {
        String sql = "UPDATE contas SET descricao=?, valor=?, data_vencimento=?, tipo=?," +
                     " fornecedor_nome=?, fornecedor_empresa=?, categoria=? WHERE id=? AND status='pendente'";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, conta.getDescricao());
            ps.setDouble(2, conta.getValor());
            ps.setString(3, conta.getDataVencimento());
            ps.setString(4, conta.getTipo());
            ps.setString(5, conta.getFornecedorNome());
            ps.setString(6, conta.getFornecedorEmpresa());
            ps.setString(7, conta.getCategoria() != null ? conta.getCategoria() : "Geral");
            ps.setInt(8, conta.getId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Liquida uma conta atomicamente:
     * 1. Insere transação no financeiro vinculada por conta_id, safra_id, categoria e fornecedor.
     * 2. Atualiza status para 'pago'.
     */
    public boolean liquidarConta(int id, String dataPagamento) throws SQLException {
        return Database.inTransaction(conn -> {
            Conta conta = getContaById(conn, id);
            if (conta == null || AppConstants.STATUS_CONTA_PAGO.equals(conta.getStatus())) {
                throw new SQLException("Conta não encontrada ou já foi paga.");
            }

            double valorTransacao = AppConstants.TIPO_PAGAR.equals(conta.getTipo())
                ? -conta.getValor() : conta.getValor();
            String tipoTransacao = AppConstants.TIPO_PAGAR.equals(conta.getTipo())
                ? AppConstants.TIPO_DESPESA : AppConstants.TIPO_RECEITA;

            String descTransacao = "Liquidação: " + conta.getDescricao();
            if (conta.getFornecedorNome() != null && !conta.getFornecedorNome().isBlank()) {
                descTransacao += " (Fornec: " + conta.getFornecedorNome() + ")";
            }

            Transacao t = new Transacao(
                descTransacao,
                valorTransacao,
                dataPagamento,
                tipoTransacao,
                conta.getCategoria(),
                conta.getFornecedorNome(),
                conta.getFornecedorEmpresa()
            );
            t.setSafraId(conta.getSafraId());
            t.setContaId(conta.getId());

            new FinanceiroDAO().addTransacao(conn, t);

            String sqlUpdateConta = "UPDATE contas SET status='pago' WHERE id=?";
            try (PreparedStatement psConta = conn.prepareStatement(sqlUpdateConta)) {
                psConta.setInt(1, id);
                psConta.executeUpdate();
            }
            return true;
        });
    }

    public Conta getContaById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return getContaById(conn, id);
        }
    }

    private Conta getContaById(Connection conn, int id) throws SQLException {
        String sql = "SELECT * FROM contas WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public List<Conta> listContas(String statusFiltro) throws SQLException {
        List<Conta> contas = new ArrayList<>();
        String sql;
        switch (statusFiltro.toLowerCase()) {
            case "pendente":
                sql = "SELECT * FROM contas WHERE status='pendente' ORDER BY data_vencimento ASC";
                break;
            case "pago":
                sql = "SELECT * FROM contas WHERE status='pago' ORDER BY data_vencimento DESC";
                break;
            default:
                sql = "SELECT * FROM contas ORDER BY data_vencimento ASC";
        }
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                contas.add(mapRow(rs));
            }
        }
        return contas;
    }

    public List<Conta> listContasPorDescricaoLike(String partialDesc) throws SQLException {
        List<Conta> contas = new ArrayList<>();
        String sql = "SELECT * FROM contas WHERE descricao LIKE ? ORDER BY data_vencimento ASC";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, partialDesc + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    contas.add(mapRow(rs));
                }
            }
        }
        return contas;
    }

    public double getReceitaContasPorSafra(int safraId, String legacyPrefix) throws SQLException {
        String sql = (legacyPrefix != null && !legacyPrefix.isBlank())
            ? "SELECT COALESCE(SUM(valor), 0) AS total FROM contas WHERE tipo = 'receber' " +
              "AND (safra_id = ? OR (safra_id IS NULL AND descricao LIKE ?))"
            : "SELECT COALESCE(SUM(valor), 0) AS total FROM contas WHERE tipo = 'receber' AND safra_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, safraId);
            if (legacyPrefix != null && !legacyPrefix.isBlank()) {
                ps.setString(2, legacyPrefix + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("total");
                }
            }
        }
        return 0.0;
    }

    public List<Conta> listVendasAPrazoPorSafra(int safraId, String legacyPrefix) throws SQLException {
        List<Conta> contas = new ArrayList<>();
        String sql = (legacyPrefix != null && !legacyPrefix.isBlank())
            ? "SELECT * FROM contas WHERE tipo = 'receber' " +
              "AND (safra_id = ? OR (safra_id IS NULL AND descricao LIKE ?)) ORDER BY data_vencimento ASC"
            : "SELECT * FROM contas WHERE tipo = 'receber' AND safra_id = ? ORDER BY data_vencimento ASC";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, safraId);
            if (legacyPrefix != null && !legacyPrefix.isBlank()) {
                ps.setString(2, legacyPrefix + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    contas.add(mapRow(rs));
                }
            }
        }
        return contas;
    }

    public double getTotalPendente(String tipo) throws SQLException {
        String sql = "SELECT SUM(valor) AS total FROM contas WHERE status='pendente' AND tipo=?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("total");
                }
            }
        }
        return 0.0;
    }

    /**
     * Soma contas pendentes do tipo informado com vencimento até a dataLimite (inclusive vencidas).
     */
    public double getTotalPendenteAteData(String tipo, LocalDate dataLimite) throws SQLException {
        String sql = "SELECT COALESCE(SUM(valor), 0) AS total FROM contas " +
                     "WHERE status = 'pendente' AND tipo = ? AND data_vencimento <= ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo);
            ps.setString(2, dataLimite.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("total");
                }
            }
        }
        return 0.0;
    }

    public int getContagemContasVencidas() throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM contas WHERE status='pendente'" +
                     " AND data_vencimento < date('now')";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("total");
            }
        }
        return 0;
    }

    public int getContagemContasAVencer(int dias) throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM contas WHERE status='pendente'" +
                     " AND data_vencimento >= date('now')" +
                     " AND data_vencimento <= date('now', '+' || ? || ' days')";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, String.valueOf(dias));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("total");
                }
            }
        }
        return 0;
    }

    // --- Helpers ---
    private Conta mapRow(ResultSet rs) throws SQLException {
        Object safraObj = rs.getObject("safra_id");
        Integer safraId = safraObj != null ? ((Number) safraObj).intValue() : null;
        int parcelaAtual = rs.getInt("parcela_atual");
        int totalParcelas = rs.getInt("total_parcelas");

        return new Conta(
            rs.getInt("id"),
            rs.getString("descricao"),
            rs.getDouble("valor"),
            rs.getString("data_vencimento"),
            rs.getString("tipo"),
            rs.getString("status"),
            rs.getString("fornecedor_nome"),
            rs.getString("fornecedor_empresa"),
            rs.getString("data_criacao"),
            safraId,
            rs.getString("categoria"),
            parcelaAtual > 0 ? parcelaAtual : 1,
            totalParcelas > 0 ? totalParcelas : 1,
            rs.getString("grupo_parcelamento")
        );
    }
}
