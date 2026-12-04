package org.jrimum.texgit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import org.junit.Test;

/**
 * Garante que os layouts XML do texgit continuam sendo lidos pelo JAXB (Jakarta XML Binding).
 *
 * <p>
 * Nenhum outro teste passa pelo {@link TexgitManager}, que faz o unmarshal e a validação contra o
 * {@code TexgitSchema.xsd}. Sem este teste, uma troca de implementação do JAXB poderia quebrar a
 * leitura dos layouts CNAB sem que a bateria acusasse.
 * </p>
 */
public class TestTexgitLayoutsXml {

    private static File pastaDosLayouts() throws Exception {
        URL url = TestTexgitLayoutsXml.class.getResource("/layouts");
        assertNotNull("Pasta /layouts não encontrada no classpath", url);
        return new File(url.toURI());
    }

    @Test
    public void todosOsLayoutsXmlSaoLidos() throws Exception {
        File[] layouts = pastaDosLayouts().listFiles((dir, nome) -> nome.endsWith(".txg.xml"));
        assertNotNull(layouts);
        assertFalse("Nenhum layout .txg.xml encontrado", layouts.length == 0);
        Arrays.sort(layouts);

        List<String> falhas = new ArrayList<>();
        for (File layout : layouts) {
            try {
                assertNotNull(layout.getName(), Texgit.createFlatFile(layout));
            } catch (Exception | AssertionError e) {
                falhas.add(layout.getName() + ": " + e);
            }
        }
        assertEquals("Layouts que não foram lidos: " + falhas, 0, falhas.size());
    }

    @Test
    public void layoutLidoEscreveELeUmRegistro() throws Exception {
        IFlatFile<IRecord> arquivo;
        try (InputStream xml = TestTexgitLayoutsXml.class
                .getResourceAsStream("/layouts/LayoutItauCNAB400Retorno.txg.xml")) {
            arquivo = Texgit.createFlatFile(xml);
        }
        assertNotNull(arquivo);

        Calendar calendario = Calendar.getInstance();
        calendario.clear();
        calendario.set(2026, Calendar.DECEMBER, 15);
        Date data = calendario.getTime();

        IRecord header = arquivo.createRecord("Header");
        header.setValue("Agencia", 1234);
        header.setValue("Conta", 12345);
        header.setValue("DacConta", 6);
        header.setValue("NomeDaEmpresa", "EMPRESA DE DEMONSTRACAO");
        header.setValue("DataGravacaoArquivo", data);
        // Valor curto de propósito: sem padding ZERO_LEFT no layout, saía "1    " e não voltava na leitura.
        header.setValue("NumeroSequencialRetorno", 1);
        header.setValue("DataDoCredito", data);
        header.setValue("NumeroSequencialRegistro", 1);

        // Grava só o Header: o FlatFile.write() exige todos os registros não repetíveis (inclusive o Trailler).
        String linha = header.write();
        assertEquals(400, linha.length());
        assertEquals("02RETORNO01COBRANCA       12340012345", linha.substring(0, 37));
        List<String> linhas = Arrays.asList(linha);

        IFlatFile<IRecord> lido;
        try (InputStream xml = TestTexgitLayoutsXml.class
                .getResourceAsStream("/layouts/LayoutItauCNAB400Retorno.txg.xml")) {
            lido = Texgit.createFlatFile(xml);
        }
        lido.read(linhas);
        IRecord headerLido = lido.getRecord("Header");
        assertNotNull(headerLido);
        assertEquals(Integer.valueOf(1234), headerLido.getValue("Agencia"));
        assertEquals(Integer.valueOf(12345), headerLido.getValue("Conta"));
        assertEquals("00001", linha.substring(108, 113));
        assertEquals(Integer.valueOf(1), headerLido.getValue("NumeroSequencialRetorno"));
        assertEquals("EMPRESA DE DEMONSTRACAO", headerLido.<String>getValue("NomeDaEmpresa").trim());
        assertEquals(data, headerLido.getValue("DataDoCredito"));
    }
}
