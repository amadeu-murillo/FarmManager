package com.farmmanager.service;

import com.farmmanager.model.*;
import com.farmmanager.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SafrasTalhoesTest {

    private TalhaoDAO talhaoDAO;
    private SafraDAO safraDAO;
    private EstoqueDAO estoqueDAO;
    private AtividadeSafraDAO atividadeDAO;
    private OperacoesService service;

    @BeforeEach
    void setup(@TempDir Path tempDir) throws Exception {
        Database.setDbPath(tempDir.resolve("test_safras_talhoes.db").toString());
        Database.initDb();
        talhaoDAO = new TalhaoDAO();
        safraDAO = new SafraDAO();
        estoqueDAO = new EstoqueDAO();
        atividadeDAO = new AtividadeSafraDAO();
        service = new OperacoesService();
    }

    @AfterEach
    void teardown() {
        Database.resetDefaultDbPath();
    }

    @Test
    void editaTalhaoEOrdenaAlfabeticamenteNaListagem() throws Exception {
        talhaoDAO.addTalhao(new Talhao("Zebra", 15.0));
        talhaoDAO.addTalhao(new Talhao("Alvorada", 30.0));

        List<Talhao> iniciais = talhaoDAO.listTalhoes();
        assertEquals(2, iniciais.size());
        assertEquals("Alvorada", iniciais.get(0).getNome());
        assertEquals("Zebra", iniciais.get(1).getNome());

        Talhao zebra = iniciais.get(1);
        talhaoDAO.updateTalhao(new Talhao(zebra.getId(), "Boa Vista", 42.5));

        List<Talhao> atualizados = talhaoDAO.listTalhoes();
        assertEquals("Alvorada", atualizados.get(0).getNome());
        assertEquals("Boa Vista", atualizados.get(1).getNome());
        assertEquals(42.5, atualizados.get(1).getAreaHectares(), 0.001);
    }

    @Test
    void removerAtividadeComInsumoEstornaEstoqueEValorTotal() throws Exception {
        talhaoDAO.addTalhao(new Talhao("Talhão Sede", 50.0));
        Talhao talhao = talhaoDAO.listTalhoes().get(0);

        safraDAO.addSafra(new Safra("Soja", "2026/1", talhao.getId(), AppConstants.STATUS_SAFRA_PLANEJADA));
        SafraInfo safra = safraDAO.listSafrasComInfo().get(0);

        estoqueDAO.addEstoque(new EstoqueItem(
            "Adubo NPK", 100.0, "kg", 10.0, 1000.0,
            "Agro", "Agro Ltda", null, 5.0
        ));
        EstoqueItem item = estoqueDAO.listEstoque().get(0);

        // Consome 25 kg -> deve restar 75 kg (R$ 750,00)
        AtividadeSafra ativComInsumo = new AtividadeSafra(
            safra.getId(), "Adubação de Base", "2026-10-01",
            item.getId(), 25.0, 250.0
        );
        service.lancarAtividadeSafra(safra, ativComInsumo);

        EstoqueItem aposConsumo = estoqueDAO.getItemById(item.getId());
        assertEquals(75.0, aposConsumo.getQuantidade(), 0.001);
        assertEquals(750.0, aposConsumo.getValorTotal(), 0.001);

        List<AtividadeSafra> atvs = atividadeDAO.listAtividadesPorSafra(safra.getId());
        assertEquals(1, atvs.size());

        // Remove atividade -> deve estornar os 25 kg (volta para 100 kg / R$ 1000,00)
        service.removerAtividadeSafra(atvs.get(0).getId());

        assertTrue(atividadeDAO.listAtividadesPorSafra(safra.getId()).isEmpty());
        EstoqueItem aposEstorno = estoqueDAO.getItemById(item.getId());
        assertEquals(100.0, aposEstorno.getQuantidade(), 0.001);
        assertEquals(1000.0, aposEstorno.getValorTotal(), 0.001);
    }

    @Test
    void removerAtividadeManualOuInexistenteNaoLancaErroENaoAlteraEstoque() throws Exception {
        talhaoDAO.addTalhao(new Talhao("Talhão Leste", 20.0));
        Talhao talhao = talhaoDAO.listTalhoes().get(0);

        safraDAO.addSafra(new Safra("Milho", "2026/2", talhao.getId(), AppConstants.STATUS_SAFRA_PLANEJADA));
        SafraInfo safra = safraDAO.listSafrasComInfo().get(0);

        AtividadeSafra manual = new AtividadeSafra(
            safra.getId(), "Consultoria Agronômica", "2026-10-05",
            null, 0.0, 800.0
        );
        service.lancarAtividadeSafra(safra, manual);

        List<AtividadeSafra> atvs = atividadeDAO.listAtividadesPorSafra(safra.getId());
        assertEquals(1, atvs.size());

        service.removerAtividadeSafra(atvs.get(0).getId());
        assertTrue(atividadeDAO.listAtividadesPorSafra(safra.getId()).isEmpty());

        // Idempotência: ID inexistente não falha
        assertDoesNotThrow(() -> service.removerAtividadeSafra(999999));
    }
}
