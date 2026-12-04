package org.jrimum.texgit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    /**
     * Campos numéricos sem {@code padding} saíam com espaços à direita ("12  ") e não voltavam na leitura.
     * Grava valores curtos em cada campo corrigido dos layouts do Itaú e confere a releitura.
     */
    @Test
    public void camposNumericosDoItauCompletamComZerosEVoltamNaLeitura() throws Exception {
        Map<String, Object> titulo = new LinkedHashMap<>();
        titulo.put("Agencia", 12);
        titulo.put("Conta", 345);
        titulo.put("DacConta", 6);
        titulo.put("NossoNumero", 678);
        titulo.put("NumCarteira", 9);
        titulo.put("NossoNumeroComDigito", 6781);
        titulo.put("DacNossoNumero", 1);
        titulo.put("CodInstrucaoCancelada", 1);
        String linha = confereReleitura("LayoutItauCNAB400Retorno", "TransacaoTitulo", titulo);
        assertEquals("0012", linha.substring(17, 21));

        Map<String, Object> trailler = new LinkedHashMap<>();
        trailler.put("QtdTitulosCobSimples", 3);
        trailler.put("QtdTitulosCobVinculada", 4);
        trailler.put("QtdTitulosCobEscritural", 5);
        confereReleitura("LayoutItauCNAB400Retorno", "Trailler", trailler);

        Map<String, Object> envio = new LinkedHashMap<>();
        envio.put("NumeroInscricao", 12345);
        envio.put("DacConta", 6);
        envio.put("InstrucaoAlegacao", 1);
        envio.put("NossoNumeroComDigito", 123);
        envio.put("NrCarteira", 9);
        envio.put("CepSacado", 1001000);
        envio.put("Prazo", 5);
        // Só gravação: o layout de envio declara campos de texto longos como CHARACTER (ex.: Brancos1, de 4
        // posições), que a leitura do texgit recusa. É um layout de remessa, feito para ser gravado.
        IRecord registroEnvio = abreLayout("LayoutItauCNAB400Envio").createRecord("TransacaoTitulo");
        envio.forEach(registroEnvio::setValue);
        linha = registroEnvio.write();
        assertEquals(400, linha.length());
        assertEquals("CodigoInscricao (valor fixo 02)", "02", linha.substring(1, 3));
        assertEquals("NumeroInscricao", "00000000012345", linha.substring(3, 17));
        assertTrue("CEP com zero à esquerda", linha.contains("01001000"));

        Map<String, Object> valores = new LinkedHashMap<>();
        valores.put("ValorTitulo", new BigDecimal("10.00"));
        valores.put("ValorPago", new BigDecimal("1.50"));
        confereReleitura("leiaute_retorno_itau_400", "TransacaoTitulo", valores);
    }

    /**
     * CNPJ e CPF não cabem num {@code INTEGER} (máximo 2.147.483.647). Declarados assim, a leitura do campo
     * estourava com um número real. Os dois campos de inscrição do envio do Itaú passaram a {@code LONG}.
     */
    @Test
    public void inscricoesDoEnvioDoItauComportamCnpjECpfReais() throws Exception {
        IRecord registro = abreLayout("LayoutItauCNAB400Envio").createRecord("TransacaoTitulo");
        // O valor inicial mostra o tipo que o layout declara.
        assertEquals(Long.valueOf(0), registro.getValue("NumeroInscricao"));
        assertEquals(Long.valueOf(0), registro.getValue("NumeroInscricaoSacado"));

        registro.setValue("NumeroInscricao", 11222333000181L); // CNPJ fictício de demonstração
        registro.setValue("TipoInscricaoSacado", 1);
        registro.setValue("NumeroInscricaoSacado", 11144477735L); // CPF fictício de demonstração
        String linha = registro.write();
        assertEquals(400, linha.length());
        assertEquals("11222333000181", linha.substring(3, 17));
        assertTrue("CPF do sacado com zeros à esquerda", linha.contains("0100011144477735"));

        // Releitura do campo como o texgit a faz para o tipo LONG (o registro inteiro do envio não é lido;
        // ver o comentário sobre CHARACTER no teste anterior).
        FixedField<Long> campo = new FixedField<Long>(Long.valueOf(0), 14);
        campo.read(linha.substring(3, 17));
        assertEquals(Long.valueOf(11222333000181L), campo.getValue());
    }

    private static IFlatFile<IRecord> abreLayout(String nome) throws Exception {
        try (InputStream xml = TestTexgitLayoutsXml.class
                .getResourceAsStream("/layouts/" + nome + ".txg.xml")) {
            assertNotNull(nome, xml);
            return Texgit.createFlatFile(xml);
        }
    }

    private static String confereReleitura(String layout, String registro, Map<String, Object> valores)
            throws Exception {
        IRecord gravado = abreLayout(layout).createRecord(registro);
        valores.forEach(gravado::setValue);
        String linha = gravado.write();
        assertEquals(layout + "/" + registro, 400, linha.length());

        IFlatFile<IRecord> lido = abreLayout(layout);
        lido.read(Arrays.asList(linha));
        Collection<IRecord> registros = lido.getRecords(registro);
        IRecord relido = registros != null && !registros.isEmpty()
                ? registros.iterator().next()
                : lido.getRecord(registro);
        assertNotNull(layout + "/" + registro, relido);

        for (Map.Entry<String, Object> campo : valores.entrySet()) {
            String onde = layout + "/" + registro + "/" + campo.getKey();
            Object esperado = campo.getValue();
            Object obtido = relido.getValue(campo.getKey());
            if (esperado instanceof BigDecimal) {
                assertEquals(onde, 0, ((BigDecimal) esperado).compareTo((BigDecimal) obtido));
            } else {
                assertEquals(onde, esperado, obtido);
            }
        }
        return linha;
    }
}
