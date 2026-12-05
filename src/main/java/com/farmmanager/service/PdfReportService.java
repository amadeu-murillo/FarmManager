package com.farmmanager.service;

import com.farmmanager.model.AtividadeSafra;
import com.farmmanager.model.SafraInfo;
import com.farmmanager.model.SafraResumoFinanceiro;
import com.farmmanager.model.Transacao;
import com.farmmanager.util.NumberParser;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Serviço de geração de relatórios em PDF (A4) com OpenPDF.
 */
public final class PdfReportService {

    private static final Color VERDE_AGRO = new Color(45, 106, 47);
    private static final Color VERDE_ESCURO = new Color(26, 46, 26);
    private static final Color LINHA_ZEBRA = new Color(247, 251, 247);
    private static final Color BORDA_SUAVE = new Color(208, 221, 208);

    private static final Font FONT_TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, VERDE_AGRO);
    private static final Font FONT_SUBTITULO = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
    private static final Font FONT_SECAO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, VERDE_ESCURO);
    private static final Font FONT_TH = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
    private static final Font FONT_TD = FontFactory.getFont(FontFactory.HELVETICA, 9, VERDE_ESCURO);
    private static final Font FONT_TD_BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, VERDE_ESCURO);
    private static final Font FONT_RODAPE = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY);

    private PdfReportService() {}

    public static void gerarRelatorioSafraPdf(SafraInfo safra,
                                              List<AtividadeSafra> atividades,
                                              Map<Integer, String> nomesInsumos,
                                              SafraResumoFinanceiro resumo,
                                              File destino) throws IOException {
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        try (FileOutputStream fos = new FileOutputStream(destino)) {
            PdfWriter.getInstance(doc, fos);
            doc.open();

            adicionarCabecalho(doc,
                "Relatório Gerencial de Safra",
                safra.getCultura() + " (" + safra.getAnoInicio() + ")  •  Talhão: "
                    + safra.getTalhaoNome() + " (" + NumberParser.formatDecimal(safra.getAreaHectares()) + " ha)  •  Status: "
                    + safra.getStatus());

            // Resumo financeiro
            doc.add(new Paragraph("Resumo Financeiro e Rentabilidade", FONT_SECAO));
            PdfPTable resumoTable = new PdfPTable(2);
            resumoTable.setWidthPercentage(100);
            resumoTable.setSpacingBefore(6);
            resumoTable.setSpacingAfter(12);
            resumoTable.setWidths(new float[]{2.2f, 1.8f});

            addRowKeyValue(resumoTable, "Produção Colhida",
                NumberParser.formatDecimal(safra.getProducaoTotalSacos()) + " sacos ("
                    + NumberParser.formatDecimal(safra.getProducaoSacosPorHectare()) + " sc/ha)", false);
            addRowKeyValue(resumoTable, "Custo Total (Insumos / Operações)",
                NumberParser.formatCurrency(resumo.getCustoTotal()), true);
            addRowKeyValue(resumoTable, "Custo por Hectare",
                NumberParser.formatCurrency(resumo.getCustoPorHectare()) + " / ha", false);
            addRowKeyValue(resumoTable, "Ponto de Equilíbrio (Break-even)",
                resumo.getPontoEquilibrioSaca() > 0
                    ? NumberParser.formatCurrency(resumo.getPontoEquilibrioSaca()) + " / saca"
                    : "N/A", true);
            addRowKeyValue(resumoTable, "Receita de Vendas",
                NumberParser.formatCurrency(resumo.getReceitaVendas()), false);
            addRowKeyValue(resumoTable, "Valor em Estoque",
                NumberParser.formatCurrency(resumo.getValorEmEstoque()), true);
            addRowKeyValue(resumoTable, "Lucro / Prejuízo Final",
                NumberParser.formatCurrency(resumo.getLucro()), false);
            doc.add(resumoTable);

            // Atividades
            doc.add(new Paragraph("Atividades e Custos Lançados (" + atividades.size() + ")", FONT_SECAO));
            PdfPTable table = new PdfPTable(5);
            table.setWidthPercentage(100);
            table.setSpacingBefore(6);
            table.setWidths(new float[]{1.1f, 2.4f, 2.0f, 0.9f, 1.2f});

            addHeaderCell(table, "Data", Element.ALIGN_LEFT);
            addHeaderCell(table, "Descrição", Element.ALIGN_LEFT);
            addHeaderCell(table, "Insumo", Element.ALIGN_LEFT);
            addHeaderCell(table, "Qtd.", Element.ALIGN_RIGHT);
            addHeaderCell(table, "Custo (R$)", Element.ALIGN_RIGHT);

            boolean zebra = false;
            for (AtividadeSafra atv : atividades) {
                String insumo = "Custo Manual";
                if (atv.getItemConsumidoId() != null && atv.getItemConsumidoId() > 0) {
                    insumo = nomesInsumos.getOrDefault(atv.getItemConsumidoId(),
                        "Insumo #" + atv.getItemConsumidoId());
                }
                addBodyCell(table, atv.getData(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, atv.getDescricao(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, insumo, Element.ALIGN_LEFT, zebra);
                addBodyCell(table, NumberParser.formatDecimal(atv.getQuantidadeConsumida()), Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, NumberParser.formatCurrency(atv.getCustoTotalAtividade()), Element.ALIGN_RIGHT, zebra);
                zebra = !zebra;
            }
            doc.add(table);

            adicionarRodape(doc);
            doc.close();
        } catch (DocumentException e) {
            throw new IOException("Erro ao gerar PDF da safra: " + e.getMessage(), e);
        }
    }

    public static void gerarRelatorioFinanceiroPdf(List<Transacao> transacoes,
                                                   LocalDate inicio,
                                                   LocalDate fim,
                                                   double totalReceitas,
                                                   double totalDespesas,
                                                   double balanco,
                                                   File destino) throws IOException {
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        try (FileOutputStream fos = new FileOutputStream(destino)) {
            PdfWriter.getInstance(doc, fos);
            doc.open();

            DateTimeFormatter brFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            String periodo = (inicio != null ? inicio.format(brFmt) : "Início")
                + " até " + (fim != null ? fim.format(brFmt) : "Hoje");

            adicionarCabecalho(doc, "Extrato Financeiro da Propriedade", "Período: " + periodo);

            PdfPTable resumoTable = new PdfPTable(3);
            resumoTable.setWidthPercentage(100);
            resumoTable.setSpacingBefore(4);
            resumoTable.setSpacingAfter(12);
            addHeaderCell(resumoTable, "Total Receitas", Element.ALIGN_RIGHT);
            addHeaderCell(resumoTable, "Total Despesas", Element.ALIGN_RIGHT);
            addHeaderCell(resumoTable, "Balanço do Período", Element.ALIGN_RIGHT);
            addBodyCell(resumoTable, NumberParser.formatCurrency(totalReceitas), Element.ALIGN_RIGHT, false);
            addBodyCell(resumoTable, NumberParser.formatCurrency(Math.abs(totalDespesas)), Element.ALIGN_RIGHT, false);
            addBodyCell(resumoTable, NumberParser.formatCurrency(balanco), Element.ALIGN_RIGHT, false);
            doc.add(resumoTable);

            PdfPTable table = new PdfPTable(5);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1.0f, 2.5f, 1.5f, 1.1f, 1.1f});

            addHeaderCell(table, "Data", Element.ALIGN_LEFT);
            addHeaderCell(table, "Descrição", Element.ALIGN_LEFT);
            addHeaderCell(table, "Categoria", Element.ALIGN_LEFT);
            addHeaderCell(table, "Entrada (R$)", Element.ALIGN_RIGHT);
            addHeaderCell(table, "Saída (R$)", Element.ALIGN_RIGHT);

            boolean zebra = false;
            for (Transacao t : transacoes) {
                addBodyCell(table, t.getData(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, t.getDescricao(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, t.getCategoria() != null ? t.getCategoria() : "Geral", Element.ALIGN_LEFT, zebra);
                addBodyCell(table, t.getValor() > 0 ? NumberParser.formatCurrency(t.getValor()) : "", Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, t.getValor() < 0 ? NumberParser.formatCurrency(-t.getValor()) : "", Element.ALIGN_RIGHT, zebra);
                zebra = !zebra;
            }
            doc.add(table);

            adicionarRodape(doc);
            doc.close();
        } catch (DocumentException e) {
            throw new IOException("Erro ao gerar PDF financeiro: " + e.getMessage(), e);
        }
    }

    public static void gerarRelatorioHistoricoSafrasPdf(List<SafraInfo> safras,
                                                        Map<Integer, SafraResumoFinanceiro> resumos,
                                                        File destino) throws IOException {
        Document doc = new Document(PageSize.A4.rotate(), 32, 32, 32, 32);
        try (FileOutputStream fos = new FileOutputStream(destino)) {
            PdfWriter.getInstance(doc, fos);
            doc.open();

            adicionarCabecalho(doc,
                "Histórico Consolidado de Safras Colhidas",
                "Total de safras listadas: " + safras.size());

            PdfPTable table = new PdfPTable(8);
            table.setWidthPercentage(100);
            table.setSpacingBefore(6);
            table.setWidths(new float[]{1.3f, 0.9f, 1.3f, 0.9f, 0.9f, 1.2f, 1.2f, 1.3f});

            addHeaderCell(table, "Cultura", Element.ALIGN_LEFT);
            addHeaderCell(table, "Safra", Element.ALIGN_LEFT);
            addHeaderCell(table, "Talhão", Element.ALIGN_LEFT);
            addHeaderCell(table, "Prod. (sc)", Element.ALIGN_RIGHT);
            addHeaderCell(table, "sc/ha", Element.ALIGN_RIGHT);
            addHeaderCell(table, "Custo (R$)", Element.ALIGN_RIGHT);
            addHeaderCell(table, "Receita (R$)", Element.ALIGN_RIGHT);
            addHeaderCell(table, "Lucro (R$)", Element.ALIGN_RIGHT);

            double somaCusto = 0, somaReceita = 0, somaLucro = 0;
            boolean zebra = false;
            for (SafraInfo s : safras) {
                SafraResumoFinanceiro r = resumos.getOrDefault(s.getId(),
                    new SafraResumoFinanceiro(s.getId(), 0, 0, 0, 0, s.getAreaHectares(), s.getProducaoTotalSacos()));
                somaCusto += r.getCustoTotal();
                somaReceita += r.getReceitaVendas();
                somaLucro += r.getLucro();

                addBodyCell(table, s.getCultura(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, s.getAnoInicio(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, s.getTalhaoNome(), Element.ALIGN_LEFT, zebra);
                addBodyCell(table, NumberParser.formatDecimal(s.getProducaoTotalSacos()), Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, NumberParser.formatDecimal(s.getProducaoSacosPorHectare()), Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, NumberParser.formatCurrency(r.getCustoTotal()), Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, NumberParser.formatCurrency(r.getReceitaVendas()), Element.ALIGN_RIGHT, zebra);
                addBodyCell(table, NumberParser.formatCurrency(r.getLucro()), Element.ALIGN_RIGHT, zebra);
                zebra = !zebra;
            }
            doc.add(table);

            Paragraph totais = new Paragraph(
                "Totais do Período — Custo: " + NumberParser.formatCurrency(somaCusto)
                    + "   |   Receita: " + NumberParser.formatCurrency(somaReceita)
                    + "   |   Lucro/Prejuízo: " + NumberParser.formatCurrency(somaLucro),
                FONT_SECAO);
            totais.setSpacingBefore(12);
            doc.add(totais);

            adicionarRodape(doc);
            doc.close();
        } catch (DocumentException e) {
            throw new IOException("Erro ao gerar PDF de histórico de safras: " + e.getMessage(), e);
        }
    }

    private static void adicionarCabecalho(Document doc, String titulo, String subtitulo) throws DocumentException {
        Paragraph pTitulo = new Paragraph("FarmManager — " + titulo, FONT_TITULO);
        doc.add(pTitulo);
        Paragraph pSub = new Paragraph(subtitulo, FONT_SUBTITULO);
        pSub.setSpacingAfter(10);
        doc.add(pSub);
    }

    private static void adicionarRodape(Document doc) throws DocumentException {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm"));
        Paragraph rodape = new Paragraph("Gerado pelo FarmManager em " + ts, FONT_RODAPE);
        rodape.setSpacingBefore(14);
        rodape.setAlignment(Element.ALIGN_RIGHT);
        doc.add(rodape);
    }

    private static void addHeaderCell(PdfPTable table, String text, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, FONT_TH));
        cell.setBackgroundColor(VERDE_AGRO);
        cell.setPadding(6);
        cell.setHorizontalAlignment(align);
        cell.setBorderColor(VERDE_AGRO);
        table.addCell(cell);
    }

    private static void addBodyCell(PdfPTable table, String text, int align, boolean zebra) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", FONT_TD));
        cell.setPadding(5);
        cell.setHorizontalAlignment(align);
        cell.setBorderColor(BORDA_SUAVE);
        if (zebra) {
            cell.setBackgroundColor(LINHA_ZEBRA);
        }
        table.addCell(cell);
    }

    private static void addRowKeyValue(PdfPTable table, String key, String value, boolean zebra) {
        PdfPCell c1 = new PdfPCell(new Phrase(key, FONT_TD_BOLD));
        c1.setPadding(5);
        c1.setBorderColor(BORDA_SUAVE);
        PdfPCell c2 = new PdfPCell(new Phrase(value, FONT_TD));
        c2.setPadding(5);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setBorderColor(BORDA_SUAVE);
        if (zebra) {
            c1.setBackgroundColor(LINHA_ZEBRA);
            c2.setBackgroundColor(LINHA_ZEBRA);
        }
        table.addCell(c1);
        table.addCell(c2);
    }
}
