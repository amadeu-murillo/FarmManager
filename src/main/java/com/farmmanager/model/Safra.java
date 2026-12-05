package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
import java.util.Objects;

/**
 * Safra — adicionado equals, hashCode, toString.
 */
public class Safra {
    private int id;
    private String cultura;
    private String anoInicio;
    private String status;
    private int talhaoId;
    private double producaoTotalKg;

    public Safra(String cultura, String anoInicio, int talhaoId, String status) {
        this.cultura = cultura;
        this.anoInicio = anoInicio;
        this.talhaoId = talhaoId;
        this.status = status;
    }

    public Safra(int id, String cultura, String anoInicio, int talhaoId,
                 double producao, String status) {
        this(cultura, anoInicio, talhaoId, status);
        this.id = id;
        this.producaoTotalKg = producao;
    }

    public int getId()                   { return id; }
    public String getCultura()           { return cultura; }
    public String getAnoInicio()         { return anoInicio; }
    public String getStatus()            { return status; }
    public int getTalhaoId()             { return talhaoId; }
    public double getProducaoTotalKg()   { return producaoTotalKg; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Safra)) return false;
        return id == ((Safra) o).id;
    }
    @Override public int hashCode() { return Objects.hash(id); }
    @Override
    public String toString() {
        return "Safra{id=" + id + ", cultura='" + cultura +
               "', ano='" + anoInicio + "', status='" + status + "'}";
    }
}
