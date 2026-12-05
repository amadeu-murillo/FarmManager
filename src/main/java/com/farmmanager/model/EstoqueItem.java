package com.farmmanager.model;

import com.farmmanager.util.AppConstants;

import java.util.Objects;

/**
 * Modelo de item de estoque.
 * Inclui vínculo opcional à safra de origem (colheita) e estoque mínimo configurável.
 */
public class EstoqueItem {

    private int id;
    private String itemNome;
    private double quantidade;
    private String unidade;
    private double valorUnitario;
    private double valorTotal;
    private String fornecedorNome;
    private String fornecedorEmpresa;
    private String dataCriacao;
    private String dataModificacao;
    private Integer safraOrigemId;
    private double estoqueMinimo = AppConstants.LIMITE_BAIXO_ESTOQUE;

    /** Construtor para novo item (sem ID). */
    public EstoqueItem(String itemNome, double quantidade, String unidade,
                       double valorUnitario, double valorTotal,
                       String fornecedorNome, String fornecedorEmpresa) {
        this(itemNome, quantidade, unidade, valorUnitario, valorTotal,
             fornecedorNome, fornecedorEmpresa, null, AppConstants.LIMITE_BAIXO_ESTOQUE);
    }

    /** Construtor para novo item com safra de origem e estoque mínimo. */
    public EstoqueItem(String itemNome, double quantidade, String unidade,
                       double valorUnitario, double valorTotal,
                       String fornecedorNome, String fornecedorEmpresa,
                       Integer safraOrigemId, double estoqueMinimo) {
        this.itemNome = itemNome;
        this.quantidade = quantidade;
        this.unidade = unidade;
        this.valorUnitario = valorUnitario;
        this.valorTotal = valorTotal;
        this.fornecedorNome = fornecedorNome;
        this.fornecedorEmpresa = fornecedorEmpresa;
        this.safraOrigemId = safraOrigemId;
        this.estoqueMinimo = estoqueMinimo >= 0 ? estoqueMinimo : AppConstants.LIMITE_BAIXO_ESTOQUE;
    }

    /** Construtor legado para leitura do banco (10 args). */
    public EstoqueItem(int id, String itemNome, double quantidade, String unidade,
                       double valorUnitario, double valorTotal,
                       String fornecedorNome, String fornecedorEmpresa,
                       String dataCriacao, String dataModificacao) {
        this(id, itemNome, quantidade, unidade, valorUnitario, valorTotal,
             fornecedorNome, fornecedorEmpresa, dataCriacao, dataModificacao,
             null, AppConstants.LIMITE_BAIXO_ESTOQUE);
    }

    /** Construtor completo para leitura do banco. */
    public EstoqueItem(int id, String itemNome, double quantidade, String unidade,
                       double valorUnitario, double valorTotal,
                       String fornecedorNome, String fornecedorEmpresa,
                       String dataCriacao, String dataModificacao,
                       Integer safraOrigemId, double estoqueMinimo) {
        this(itemNome, quantidade, unidade, valorUnitario, valorTotal,
             fornecedorNome, fornecedorEmpresa, safraOrigemId, estoqueMinimo);
        this.id = id;
        this.dataCriacao = dataCriacao;
        this.dataModificacao = dataModificacao;
    }

    // Getters & Setters
    public int getId()                   { return id; }
    public String getItemNome()          { return itemNome; }
    public double getQuantidade()        { return quantidade; }
    public String getUnidade()           { return unidade; }
    public double getValorUnitario()     { return valorUnitario; }
    public double getValorTotal()        { return valorTotal; }
    public String getFornecedorNome()    { return fornecedorNome; }
    public String getFornecedorEmpresa() { return fornecedorEmpresa; }
    public String getDataCriacao()       { return dataCriacao; }
    public String getDataModificacao()   { return dataModificacao; }
    public Integer getSafraOrigemId()    { return safraOrigemId; }
    public double getEstoqueMinimo()     { return estoqueMinimo; }

    public void setSafraOrigemId(Integer safraOrigemId) { this.safraOrigemId = safraOrigemId; }
    public void setEstoqueMinimo(double estoqueMinimo)  { this.estoqueMinimo = estoqueMinimo; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof EstoqueItem)) return false;
        return id == ((EstoqueItem) o).id;
    }

    @Override public int hashCode() { return Objects.hash(id); }

    @Override
    public String toString() {
        return "EstoqueItem{id=" + id + ", nome='" + itemNome +
               "', qtd=" + quantidade + " " + unidade + "}";
    }
}
