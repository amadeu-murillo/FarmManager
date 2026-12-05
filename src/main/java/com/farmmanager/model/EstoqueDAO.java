package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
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
 * DAO para a tabela 'estoque'.
 * Suporta operações dentro de transações externas (Connection) e estoque mínimo por item.
 */
public class EstoqueDAO {

    public boolean addEstoque(EstoqueItem item) throws SQLException {
        return Database.inTransaction(conn -> addEstoque(conn, item));
    }

    public boolean addEstoque(Connection conn, EstoqueItem item) throws SQLException {
        String sqlSelect = "SELECT id, quantidade, valor_total, safra_origem_id, estoque_minimo FROM estoque WHERE item_nome = ?";
        String sqlUpdate = "UPDATE estoque SET quantidade=?, valor_total=?, valor_unitario=?," +
                           " fornecedor_nome=?, fornecedor_empresa=?, safra_origem_id=?, estoque_minimo=?, data_modificacao=? WHERE id=?";
        String sqlInsert = "INSERT INTO estoque(item_nome, quantidade, unidade, valor_unitario," +
                           " valor_total, fornecedor_nome, fornecedor_empresa, safra_origem_id, estoque_minimo," +
                           " data_criacao, data_modificacao) VALUES(?,?,?,?,?,?,?,?,?,?,?)";

        String now = DateTimeUtil.getCurrentTimestamp();

        try (PreparedStatement psSel = conn.prepareStatement(sqlSelect)) {
            psSel.setString(1, item.getItemNome());

            try (ResultSet rs = psSel.executeQuery()) {
                if (rs.next()) {
                    int id = rs.getInt("id");
                    double oldQty = rs.getDouble("quantidade");
                    double oldTotal = rs.getDouble("valor_total");
                    double newQty = oldQty + item.getQuantidade();
                    double newTotal = oldTotal + item.getValorTotal();
                    double newUnit = (newQty > 0) ? (newTotal / newQty) : 0.0;

                    Integer existingSafra = getNullableInt(rs, "safra_origem_id");
                    Integer safraOrigem = item.getSafraOrigemId() != null ? item.getSafraOrigemId() : existingSafra;
                    double estMin = item.getEstoqueMinimo() > 0 ? item.getEstoqueMinimo() : rs.getDouble("estoque_minimo");

                    try (PreparedStatement psUpd = conn.prepareStatement(sqlUpdate)) {
                        psUpd.setDouble(1, newQty);
                        psUpd.setDouble(2, newTotal);
                        psUpd.setDouble(3, newUnit);
                        psUpd.setString(4, item.getFornecedorNome());
                        psUpd.setString(5, item.getFornecedorEmpresa());
                        if (safraOrigem != null) {
                            psUpd.setInt(6, safraOrigem);
                        } else {
                            psUpd.setNull(6, Types.INTEGER);
                        }
                        psUpd.setDouble(7, estMin);
                        psUpd.setString(8, now);
                        psUpd.setInt(9, id);
                        psUpd.executeUpdate();
                    }
                } else {
                    try (PreparedStatement psIns = conn.prepareStatement(sqlInsert)) {
                        psIns.setString(1, item.getItemNome());
                        psIns.setDouble(2, item.getQuantidade());
                        psIns.setString(3, item.getUnidade());
                        psIns.setDouble(4, item.getValorUnitario());
                        psIns.setDouble(5, item.getValorTotal());
                        psIns.setString(6, item.getFornecedorNome());
                        psIns.setString(7, item.getFornecedorEmpresa());
                        if (item.getSafraOrigemId() != null) {
                            psIns.setInt(8, item.getSafraOrigemId());
                        } else {
                            psIns.setNull(8, Types.INTEGER);
                        }
                        psIns.setDouble(9, item.getEstoqueMinimo());
                        psIns.setString(10, now);
                        psIns.setString(11, now);
                        psIns.executeUpdate();
                    }
                }
            }
        }
        return true;
    }

    public boolean updateEstoqueItem(int id, String nome, String unidade,
                                     String fornecedorNome, String fornecedorEmpresa) throws SQLException {
        return updateEstoqueItem(id, nome, unidade, fornecedorNome, fornecedorEmpresa,
                                 AppConstants.LIMITE_BAIXO_ESTOQUE);
    }

    public boolean updateEstoqueItem(int id, String nome, String unidade,
                                     String fornecedorNome, String fornecedorEmpresa,
                                     double estoqueMinimo) throws SQLException {
        String sql = "UPDATE estoque SET item_nome=?, unidade=?, fornecedor_nome=?," +
                     " fornecedor_empresa=?, estoque_minimo=?, data_modificacao=? WHERE id=?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nome);
            ps.setString(2, unidade);
            ps.setString(3, fornecedorNome);
            ps.setString(4, fornecedorEmpresa);
            ps.setDouble(5, estoqueMinimo >= 0 ? estoqueMinimo : AppConstants.LIMITE_BAIXO_ESTOQUE);
            ps.setString(6, DateTimeUtil.getCurrentTimestamp());
            ps.setInt(7, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean consumirEstoque(int id, double qtdConsumir) throws SQLException {
        return Database.inTransaction(conn -> consumirEstoque(conn, id, qtdConsumir));
    }

    /**
     * Estorna (devolve) uma quantidade ao estoque existente dentro de uma transação,
     * recalculando valor_total e data_modificacao.
     */
    public void estornarEstoque(Connection conn, int id, double qtdEstornar) throws SQLException {
        if (qtdEstornar <= 0) {
            return;
        }
        String sqlSel = "SELECT quantidade, valor_unitario FROM estoque WHERE id=?";
        String sqlUpd = "UPDATE estoque SET quantidade=?, valor_total=?, data_modificacao=? WHERE id=?";
        try (PreparedStatement psSel = conn.prepareStatement(sqlSel)) {
            psSel.setInt(1, id);
            try (ResultSet rs = psSel.executeQuery()) {
                if (!rs.next()) {
                    return;
                }
                double novaQtd = rs.getDouble("quantidade") + qtdEstornar;
                double valorUnit = rs.getDouble("valor_unitario");
                double novoValorTotal = novaQtd * valorUnit;
                try (PreparedStatement psUpd = conn.prepareStatement(sqlUpd)) {
                    psUpd.setDouble(1, novaQtd);
                    psUpd.setDouble(2, novoValorTotal);
                    psUpd.setString(3, DateTimeUtil.getCurrentTimestamp());
                    psUpd.setInt(4, id);
                    psUpd.executeUpdate();
                }
            }
        }
    }

    public boolean consumirEstoque(Connection conn, int id, double qtdConsumir) throws SQLException {
        String sqlSel = "SELECT quantidade, valor_unitario FROM estoque WHERE id=?";
        String sqlUpd = "UPDATE estoque SET quantidade=?, valor_total=?, data_modificacao=? WHERE id=?";

        double qtdAtual;
        double valorUnit;
        try (PreparedStatement psSel = conn.prepareStatement(sqlSel)) {
            psSel.setInt(1, id);
            try (ResultSet rs = psSel.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Item de estoque não encontrado: " + id);
                }
                qtdAtual = rs.getDouble("quantidade");
                valorUnit = rs.getDouble("valor_unitario");
            }
        }

        if (qtdAtual < qtdConsumir) {
            throw new IllegalStateException(
                String.format("Estoque insuficiente. Disponível: %.2f", qtdAtual));
        }

        double novaQtd = qtdAtual - qtdConsumir;
        double novoTotal = novaQtd * valorUnit;

        try (PreparedStatement psUpd = conn.prepareStatement(sqlUpd)) {
            psUpd.setDouble(1, novaQtd);
            psUpd.setDouble(2, novoTotal);
            psUpd.setString(3, DateTimeUtil.getCurrentTimestamp());
            psUpd.setInt(4, id);
            psUpd.executeUpdate();
        }
        return true;
    }

    public boolean removerItem(int id) throws SQLException {
        String sql = "DELETE FROM estoque WHERE id=?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public List<EstoqueItem> listEstoque() throws SQLException {
        List<EstoqueItem> lista = new ArrayList<>();
        String sql = "SELECT * FROM estoque ORDER BY item_nome ASC";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                lista.add(mapRow(rs));
            }
        }
        return lista;
    }

    public EstoqueItem getItemById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return getItemById(conn, id);
        }
    }

    public EstoqueItem getItemById(Connection conn, int id) throws SQLException {
        String sql = "SELECT * FROM estoque WHERE id=?";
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

    public EstoqueItem getEstoqueItemPorNome(String nome) throws SQLException {
        String sql = "SELECT * FROM estoque WHERE item_nome = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nome);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public double getValorTotalEmEstoque() throws SQLException {
        String sql = "SELECT SUM(valor_total) AS total FROM estoque";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getDouble("total");
            }
        }
        return 0.0;
    }

    /**
     * Retorna o valor em estoque pertencente à safra (por FK safra_origem_id,
     * com fallback seguro para itens legados sem safra_origem_id).
     */
    public double getValorEmEstoquePorSafra(int safraId, String legacyNome) throws SQLException {
        String sqlFk = "SELECT COALESCE(SUM(valor_total), 0) AS total FROM estoque WHERE safra_origem_id = ?";
        try (Connection conn = Database.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(sqlFk)) {
                ps.setInt(1, safraId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        double total = rs.getDouble("total");
                        if (total > 0) {
                            return total;
                        }
                    }
                }
            }
            if (legacyNome != null && !legacyNome.isBlank()) {
                String sqlLegacy = "SELECT COALESCE(SUM(valor_total), 0) AS total FROM estoque " +
                                   "WHERE safra_origem_id IS NULL AND item_nome = ?";
                try (PreparedStatement ps = conn.prepareStatement(sqlLegacy)) {
                    ps.setString(1, legacyNome);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return rs.getDouble("total");
                        }
                    }
                }
            }
        }
        return 0.0;
    }

    /** Conta itens com quantidade abaixo ou igual ao estoque mínimo do item (ou padrão). */
    public int getContagemItensEstoqueBaixo() throws SQLException {
        String sql = "SELECT COUNT(*) AS total FROM estoque WHERE quantidade <= COALESCE(estoque_minimo, ?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, AppConstants.LIMITE_BAIXO_ESTOQUE);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("total");
                }
            }
        }
        return 0;
    }

    // --- Helpers ---
    private EstoqueItem mapRow(ResultSet rs) throws SQLException {
        Integer safraOrigem = getNullableInt(rs, "safra_origem_id");
        Object estMinObj = rs.getObject("estoque_minimo");
        double estMin = estMinObj != null ? ((Number) estMinObj).doubleValue() : AppConstants.LIMITE_BAIXO_ESTOQUE;

        return new EstoqueItem(
            rs.getInt("id"),
            rs.getString("item_nome"),
            rs.getDouble("quantidade"),
            rs.getString("unidade"),
            rs.getDouble("valor_unitario"),
            rs.getDouble("valor_total"),
            rs.getString("fornecedor_nome"),
            rs.getString("fornecedor_empresa"),
            rs.getString("data_criacao"),
            rs.getString("data_modificacao"),
            safraOrigem,
            estMin
        );
    }

    private Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        Object val = rs.getObject(column);
        return val != null ? ((Number) val).intValue() : null;
    }
}
