package com.farmmanager.util;

import java.util.List;

/**
 * Centraliza todas as constantes da aplicação.
 * Evita duplicação e garante consistência entre camadas.
 */
public final class AppConstants {

    private AppConstants() {}

    // --- Versão e Schema ---
    public static final String APP_VERSION  = "1.1.0";
    public static final int SCHEMA_VERSION  = 2;

    // --- Limites e Conversões de negócio ---
    public static final double LIMITE_BAIXO_ESTOQUE     = 10.0;
    public static final int DIAS_ALERTA_VENCIMENTO      = 7;
    public static final double KG_POR_SACO              = 60.0;
    public static final double FATOR_ALQUEIRE_HECTARE   = 2.42;

    // --- Instância única ---
    public static final int LOCK_PORT = 19876;

    // --- Status de Safra ---
    public static final String STATUS_SAFRA_PLANEJADA  = "Planejada";
    public static final String STATUS_SAFRA_PLANTADA   = "Plantada";
    public static final String STATUS_SAFRA_COLHIDA    = "Colhida";
    public static final java.util.List<String> ETAPAS_SAFRA = java.util.List.of(
        STATUS_SAFRA_PLANEJADA, "Em Preparo", "Plantio", "Crescimento", "Aplicação Defensivos", STATUS_SAFRA_COLHIDA
    );

    // --- Status de Patrimônio ---
    public static final String STATUS_PAT_OPERACIONAL   = "Operacional";
    public static final String STATUS_PAT_MANUTENCAO    = "Em Manutenção";
    public static final String STATUS_PAT_INATIVO       = "Inativo";

    // --- Status de Conta ---
    public static final String STATUS_CONTA_PENDENTE = "pendente";
    public static final String STATUS_CONTA_PAGO     = "pago";

    // --- Tipo de Conta / Transação ---
    public static final String TIPO_PAGAR   = "pagar";
    public static final String TIPO_RECEBER = "receber";
    public static final String TIPO_RECEITA = "receita";
    public static final String TIPO_DESPESA = "despesa";

    // --- Categorias Financeiras ---
    public static final List<String> CATEGORIAS_RECEITA = List.of(
        "Venda de Safra",
        "Venda de Estoque",
        "Venda de Ativo",
        "Serviços Prestados",
        "Outras Receitas"
    );

    public static final List<String> CATEGORIAS_DESPESA = List.of(
        "Insumos e Sementes",
        "Combustível e Lubrificantes",
        "Manutenção de Máquinas",
        "Mão de Obra / Salários",
        "Operações de Safra",
        "Aquisição de Patrimônio",
        "Impostos e Taxas",
        "Financiamento / Custeio",
        "Outras Despesas"
    );
}
