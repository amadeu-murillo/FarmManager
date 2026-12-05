package com.farmmanager.model;

/**
 * Classe Modelo que representa um lançamento futuro (Conta a Pagar ou Conta a Receber),
 * com suporte a vínculo de safra, categoria e parcelamento.
 */
public class Conta {
    private int id;
    private String descricao;
    private double valor; // Sempre positivo. O 'tipo' define se é despesa ou receita.
    private String dataVencimento; // YYYY-MM-DD
    private String tipo; // "pagar" ou "receber"
    private String status; // "pendente" ou "pago"
    private String fornecedorNome;
    private String fornecedorEmpresa;
    private String dataCriacao;

    private Integer safraId;
    private String categoria = "Geral";
    private int parcelaAtual = 1;
    private int totalParcelas = 1;
    private String grupoParcelamento;

    // Construtor para criar (sem ID)
    public Conta(String descricao, double valor, String dataVencimento, String tipo, String status,
                 String fornecedorNome, String fornecedorEmpresa) {
        this.descricao = descricao;
        this.valor = valor;
        this.dataVencimento = dataVencimento;
        this.tipo = tipo;
        this.status = status;
        this.fornecedorNome = fornecedorNome;
        this.fornecedorEmpresa = fornecedorEmpresa;
    }

    // Construtor para ler (com ID, legado)
    public Conta(int id, String descricao, double valor, String dataVencimento, String tipo, String status,
                 String fornecedorNome, String fornecedorEmpresa, String dataCriacao) {
        this(descricao, valor, dataVencimento, tipo, status, fornecedorNome, fornecedorEmpresa);
        this.id = id;
        this.dataCriacao = dataCriacao;
    }

    // Construtor completo para leitura do banco
    public Conta(int id, String descricao, double valor, String dataVencimento, String tipo, String status,
                 String fornecedorNome, String fornecedorEmpresa, String dataCriacao,
                 Integer safraId, String categoria, int parcelaAtual, int totalParcelas, String grupoParcelamento) {
        this(id, descricao, valor, dataVencimento, tipo, status, fornecedorNome, fornecedorEmpresa, dataCriacao);
        this.safraId = safraId;
        this.categoria = (categoria != null && !categoria.isBlank()) ? categoria : "Geral";
        this.parcelaAtual = parcelaAtual > 0 ? parcelaAtual : 1;
        this.totalParcelas = totalParcelas > 0 ? totalParcelas : 1;
        this.grupoParcelamento = grupoParcelamento;
    }

    // Construtor antigo (sem fornecedor) - mantido para compatibilidade
    public Conta(int id, String descricao, double valor, String dataVencimento, String tipo, String status, String dataCriacao) {
        this(id, descricao, valor, dataVencimento, tipo, status, null, null, dataCriacao);
    }

    // Construtor antigo (sem fornecedor e sem ID) - mantido para compatibilidade
    public Conta(String descricao, double valor, String dataVencimento, String tipo, String status) {
        this(descricao, valor, dataVencimento, tipo, status, null, null);
    }

    // Getters
    public int getId()                    { return id; }
    public String getDescricao()          { return descricao; }
    public double getValor()              { return valor; }
    public String getDataVencimento()     { return dataVencimento; }
    public String getTipo()               { return tipo; }
    public String getStatus()             { return status; }
    public String getFornecedorNome()     { return fornecedorNome; }
    public String getFornecedorEmpresa()  { return fornecedorEmpresa; }
    public String getDataCriacao()        { return dataCriacao; }
    public Integer getSafraId()           { return safraId; }
    public String getCategoria()          { return categoria; }
    public int getParcelaAtual()          { return parcelaAtual; }
    public int getTotalParcelas()         { return totalParcelas; }
    public String getGrupoParcelamento()  { return grupoParcelamento; }

    public String getParcelaDisplay() {
        return totalParcelas > 1 ? parcelaAtual + "/" + totalParcelas : "Única";
    }

    // Setters
    public void setId(int id)                                { this.id = id; }
    public void setDescricao(String descricao)               { this.descricao = descricao; }
    public void setValor(double valor)                       { this.valor = valor; }
    public void setDataVencimento(String dataVencimento)     { this.dataVencimento = dataVencimento; }
    public void setTipo(String tipo)                         { this.tipo = tipo; }
    public void setStatus(String status)                     { this.status = status; }
    public void setFornecedorNome(String fornecedorNome)     { this.fornecedorNome = fornecedorNome; }
    public void setFornecedorEmpresa(String fornecedorEmpresa) { this.fornecedorEmpresa = fornecedorEmpresa; }
    public void setSafraId(Integer safraId)                  { this.safraId = safraId; }
    public void setCategoria(String categoria)               { this.categoria = (categoria != null && !categoria.isBlank()) ? categoria : "Geral"; }
    public void setParcelaAtual(int parcelaAtual)            { this.parcelaAtual = parcelaAtual > 0 ? parcelaAtual : 1; }
    public void setTotalParcelas(int totalParcelas)          { this.totalParcelas = totalParcelas > 0 ? totalParcelas : 1; }
    public void setGrupoParcelamento(String grupoParcelamento) { this.grupoParcelamento = grupoParcelamento; }
}
