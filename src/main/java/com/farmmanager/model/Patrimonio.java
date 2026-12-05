package com.farmmanager.model;

import java.util.Objects;

public class Patrimonio {

    private int id;
    private String nome;
    private String tipo;
    private String dataAquisicao;
    private double valorAquisicao;
    private String status;
    private String dataCriacao;
    private String dataModificacao;

    public Patrimonio(String nome, String tipo, String dataAquisicao,
                      double valorAquisicao, String status) {
        this.nome = nome;
        this.tipo = tipo;
        this.dataAquisicao = dataAquisicao;
        this.valorAquisicao = valorAquisicao;
        this.status = status;
    }

    public Patrimonio(int id, String nome, String tipo, String dataAquisicao,
                      double valorAquisicao, String status,
                      String dataCriacao, String dataModificacao) {
        this(nome, tipo, dataAquisicao, valorAquisicao, status);
        this.id = id;
        this.dataCriacao = dataCriacao;
        this.dataModificacao = dataModificacao;
    }

    public int getId()                  { return id; }
    public String getNome()             { return nome; }
    public String getTipo()             { return tipo; }
    public String getDataAquisicao()    { return dataAquisicao; }
    public double getValorAquisicao()   { return valorAquisicao; }
    public String getStatus()           { return status; }
    public String getDataCriacao()      { return dataCriacao; }
    public String getDataModificacao()  { return dataModificacao; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Patrimonio)) return false;
        return id == ((Patrimonio) o).id;
    }
    @Override public int hashCode() { return Objects.hash(id); }
    @Override
    public String toString() {
        return "Patrimonio{id=" + id + ", nome='" + nome + "', status='" + status + "'}";
    }
}
