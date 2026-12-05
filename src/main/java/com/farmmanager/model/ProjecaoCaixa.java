package com.farmmanager.model;

/**
 * Representa a projeção de fluxo de caixa para um horizonte de dias.
 */
public class ProjecaoCaixa {

    private final int dias;
    private final double aReceber;
    private final double aPagar;
    private final double saldoProjetado;

    public ProjecaoCaixa(int dias, double aReceber, double aPagar, double saldoProjetado) {
        this.dias = dias;
        this.aReceber = aReceber;
        this.aPagar = aPagar;
        this.saldoProjetado = saldoProjetado;
    }

    public int getDias()              { return dias; }
    public double getAReceber()       { return aReceber; }
    public double getAPagar()         { return aPagar; }
    public double getSaldoProjetado() { return saldoProjetado; }
}
