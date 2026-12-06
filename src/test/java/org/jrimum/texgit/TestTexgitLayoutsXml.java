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

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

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
        envio.put("NumeroInscricao", 12345L);
        envio.put("DacConta", 6);
        envio.put("InstrucaoAlegacao", 1);
        envio.put("NossoNumeroComDigito", 123);
        envio.put("NrCarteira", 9);
        envio.put("CepSacado", 1001000);
        envio.put("Prazo", 5);
        linha =confereReleitura("LayoutItauCNAB400Envio", "TransacaoTitulo", envio);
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

    /**
     * Campos de texto com mais de 1 posição estavam declarados como CHARACTER no envio do Itaú. A gravação
     * passava, mas a leitura recusava ("String com mais de 1 character!"). Agora são STRING.
     */
    @Test
    public void camposDeTextoDoEnvioDoItauVoltamNaLeitura() throws Exception {
        Calendar calendario = Calendar.getInstance();
        calendario.clear();
        calendario.set(2026, Calendar.DECEMBER, 15);
        Date data = calendario.getTime();

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("Agencia", 1234);
        header.put("Conta", 12345);
        header.put("DacConta", 6);
        header.put("NomeEmpresa", "EMPRESA DE DEMONSTRACAO");
        header.put("DataGeracao", data);
        header.put("NumeroSequencialRegistro", 1);
        String linha = confereTextos("Header", header);
        assertEquals("EMPRESA DE DEMONSTRACAO       ", linha.substring(46, 76));

        Map<String, Object> titulo = new LinkedHashMap<>();
        titulo.put("NumeroInscricao", 11222333000181L);
        titulo.put("UsoDaEmpresa", "PEDIDO 123");
        titulo.put("CodigoDeOcorrencia", 1);
        titulo.put("NumeroDoDocumento", "DOC1");
        titulo.put("Vencimento", data);
        titulo.put("EspecieDeTitulo", "01");
        titulo.put("Aceite", 'N');
        titulo.put("Emissao", data);
        titulo.put("Instrucao1", "05");
        titulo.put("TipoInscricaoSacado", 1);
        titulo.put("NumeroInscricaoSacado", 11144477735L);
        titulo.put("NomeSacado", "CLIENTE DE DEMONSTRACAO");
        titulo.put("LogradouroSacado", "RUA EXEMPLO 100");
        titulo.put("BairroSacado", "CENTRO");
        titulo.put("CepSacado", 1001000);
        titulo.put("Cidade", "SAO PAULO");
        titulo.put("Estado", "SP");
        titulo.put("SacadorAvalista", "AVALISTA DE DEMONSTRACAO");
        titulo.put("Prazo", 5);
        titulo.put("NumeroSequencialRegistro", 2);
        confereTextos("TransacaoTitulo", titulo);
    }

    /** Grava e relê um registro do envio do Itaú, comparando os textos sem os brancos de preenchimento. */
    private static String confereTextos(String registro, Map<String, Object> valores) throws Exception {
        String layout = "LayoutItauCNAB400Envio";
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
            if (esperado instanceof String) {
                assertEquals(onde, esperado, ((String) obtido).trim());
            } else {
                assertEquals(onde, esperado, obtido);
            }
        }
        return linha;
    }

    /**
     * Em todos os layouts, grava um valor curto em cada campo numérico (sem valor fixo e de nome único no
     * registro), confere que ele sai só com dígitos na sua posição e que volta na leitura. Campos numéricos sem
     * {@code padding} saíam com espaços à direita ("1   "): os inteiros não voltavam na leitura e os decimais
     * voltavam, mas fora do padrão CNAB.
     */
    @Test
    public void camposNumericosDeTodosOsLayoutsVoltamNaLeitura() throws Exception {
        File[] layouts = pastaDosLayouts().listFiles((dir, nome) -> nome.endsWith(".txg.xml"));
        assertNotNull(layouts);
        Arrays.sort(layouts);

        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        List<String> falhas = new ArrayList<>();
        int conferidos = 0;
        for (File arquivo : layouts) {
            String layout = arquivo.getName().replace(".txg.xml", "");
            Document xml = fabrica.newDocumentBuilder().parse(arquivo);
            NodeList registros = xml.getElementsByTagName("Record");
            for (int r = 0; r < registros.getLength(); r++) {
                Element registro = (Element) registros.item(r);
                if (!"GroupOfRecords".equals(registro.getParentNode().getNodeName())) {
                    continue; // registros aninhados não são criados diretamente
                }
                if (registro.getElementsByTagName("GroupOfInnerRecords").getLength() > 0) {
                    continue; // a leitura espera a linha do registro filho logo em seguida
                }
                Map<String, int[]> posicoes = new LinkedHashMap<>();
                Map<String, Object> valores = valoresNumericosCurtos(registro, posicoes);
                if (valores.isEmpty()) {
                    continue;
                }
                try {
                    String linha = confereReleitura(layout, registro.getAttribute("name"), valores,
                            tamanhoDaLinha(layout));
                    for (Map.Entry<String, int[]> campo : posicoes.entrySet()) {
                        int inicio = campo.getValue()[0];
                        String gravado = linha.substring(inicio, inicio + campo.getValue()[1]);
                        assertTrue(campo.getKey() + " gravado como [" + gravado + "]", gravado.matches("\\d+"));
                    }
                    conferidos += valores.size();
                } catch (Exception | AssertionError e) {
                    falhas.add(layout + "/" + registro.getAttribute("name") + ": " + causaRaiz(e));
                }
            }
        }
        assertEquals("Registros com campos numéricos gravados ou relidos errado: " + falhas, 0, falhas.size());
        assertTrue("Poucos campos conferidos: " + conferidos, conferidos > 100);
    }

    /**
     * O valor decimal é gravado com as casas do formato do campo. Antes, um valor com mais casas saía com ponto
     * ({@code 1.00} num campo de 1 casa gravava {@code "10.0"}). Casas a mais são arredondadas (HALF_UP).
     */
    @Test
    public void decimalGravaComAsCasasDoFormato() throws Exception {
        String layout = "layout_referencia_febraban_cnab_400";
        Map<String, int[]> posicoes = new LinkedHashMap<>();
        try (InputStream xml = TestTexgitLayoutsXml.class
                .getResourceAsStream("/layouts/" + layout + ".txg.xml")) {
            NodeList registros = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
                    .getElementsByTagName("Record");
            for (int r = 0; r < registros.getLength(); r++) {
                Element registro = (Element) registros.item(r);
                if ("DETAILS".equals(registro.getAttribute("name"))) {
                    valoresNumericosCurtos(registro, posicoes);
                }
            }
        }
        int[] taxaIOF = posicoes.get("TaxaIOF"); // 5 posições, formato DECIMAL_D (1 casa)
        assertNotNull(taxaIOF);

        String[][] casos = {
                { "1.00", "00010", "1.0" }, // casas a mais, sem perda
                { "1.25", "00013", "1.3" }, // casas a mais, arredondadas
                { "2", "00020", "2.0" }, // casas a menos
                { "12.3", "00123", "12.3" }, // casas certas
        };
        for (String[] caso : casos) {
            Map<String, Object> valores = new LinkedHashMap<>();
            valores.put("TaxaIOF", new BigDecimal(caso[0]));
            IRecord gravado = abreLayout(layout).createRecord("DETAILS");
            valores.forEach(gravado::setValue);
            String linha = gravado.write();
            assertEquals(caso[0], caso[1], linha.substring(taxaIOF[0], taxaIOF[0] + taxaIOF[1]));

            IFlatFile<IRecord> lido = abreLayout(layout);
            lido.read(Arrays.asList(linha));
            IRecord relido = lido.getRecords("DETAILS").iterator().next();
            assertEquals(caso[0], 0, new BigDecimal(caso[2]).compareTo(relido.getValue("TaxaIOF")));
        }
    }

    private static String causaRaiz(Throwable e) {
        Throwable causa = e;
        while (causa.getCause() != null) {
            causa = causa.getCause();
        }
        return causa == e ? e.toString() : e.getMessage() + " <- " + causa;
    }

    /** Tamanho da linha de cada layout: CNAB 240, Custódia 250, RedeCard 1024 e CNAB 400 nos demais. */
    private static int tamanhoDaLinha(String layout) {
        if (layout.startsWith("LayoutCEF") || layout.startsWith("LayoutCef")) {
            return 240;
        } else if (layout.contains("Custodia250")) {
            return 250;
        } else if (layout.contains("RedeCard")) {
            return 1024;
        }
        return 400;
    }

    /**
     * Um valor curto para cada campo numérico do registro que não tenha valor fixo nem nome repetido. Em
     * {@code posicoes}, guarda o início (a partir de 0) e o tamanho de cada um desses campos na linha.
     */
    private static Map<String, Object> valoresNumericosCurtos(Element registro, Map<String, int[]> posicoes) {
        Map<String, Integer> ocorrencias = new LinkedHashMap<>();
        List<Element> campos = new ArrayList<>();
        NodeList filhos = registro.getElementsByTagName("GroupOfFields").item(0).getChildNodes();
        for (int i = 0; i < filhos.getLength(); i++) {
            if (filhos.item(i) instanceof Element) {
                Element campo = (Element) filhos.item(i);
                campos.add(campo);
                ocorrencias.merge(campo.getAttribute("name"), 1, Integer::sum);
            }
        }
        Map<String, Object> valores = new LinkedHashMap<>();
        int inicio = 0;
        for (Element campo : campos) {
            String nome = campo.getAttribute("name");
            int tamanho = Integer.parseInt(campo.getAttribute("length"));
            inicio += tamanho;
            if (!"Field".equals(campo.getTagName()) || campo.hasAttribute("value") || ocorrencias.get(nome) > 1) {
                continue;
            }
            switch (campo.getAttribute("type")) {
                case "INTEGER":
                    valores.put(nome, 1);
                    posicoes.put(nome, new int[] { inicio - tamanho, tamanho });
                    break;
                case "LONG":
                    valores.put(nome, 1L);
                    posicoes.put(nome, new int[] { inicio - tamanho, tamanho });
                    break;
                case "BIGDECIMAL":
                    valores.put(nome, new BigDecimal("1.00")); // 2 casas: também cobre os campos de 1 casa
                    posicoes.put(nome, new int[] { inicio - tamanho, tamanho });
                    break;
                default:
                    break;
            }
        }
        return valores;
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
        return confereReleitura(layout, registro, valores, 400);
    }

    private static String confereReleitura(String layout, String registro, Map<String, Object> valores,
            int tamanho) throws Exception {
        IRecord gravado = abreLayout(layout).createRecord(registro);
        valores.forEach(gravado::setValue);
        String linha = gravado.write();
        assertEquals(layout + "/" + registro, tamanho, linha.length());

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
