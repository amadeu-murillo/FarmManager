package com.farmmanager.model;

/**
 * Modelo de transação financeira (receita ou despesa).
 * Suporta chaves estrangeiras opcionais (safra, funcionário, patrimônio, conta),
 * categoria e fornecedor/cliente estruturado.
 */
public class Transacao {
    private int id;
    private String descricao;
    private double valor; // Positivo para receita, negativo para despesa
    private String data; // YYYY-MM-DD
    private String tipo; // "receita" ou "despesa"
    private String dataHoraCriacao;

    private Integer safraId;
    private Integer funcionarioId;
    private Integer patrimonioId;
    private Integer contaId;
    private String categoria = "Geral";
    private String fornecedorNome;
    private String fornecedorEmpresa;

    public Transacao(String descricao, double valor, String data, String tipo) {
        this.descricao = descricao;
        this.valor = valor;
        this.data = data;
        this.tipo = tipo;
    }

    public Transacao(String descricao, double valor, String data, String tipo,
                     String categoria, String fornecedorNome, String fornecedorEmpresa) {
        this(descricao, valor, data, tipo);
        this.categoria = (categoria != null && !categoria.isBlank()) ? categoria : "Geral";
        this.fornecedorNome = fornecedorNome;
        this.fornecedorEmpresa = fornecedorEmpresa;
    }

    public Transacao(int id, String descricao, double valor, String data, String tipo) {
        this(descricao, valor, data, tipo);
        this.id = id;
        this.dataHoraCriacao = null;
    }

    public Transacao(int id, String descricao, double valor, String data, String tipo, String dataHoraCriacao) {
        this(descricao, valor, data, tipo);
        this.id = id;
        this.dataHoraCriacao = dataHoraCriacao;
    }

    public Transacao(int id, String descricao, double valor, String data, String tipo, String dataHoraCriacao,
                     Integer safraId, Integer funcionarioId, Integer patrimonioId, Integer contaId,
                     String categoria, String fornecedorNome, String fornecedorEmpresa) {
        this(id, descricao, valor, data, tipo, dataHoraCriacao);
        this.safraId = safraId;
        this.funcionarioId = funcionarioId;
        this.patrimonioId = patrimonioId;
        this.contaId = contaId;
        this.categoria = (categoria != null && !categoria.isBlank()) ? categoria : "Geral";
        this.fornecedorNome = fornecedorNome;
        this.fornecedorEmpresa = fornecedorEmpresa;
    }

    // Getters
    public int getId()                   { return id; }
    public String getDescricao()         { return descricao; }
    public double getValor()             { return valor; }
    public String getData()              { return data; }
    public String getTipo()              { return tipo; }
    public String getDataHoraCriacao()   { return dataHoraCriacao; }
    public Integer getSafraId()          { return safraId; }
    public Integer getFuncionarioId()    { return funcionarioId; }
    public Integer getPatrimonioId()     { return patrimonioId; }
    public Integer getContaId()          { return contaId; }
    public String getCategoria()         { return categoria; }
    public String getFornecedorNome()    { return fornecedorNome; }
    public String getFornecedorEmpresa() { return fornecedorEmpresa; }

    // Setters
    public void setId(int id)                              { this.id = id; }
    public void setDescricao(String descricao)             { this.descricao = descricao; }
    public void setValor(double valor)                     { this.valor = valor; }
    public void setData(String data)                       { this.data = data; }
    public void setTipo(String tipo)                       { this.tipo = tipo; }
    public void setSafraId(Integer safraId)                { this.safraId = safraId; }
    public void setFuncionarioId(Integer funcionarioId)    { this.funcionarioId = funcionarioId; }
    public void setPatrimonioId(Integer patrimonioId)      { this.patrimonioId = patrimonioId; }
    public void setContaId(Integer contaId)                { this.contaId = contaId; }
    public void setCategoria(String categoria)             { this.categoria = (categoria != null && !categoria.isBlank()) ? categoria : "Geral"; }
    public void setFornecedorNome(String fornecedorNome)   { this.fornecedorNome = fornecedorNome; }
    public void setFornecedorEmpresa(String fornecedorEmpresa) { this.fornecedorEmpresa = fornecedorEmpresa; }
}
