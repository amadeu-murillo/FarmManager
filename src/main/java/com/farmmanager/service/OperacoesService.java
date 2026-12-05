package com.farmmanager.service;

import com.farmmanager.model.*;
import com.farmmanager.util.AppConstants;
import com.farmmanager.util.DateTimeUtil;

import java.sql.SQLException;
import java.time.LocalDate;

/**
 * Camada de serviços transacionais do FarmManager.
 * Garante atomicidade (Database.inTransaction) entre Estoque, Safras,
 * Patrimônio, Contas e Financeiro.
 */
public class OperacoesService {

    private final EstoqueDAO estoqueDAO = new EstoqueDAO();
    private final FinanceiroDAO financeiroDAO = new FinanceiroDAO();
    private final ContaDAO contaDAO = new ContaDAO();
    private final AtividadeSafraDAO atividadeSafraDAO = new AtividadeSafraDAO();
    private final SafraDAO safraDAO = new SafraDAO();
    private final PatrimonioDAO patrimonioDAO = new PatrimonioDAO();
    private final ManutencaoDAO manutencaoDAO = new ManutencaoDAO();

    public void registrarCompraEstoque(EstoqueItem item, boolean registrarFinanceiro,
                                       String tipoPagamento, LocalDate dataVencimento,
                                       int parcelas, String categoria) throws SQLException {
        Database.inTransaction(conn -> {
            estoqueDAO.addEstoque(conn, item);
            if (registrarFinanceiro) {
                String data = DateTimeUtil.getCurrentDate();
                String cat = (categoria != null && !categoria.isBlank()) ? categoria : "Insumos e Sementes";
                if ("À Vista".equals(tipoPagamento)) {
                    Transacao t = new Transacao(
                        "Compra (à vista): " + item.getItemNome(),
                        -item.getValorTotal(),
                        data,
                        AppConstants.TIPO_DESPESA,
                        cat,
                        item.getFornecedorNome(),
                        item.getFornecedorEmpresa()
                    );
                    financeiroDAO.addTransacao(conn, t);
                } else {
                    String venc = dataVencimento != null
                        ? dataVencimento.toString() : LocalDate.now().plusDays(30).toString();
                    Conta c = new Conta(
                        "Compra (a prazo): " + item.getItemNome(),
                        item.getValorTotal(),
                        venc,
                        AppConstants.TIPO_PAGAR,
                        AppConstants.STATUS_CONTA_PENDENTE,
                        item.getFornecedorNome(),
                        item.getFornecedorEmpresa()
                    );
                    c.setCategoria(cat);
                    contaDAO.addContasParceladas(conn, c, parcelas);
                }
            }
            return null;
        });
    }

    public void registrarVendaEstoque(EstoqueItem item, double qtd, double precoUnit,
                                      String tipoPagamento, LocalDate dataVencimento,
                                      int parcelas, String clienteNome, String clienteEmpresa) throws SQLException {
        Database.inTransaction(conn -> {
            estoqueDAO.consumirEstoque(conn, item.getId(), qtd);
            double receita = qtd * precoUnit;
            double custo = qtd * item.getValorUnitario();
            String data = DateTimeUtil.getCurrentDate();
            String desc = "Venda de " + item.getItemNome()
                + (clienteNome != null && !clienteNome.isBlank() ? " (" + clienteNome + ")" : "");
            Integer safraId = item.getSafraOrigemId();
            String cat = safraId != null ? "Venda de Safra" : "Venda de Estoque";

            atividadeSafraDAO.addAtividade(conn, new AtividadeSafra(
                null, desc, data, item.getId(), qtd, custo));

            if ("À Vista".equals(tipoPagamento)) {
                Transacao t = new Transacao(desc, receita, data, AppConstants.TIPO_RECEITA,
                                            cat, clienteNome, clienteEmpresa);
                t.setSafraId(safraId);
                financeiroDAO.addTransacao(conn, t);
            } else {
                String venc = dataVencimento != null
                    ? dataVencimento.toString() : LocalDate.now().plusDays(30).toString();
                Conta c = new Conta(desc, receita, venc,
                    AppConstants.TIPO_RECEBER, AppConstants.STATUS_CONTA_PENDENTE,
                    clienteNome, clienteEmpresa);
                c.setSafraId(safraId);
                c.setCategoria(cat);
                contaDAO.addContasParceladas(conn, c, parcelas);
            }
            return null;
        });
    }

    public void registrarConsumoInterno(EstoqueItem item, double qtd, String descricao) throws SQLException {
        Database.inTransaction(conn -> {
            estoqueDAO.consumirEstoque(conn, item.getId(), qtd);
            String desc = "Uso Interno: " + descricao;
            atividadeSafraDAO.addAtividade(conn, new AtividadeSafra(
                null, desc, DateTimeUtil.getCurrentDate(),
                item.getId(), qtd, qtd * item.getValorUnitario()));
            return null;
        });
    }

    public void lancarAtividadeSafra(SafraInfo safra, AtividadeSafra atividade) throws SQLException {
        Database.inTransaction(conn -> {
            atividadeSafraDAO.addAtividade(conn, atividade);
            if (atividade.getItemConsumidoId() != null && atividade.getItemConsumidoId() > 0) {
                estoqueDAO.consumirEstoque(conn, atividade.getItemConsumidoId(), atividade.getQuantidadeConsumida());
            } else if (atividade.getCustoTotalAtividade() > 0) {
                String descFin = "Custo Safra (" + safra.getCultura() + "): " + atividade.getDescricao();
                Transacao t = new Transacao(
                    descFin,
                    -atividade.getCustoTotalAtividade(),
                    atividade.getData(),
                    AppConstants.TIPO_DESPESA,
                    "Operações de Safra",
                    null,
                    null
                );
                t.setSafraId(safra.getId());
                financeiroDAO.addTransacao(conn, t);
            }
            return null;
        });
    }

    /**
     * Remove uma atividade de safra de forma atômica, estornando ao estoque caso tenha consumido insumo.
     */
    public void removerAtividadeSafra(int atividadeId) throws SQLException {
        Database.inTransaction(conn -> {
            AtividadeSafra ativ = atividadeSafraDAO.getAtividadeById(conn, atividadeId);
            if (ativ == null) {
                return null;
            }
            if (ativ.getItemConsumidoId() != null && ativ.getItemConsumidoId() > 0 && ativ.getQuantidadeConsumida() > 0) {
                estoqueDAO.estornarEstoque(conn, ativ.getItemConsumidoId(), ativ.getQuantidadeConsumida());
            }
            atividadeSafraDAO.removerAtividade(conn, atividadeId);
            return null;
        });
    }

    public String registrarColheita(SafraInfo safra, double totalSacos, double valorPorSaco,
                                    LocalDate dataColheita) throws SQLException {
        double producaoKg = totalSacos * AppConstants.KG_POR_SACO;
        double valorTotal = totalSacos * valorPorSaco;
        String dataStr = (dataColheita != null ? dataColheita : LocalDate.now()).toString();
        String nomeItem = safra.getCultura() + " (Colheita " + safra.getAnoInicio() + " - " + safra.getTalhaoNome() + ")";

        Database.inTransaction(conn -> {
            safraDAO.updateProducaoSafra(conn, safra.getId(), producaoKg, dataStr);
            EstoqueItem itemColheita = new EstoqueItem(
                nomeItem,
                totalSacos,
                "sacos",
                valorPorSaco,
                valorTotal,
                null,
                null,
                safra.getId(),
                0.0
            );
            estoqueDAO.addEstoque(conn, itemColheita);
            return null;
        });
        return nomeItem;
    }

    public void registrarAquisicaoPatrimonio(Patrimonio p, boolean registrarFinanceiro) throws SQLException {
        Database.inTransaction(conn -> {
            int patId = patrimonioDAO.addPatrimonio(conn, p);
            if (registrarFinanceiro) {
                Transacao t = new Transacao(
                    "Aquisição Ativo: " + p.getNome(),
                    -p.getValorAquisicao(),
                    p.getDataAquisicao(),
                    AppConstants.TIPO_DESPESA,
                    "Aquisição de Patrimônio",
                    null,
                    null
                );
                t.setPatrimonioId(patId);
                financeiroDAO.addTransacao(conn, t);
            }
            return null;
        });
    }

    public void registrarManutencao(Patrimonio ativo, String descricao, LocalDate data,
                                    EstoqueItem item, double qtd, double custoAdicional,
                                    String tipoPagamento, LocalDate vencimento, int parcelas,
                                    String fornNome, String fornEmpresa) throws SQLException {
        Database.inTransaction(conn -> {
            double custoItem = (item != null) ? (item.getValorUnitario() * qtd) : 0.0;
            double custoTotal = custoItem + custoAdicional;
            String dataStr = (data != null ? data : LocalDate.now()).toString();

            manutencaoDAO.addManutencao(conn, new Manutencao(ativo.getId(), dataStr, descricao, custoTotal));

            if (item != null) {
                estoqueDAO.consumirEstoque(conn, item.getId(), qtd);
                atividadeSafraDAO.addAtividade(conn, new AtividadeSafra(
                    null,
                    "Manutenção (" + ativo.getNome() + "): " + descricao,
                    dataStr,
                    item.getId(),
                    qtd,
                    custoItem
                ));
            }

            if (custoAdicional > 0) {
                String descFin = "Manutenção (Mão de Obra): " + ativo.getNome() + " (" + descricao + ")";
                if ("À Vista".equals(tipoPagamento)) {
                    Transacao t = new Transacao(
                        descFin, -custoAdicional, dataStr, AppConstants.TIPO_DESPESA,
                        "Manutenção de Máquinas", fornNome, fornEmpresa
                    );
                    t.setPatrimonioId(ativo.getId());
                    financeiroDAO.addTransacao(conn, t);
                } else {
                    String venc = vencimento != null
                        ? vencimento.toString() : LocalDate.now().plusDays(30).toString();
                    Conta c = new Conta(
                        descFin, custoAdicional, venc,
                        AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PENDENTE,
                        fornNome, fornEmpresa
                    );
                    c.setCategoria("Manutenção de Máquinas");
                    contaDAO.addContasParceladas(conn, c, parcelas);
                }
            }

            patrimonioDAO.updateStatus(conn, ativo.getId(), AppConstants.STATUS_PAT_MANUTENCAO);
            return null;
        });
    }

    public void venderPatrimonio(Patrimonio ativo, double valorVenda) throws SQLException {
        Database.inTransaction(conn -> {
            Transacao t = new Transacao(
                "Venda Ativo: " + ativo.getNome(),
                valorVenda,
                DateTimeUtil.getCurrentDate(),
                AppConstants.TIPO_RECEITA,
                "Venda de Ativo",
                null,
                null
            );
            financeiroDAO.addTransacao(conn, t);
            patrimonioDAO.removerPatrimonio(conn, ativo.getId());
            return null;
        });
    }

    public void pagarFuncionario(Funcionario func, String descricao, double valor, LocalDate data) throws SQLException {
        String dataStr = (data != null ? data : LocalDate.now()).toString();
        Transacao t = new Transacao(
            descricao,
            -Math.abs(valor),
            dataStr,
            AppConstants.TIPO_DESPESA,
            "Mão de Obra / Salários",
            func.getNome(),
            null
        );
        t.setFuncionarioId(func.getId());
        financeiroDAO.addTransacao(t);
    }

    public SafraResumoFinanceiro calcularResumoSafra(SafraInfo safra) throws SQLException {
        double custo = atividadeSafraDAO.getCustoTotalPorSafra(safra.getId());
        if (!AppConstants.STATUS_SAFRA_COLHIDA.equalsIgnoreCase(safra.getStatus())) {
            return new SafraResumoFinanceiro(
                safra.getId(), custo, 0.0, 0.0, -custo, safra.getAreaHectares(), 0.0
            );
        }

        String legacyItem = safra.getCultura() + " (Colheita " + safra.getAnoInicio() + ")";
        String legacyPrefix = "Venda de " + legacyItem;

        double avista = financeiroDAO.getReceitaAVistaPorSafra(safra.getId(), legacyPrefix);
        double aprazo = contaDAO.getReceitaContasPorSafra(safra.getId(), legacyPrefix);
        double receita = avista + aprazo;
        double estoque = estoqueDAO.getValorEmEstoquePorSafra(safra.getId(), legacyItem);
        double lucro = (receita + estoque) - custo;

        return new SafraResumoFinanceiro(
            safra.getId(), custo, receita, estoque, lucro,
            safra.getAreaHectares(), safra.getProducaoTotalSacos()
        );
    }
}
