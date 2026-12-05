package com.farmmanager.model;

/**
 * Resumo financeiro e de rentabilidade de uma safra,
 * incluindo custo por hectare e ponto de equilíbrio (break-even por saca).
 */
public class SafraResumoFinanceiro {

    private final int safraId;
    private final double custoTotal;
    private final double receitaVendas;
    private final double valorEmEstoque;
    private final double lucro;
    private final double areaHectares;
    private final double producaoSacos;

    public SafraResumoFinanceiro(int safraId, double custoTotal, double receitaVendas,
                                 double valorEmEstoque, double lucro,
                                 double areaHectares, double producaoSacos) {
        this.safraId = safraId;
        this.custoTotal = custoTotal;
        this.receitaVendas = receitaVendas;
        this.valorEmEstoque = valorEmEstoque;
        this.lucro = lucro;
        this.areaHectares = areaHectares;
        this.producaoSacos = producaoSacos;
    }

    public int getSafraId()         { return safraId; }
    public double getCustoTotal()   { return custoTotal; }
    public double getReceitaVendas(){ return receitaVendas; }
    public double getValorEmEstoque(){ return valorEmEstoque; }
    public double getLucro()        { return lucro; }
    public double getAreaHectares() { return areaHectares; }
    public double getProducaoSacos(){ return producaoSacos; }

    public double getCustoPorHectare() {
        return areaHectares > 0 ? custoTotal / areaHectares : 0.0;
    }

    public double getCustoPorSaca() {
        return producaoSacos > 0 ? custoTotal / producaoSacos : 0.0;
    }

    public double getPontoEquilibrioSaca() {
        return getCustoPorSaca();
    }
}
