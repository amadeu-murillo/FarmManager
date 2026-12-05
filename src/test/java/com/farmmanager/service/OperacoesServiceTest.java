package com.farmmanager.service;

import com.farmmanager.model.*;
import com.farmmanager.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OperacoesServiceTest {

    private OperacoesService service;
    private TalhaoDAO talhaoDAO;
    private SafraDAO safraDAO;
    private EstoqueDAO estoqueDAO;
    private ContaDAO contaDAO;
    private FinanceiroDAO financeiroDAO;
    private FuncionarioDAO funcionarioDAO;
    private PatrimonioDAO patrimonioDAO;
    private ManutencaoDAO manutencaoDAO;
    private AtividadeSafraDAO atividadeDAO;

    @BeforeEach
    void setup(@TempDir Path tempDir) throws Exception {
        Database.setDbPath(tempDir.resolve("test_fazenda.db").toString());
        Database.initDb();
        service = new OperacoesService();
        talhaoDAO = new TalhaoDAO();
        safraDAO = new SafraDAO();
        estoqueDAO = new EstoqueDAO();
        contaDAO = new ContaDAO();
        financeiroDAO = new FinanceiroDAO();
        funcionarioDAO = new FuncionarioDAO();
        patrimonioDAO = new PatrimonioDAO();
        manutencaoDAO = new ManutencaoDAO();
        atividadeDAO = new AtividadeSafraDAO();
    }

    @AfterEach
    void teardown() {
        Database.resetDefaultDbPath();
    }

    @Test
    void isolaDuasSafrasDaMesmaCulturaESemDuplaContagemNaLiquidacao() throws Exception {
        talhaoDAO.addTalhao(new Talhao("Talhão Norte", 10.0));
        talhaoDAO.addTalhao(new Talhao("Talhão Sul", 20.0));
        List<Talhao> talhoes = talhaoDAO.listTalhoes();
        int idNorte = talhoes.stream().filter(t -> t.getNome().equals("Talhão Norte")).findFirst().orElseThrow().getId();
        int idSul = talhoes.stream().filter(t -> t.getNome().equals("Talhão Sul")).findFirst().orElseThrow().getId();

        safraDAO.addSafra(new Safra("Soja", "2025/1", idNorte, AppConstants.STATUS_SAFRA_PLANTADA));
        safraDAO.addSafra(new Safra("Soja", "2025/1", idSul, AppConstants.STATUS_SAFRA_PLANTADA));

        List<SafraInfo> safras = safraDAO.listSafrasComInfo();
        SafraInfo safraNorte = safras.stream().filter(s -> s.getTalhaoNome().equals("Talhão Norte")).findFirst().orElseThrow();
        SafraInfo safraSul = safras.stream().filter(s -> s.getTalhaoNome().equals("Talhão Sul")).findFirst().orElseThrow();

        // Custos diferentes
        service.lancarAtividadeSafra(safraNorte,
            new AtividadeSafra(safraNorte.getId(), "Plantio Norte", "2025-01-10", null, 0, 5000.0));
        service.lancarAtividadeSafra(safraSul,
            new AtividadeSafra(safraSul.getId(), "Plantio Sul", "2025-01-12", null, 0, 12000.0));

        // Colheita
        String itemNorteNome = service.registrarColheita(safraNorte, 500.0, 100.0, LocalDate.of(2025, 4, 1));
        String itemSulNome = service.registrarColheita(safraSul, 1000.0, 100.0, LocalDate.of(2025, 4, 5));

        assertNotEquals(itemNorteNome, itemSulNome);

        EstoqueItem itemNorte = estoqueDAO.getEstoqueItemPorNome(itemNorteNome);
        EstoqueItem itemSul = estoqueDAO.getEstoqueItemPorNome(itemSulNome);
        assertNotNull(itemNorte);
        assertNotNull(itemSul);

        // Venda Safra Norte: 100 sacos à vista por R$ 120 + 200 sacos em 2x a prazo por R$ 130 (R$ 26.000)
        service.registrarVendaEstoque(itemNorte, 100.0, 120.0, "À Vista", null, 1, "Comprador A", "Coop A");
        service.registrarVendaEstoque(itemNorte, 200.0, 130.0, "A Prazo", LocalDate.of(2025, 5, 1), 2, "Comprador A", "Coop A");

        // Liquida 1 das parcelas a prazo da Safra Norte -> NÃO deve duplicar receita!
        List<Conta> contasPendentes = contaDAO.listContas("Pendente");
        assertEquals(2, contasPendentes.size());
        contaDAO.liquidarConta(contasPendentes.get(0).getId(), "2025-05-01");

        // Venda Safra Sul: 100 sacos à vista por R$ 110 (R$ 11.000)
        service.registrarVendaEstoque(itemSul, 100.0, 110.0, "À Vista", null, 1, "Comprador B", "Coop B");

        // Recarrega safras já colhidas
        List<SafraInfo> safrasColhidas = safraDAO.listSafrasComInfo();
        SafraInfo norteColhida = safrasColhidas.stream().filter(s -> s.getId() == safraNorte.getId()).findFirst().orElseThrow();
        SafraInfo sulColhida = safrasColhidas.stream().filter(s -> s.getId() == safraSul.getId()).findFirst().orElseThrow();

        SafraResumoFinanceiro rNorte = service.calcularResumoSafra(norteColhida);
        SafraResumoFinanceiro rSul = service.calcularResumoSafra(sulColhida);

        // Norte: custo 5000, receita 12000 + 26000 = 38000, estoque restante 200 * 100 = 20000, lucro = 53000
        assertEquals(5000.0, rNorte.getCustoTotal(), 0.01);
        assertEquals(38000.0, rNorte.getReceitaVendas(), 0.01);
        assertEquals(20000.0, rNorte.getValorEmEstoque(), 0.01);
        assertEquals(53000.0, rNorte.getLucro(), 0.01);
        assertEquals(500.0, rNorte.getCustoPorHectare(), 0.01);
        assertEquals(10.0, rNorte.getPontoEquilibrioSaca(), 0.01);

        // Sul: custo 12000, receita 11000, estoque restante 900 * 100 = 90000, lucro = 89000
        assertEquals(12000.0, rSul.getCustoTotal(), 0.01);
        assertEquals(11000.0, rSul.getReceitaVendas(), 0.01);
        assertEquals(90000.0, rSul.getValorEmEstoque(), 0.01);
        assertEquals(89000.0, rSul.getLucro(), 0.01);

        // Valida consulta agregada sem N+1
        Map<Integer, SafraResumoFinanceiro> agregados = safraDAO.listResumosSafrasColhidas();
        assertEquals(2, agregados.size());
        assertEquals(rNorte.getLucro(), agregados.get(norteColhida.getId()).getLucro(), 0.01);
        assertEquals(rSul.getLucro(), agregados.get(sulColhida.getId()).getLucro(), 0.01);
    }

    @Test
    void parcelamentoDivideEmCentavosExatos() throws Exception {
        Conta base = new Conta("Adubo NPK", 1000.00, "2025-06-10",
            AppConstants.TIPO_PAGAR, AppConstants.STATUS_CONTA_PENDENTE, "Forn", "Emp");
        contaDAO.addContasParceladas(base, 3);

        List<Conta> parcelas = contaDAO.listContas("Pendente");
        assertEquals(3, parcelas.size());
        assertEquals(333.33, parcelas.get(0).getValor(), 0.001);
        assertEquals(333.33, parcelas.get(1).getValor(), 0.001);
        assertEquals(333.34, parcelas.get(2).getValor(), 0.001);
        assertEquals("2025-06-10", parcelas.get(0).getDataVencimento());
        assertEquals("2025-07-10", parcelas.get(1).getDataVencimento());
        assertEquals("2025-08-10", parcelas.get(2).getDataVencimento());
        assertEquals("1/3", parcelas.get(0).getParcelaDisplay());
        assertEquals("3/3", parcelas.get(2).getParcelaDisplay());
        assertNotNull(parcelas.get(0).getGrupoParcelamento());
        assertEquals(parcelas.get(0).getGrupoParcelamento(), parcelas.get(2).getGrupoParcelamento());
    }

    @Test
    void rollbackAtomicoQuandoEstoqueInsuficiente() throws Exception {
        service.registrarCompraEstoque(
            new EstoqueItem("Óleo Diesel", 10.0, "Litros", 6.0, 60.0, "Posto", "Posto Ltda"),
            false, "À Vista", null, 1, "Combustível e Lubrificantes");
        EstoqueItem diesel = estoqueDAO.getEstoqueItemPorNome("Óleo Diesel");
        assertNotNull(diesel);

        // Tentativa de vender mais do que existe
        assertThrows(IllegalStateException.class, () ->
            service.registrarVendaEstoque(diesel, 25.0, 7.0, "À Vista", null, 1, "Cli", "Emp"));

        assertEquals(10.0, estoqueDAO.getItemById(diesel.getId()).getQuantidade(), 0.001);
        assertTrue(financeiroDAO.listTransacoes().isEmpty());
        assertTrue(atividadeDAO.listConsumoHistorico().isEmpty());

        // Tentativa de manutenção consumindo mais do que existe -> manutenção também sofre rollback
        patrimonioDAO.addPatrimonio(new Patrimonio("Trator Teste", "Trator", "2025-01-01", 100000.0, "Operacional"));
        Patrimonio trator = patrimonioDAO.listPatrimonio().get(0);

        assertThrows(IllegalStateException.class, () ->
            service.registrarManutencao(trator, "Troca óleo", LocalDate.now(),
                diesel, 50.0, 200.0, "À Vista", null, 1, "Oficina", "Oficina Ltda"));

        assertTrue(manutencaoDAO.listManutencaoPorPatrimonio(trator.getId()).isEmpty());
        assertTrue(financeiroDAO.listTransacoes().isEmpty());
        assertEquals("Operacional", patrimonioDAO.listPatrimonio().get(0).getStatus());
    }

    @Test
    void isolaPagamentosDeFuncionariosHomonimosPorFk() throws Exception {
        funcionarioDAO.addFuncionario(new Funcionario("José Silva", "Tratorista", 3000.0, "2024-01-01", "529.982.247-25", "", ""));
        funcionarioDAO.addFuncionario(new Funcionario("José Silva", "Auxiliar", 2000.0, "2024-02-01", "111.444.777-35", "", ""));

        List<Funcionario> funcs = funcionarioDAO.listFuncionarios();
        Funcionario f1 = funcs.get(0);
        Funcionario f2 = funcs.get(1);

        service.pagarFuncionario(f1, "Pagamento de salário: " + f1.getNome(), f1.getSalario(), LocalDate.of(2025, 3, 5));

        List<Transacao> pgtosF1 = financeiroDAO.listTransacoesPorFuncionario(f1.getId(), f1.getNome());
        List<Transacao> pgtosF2 = financeiroDAO.listTransacoesPorFuncionario(f2.getId(), f2.getNome());

        assertEquals(1, pgtosF1.size());
        assertEquals(f1.getId(), pgtosF1.get(0).getFuncionarioId());
        assertTrue(pgtosF2.isEmpty(), "Homonimo não deve receber pagamentos vinculados ao ID de outro funcionário");
    }

    @Test
    void backupERestauracaoPreservamEstado(@TempDir Path tempDir) throws Exception {
        talhaoDAO.addTalhao(new Talhao("Talhão Original", 30.0));
        File backup = tempDir.resolve("copia_segura.db").toFile();
        BackupService.criarBackup(backup);
        assertTrue(backup.exists() && backup.length() > 0);

        // Modifica banco após backup
        talhaoDAO.addTalhao(new Talhao("Talhão Temporário", 15.0));
        assertEquals(2, talhaoDAO.listTalhoes().size());

        // Restaura backup
        BackupService.restaurarBackup(backup);
        List<Talhao> restaurados = talhaoDAO.listTalhoes();
        assertEquals(1, restaurados.size());
        assertEquals("Talhão Original", restaurados.get(0).getNome());
    }

    @Test
    void geraRelatoriosPdfValidos(@TempDir Path tempDir) throws Exception {
        SafraInfo safra = new SafraInfo(1, "Milho", "2025/1", "Talhão A", 120000.0, 20.0, "Colhida", "2025-05-01");
        SafraResumoFinanceiro resumo = new SafraResumoFinanceiro(1, 30000.0, 80000.0, 10000.0, 60000.0, 20.0, 2000.0);
        List<AtividadeSafra> atvs = List.of(
            new AtividadeSafra(1, "Adubação", "2025-01-15", null, 0.0, 30000.0));

        File pdfSafra = tempDir.resolve("safra.pdf").toFile();
        PdfReportService.gerarRelatorioSafraPdf(safra, atvs, Map.of(), resumo, pdfSafra);
        assertPdfHeader(pdfSafra);

        File pdfFin = tempDir.resolve("fin.pdf").toFile();
        List<Transacao> txs = List.of(
            new Transacao(1, "Venda Milho", 80000.0, "2025-05-10", "receita", "2025-05-10 10:00:00",
                1, null, null, null, "Venda de Safra", "Coop", "Coop Ltda"));
        PdfReportService.gerarRelatorioFinanceiroPdf(txs, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31),
            80000.0, 0.0, 80000.0, pdfFin);
        assertPdfHeader(pdfFin);

        File pdfHist = tempDir.resolve("hist.pdf").toFile();
        PdfReportService.gerarRelatorioHistoricoSafrasPdf(List.of(safra), Map.of(1, resumo), pdfHist);
        assertPdfHeader(pdfHist);
    }

    private void assertPdfHeader(File pdf) throws Exception {
        assertTrue(pdf.exists());
        assertTrue(pdf.length() > 100);
        byte[] bytes = Files.readAllBytes(pdf.toPath());
        String header = new String(bytes, 0, Math.min(5, bytes.length));
        assertEquals("%PDF-", header);
    }
}
