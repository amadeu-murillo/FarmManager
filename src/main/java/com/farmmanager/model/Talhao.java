package com.farmmanager.model;

import java.util.Objects;

public class Talhao {
    private int id;
    private String nome;
    private double areaHectares;

    public Talhao(String nome, double areaHectares) {
        this.nome = nome;
        this.areaHectares = areaHectares;
    }

    public Talhao(int id, String nome, double areaHectares) {
        this(nome, areaHectares);
        this.id = id;
    }

    public int getId()              { return id; }
    public String getNome()         { return nome; }
    public double getAreaHectares() { return areaHectares; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Talhao)) return false;
        return id == ((Talhao) o).id;
    }
    @Override public int hashCode() { return Objects.hash(id); }
    @Override public String toString() {
        return "Talhao{id=" + id + ", nome='" + nome + "', area=" + areaHectares + " ha}";
    }
}
