package com.farmmanager.model;

import com.farmmanager.util.AppConstants;

/**
 * DTO para carregar a lista de safras com informações do talhão (JOIN).
 */
public class SafraInfo {

    private final int id;
    private final String cultura;
    private final String anoInicio;
    private final double producaoTotalKg;
    private final String talhaoNome;
    private final double areaHectares;
    private final String status;
    private final String dataModificacao;
    private final String dataColheita;

    public SafraInfo(int id, String cultura, String ano, String talhaoNome,
                     double producao, double areaHectares, String status, String dataModificacao) {
        this(id, cultura, ano, talhaoNome, producao, areaHectares, status, dataModificacao, null);
    }

    public SafraInfo(int id, String cultura, String ano, String talhaoNome,
                     double producao, double areaHectares, String status,
                     String dataModificacao, String dataColheita) {
        this.id = id;
        this.cultura = cultura;
        this.anoInicio = ano;
        this.talhaoNome = talhaoNome;
        this.producaoTotalKg = producao;
        this.areaHectares = areaHectares;
        this.status = status;
        this.dataModificacao = dataModificacao;
        this.dataColheita = dataColheita;
    }

    // Getters
    public int getId()                  { return id; }
    public String getCultura()          { return cultura; }
    public String getAnoInicio()        { return anoInicio; }
    public double getProducaoTotalKg()  { return producaoTotalKg; }
    public String getTalhaoNome()       { return talhaoNome; }
    public double getAreaHectares()     { return areaHectares; }
    public String getStatus()           { return status; }
    public String getDataModificacao()  { return dataModificacao; }
    public String getDataColheita()     { return dataColheita; }

    /**
     * Retorna a data efetiva da colheita: dataColheita quando preenchida,
     * caso contrário fallback para dataModificacao.
     */
    public String getDataColheitaEfetiva() {
        if (dataColheita != null && !dataColheita.isBlank()) {
            return dataColheita;
        }
        return dataModificacao;
    }

    /**
     * Calcula a produção em sacos por hectare.
     */
    public double getProducaoSacosPorHectare() {
        if (areaHectares <= 0 || producaoTotalKg <= 0) {
            return 0.0;
        }
        return getProducaoTotalSacos() / areaHectares;
    }

    /**
     * Calcula a produção total em sacos (60 kg).
     */
    public double getProducaoTotalSacos() {
        if (producaoTotalKg <= 0) {
            return 0.0;
        }
        return producaoTotalKg / AppConstants.KG_POR_SACO;
    }
}
