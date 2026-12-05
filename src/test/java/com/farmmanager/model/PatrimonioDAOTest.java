package com.farmmanager.model;

import com.farmmanager.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PatrimonioDAOTest {

    private PatrimonioDAO patrimonioDAO;

    @BeforeEach
    void setup(@TempDir Path tempDir) throws Exception {
        Database.setDbPath(tempDir.resolve("test_patrimonio.db").toString());
        Database.initDb();
        patrimonioDAO = new PatrimonioDAO();
    }

    @AfterEach
    void teardown() {
        Database.resetDefaultDbPath();
    }

    @Test
    void adicionaEAtualizaPatrimonioPersistindoTodosOsCampos() throws Exception {
        Patrimonio novo = new Patrimonio(
            "Trator John Deere 6110J",
            "Trator",
            "2024-03-15",
            420000.0,
            AppConstants.STATUS_PAT_OPERACIONAL
        );
        assertTrue(patrimonioDAO.addPatrimonio(novo));

        List<Patrimonio> listados = patrimonioDAO.listPatrimonio();
        assertEquals(1, listados.size());
        Patrimonio salvo = listados.get(0);

        Patrimonio editado = new Patrimonio(
            salvo.getId(),
            "Trator John Deere 6125J",
            "Trator Pesado",
            "2024-05-20",
            465000.50,
            AppConstants.STATUS_PAT_MANUTENCAO,
            salvo.getDataCriacao(),
            salvo.getDataModificacao()
        );
        assertTrue(patrimonioDAO.updatePatrimonio(editado));

        List<Patrimonio> aposUpdate = patrimonioDAO.listPatrimonio();
        assertEquals(1, aposUpdate.size());
        Patrimonio persistido = aposUpdate.get(0);
        assertEquals("Trator John Deere 6125J", persistido.getNome());
        assertEquals("Trator Pesado", persistido.getTipo());
        assertEquals("2024-05-20", persistido.getDataAquisicao());
        assertEquals(465000.50, persistido.getValorAquisicao(), 0.001);
        assertEquals(AppConstants.STATUS_PAT_MANUTENCAO, persistido.getStatus());
        assertNotNull(persistido.getDataModificacao());
    }
}
