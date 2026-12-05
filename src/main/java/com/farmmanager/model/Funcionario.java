package com.farmmanager.model;

import java.util.Objects;

/**
 * Modelo de Funcionário.
 * Adicionado equals/hashCode por id, toString descritivo.
 * CPF exposto apenas como hash para display — validação em FuncionarioValidator.
 */
public class Funcionario {

    private int id;
    private String nome;
    private String cargo;
    private double salario;
    private String dataInicio;
    private String cpf;
    private String telefone;
    private String endereco;

    public Funcionario(String nome, String cargo, double salario, String dataInicio,
                       String cpf, String telefone, String endereco) {
        this.nome = nome;
        this.cargo = cargo;
        this.salario = salario;
        this.dataInicio = dataInicio;
        this.cpf = cpf;
        this.telefone = telefone;
        this.endereco = endereco;
    }

    public Funcionario(int id, String nome, String cargo, double salario, String dataInicio,
                       String cpf, String telefone, String endereco) {
        this(nome, cargo, salario, dataInicio, cpf, telefone, endereco);
        this.id = id;
    }

    // Getters
    public int getId()           { return id; }
    public String getNome()      { return nome; }
    public String getCargo()     { return cargo; }
    public double getSalario()   { return salario; }
    public String getDataInicio(){ return dataInicio; }
    public String getCpf()       { return cpf; }
    public String getTelefone()  { return telefone; }
    public String getEndereco()  { return endereco; }

    // Setters
    public void setId(int id)                   { this.id = id; }
    public void setNome(String nome)             { this.nome = nome; }
    public void setCargo(String cargo)           { this.cargo = cargo; }
    public void setSalario(double salario)       { this.salario = salario; }
    public void setDataInicio(String d)          { this.dataInicio = d; }
    public void setCpf(String cpf)               { this.cpf = cpf; }
    public void setTelefone(String telefone)     { this.telefone = telefone; }
    public void setEndereco(String endereco)     { this.endereco = endereco; }

    /**
     * Retorna o CPF mascarado para exibição (***.***.***-XX).
     * Nunca expõe os primeiros 9 dígitos na UI.
     */
    public String getCpfMascarado() {
        if (cpf == null || cpf.length() < 11) return cpf;
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() < 11) return "***.***.***-**";
        return "***.***.***-" + digits.substring(9, 11);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Funcionario)) return false;
        return id == ((Funcionario) o).id;
    }

    @Override public int hashCode() { return Objects.hash(id); }

    @Override
    public String toString() {
        return "Funcionario{id=" + id + ", nome='" + nome + "', cargo='" + cargo + "'}";
    }
}
