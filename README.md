# Bopepo Cobrança

[![Java CI](https://github.com/sillassanttos/bopepo/actions/workflows/maven.yml/badge.svg)](https://github.com/sillassanttos/bopepo/actions/workflows/maven.yml)
[![Licença Apache 2.0](https://img.shields.io/badge/licen%C3%A7a-Apache%202.0-blue.svg)](LICENSE)
![Java 11+](https://img.shields.io/badge/Java-11%2B-orange.svg)

Biblioteca Java para **boletos bancários**: PDF, linha digitável, código de barras, **boleto com Pix (Bolepix)** e
arquivos de remessa e retorno CNAB.

> **English summary:** Java library for Brazilian bank slips (*boleto*): PDF rendering, digitable line, barcode, Pix QR
> code and CNAB 240/400 files. This fork replaces iText 5 (AGPL) with OpenPDF (LGPL/MPL) and adds Banco Inter support,
> including a client for its billing API.

Este repositório é um fork de [`braully/bopepo`](https://github.com/braully/bopepo), mantido por **Braully Rocha da
Silva**, que por sua vez continua o projeto **JRimum Bopepo**. O mérito da biblioteca é dos autores originais (veja os
[créditos](#créditos-e-histórico)).

![Ficha de compensação de um boleto de demonstração com QR Code Pix](doc/imgs/exemplo-boleto-pix.png)

<sub>Boleto de demonstração, com dados fictícios. O código de barras e o QR Code foram borrados de propósito.</sub>

## O que este fork acrescenta

| Mudança | Para que serve |
|---|---|
| **OpenPDF 1.4.2** no lugar do iText 5 | Sai a licença AGPL e entra LGPL/MPL, compatível com sistemas de código fechado |
| **Banco Inter (077)** | Campo livre completo, conferido contra a linha digitável de um boleto emitido pelo banco |
| **QR Code Pix no PDF** | `boleto.setPixCopiaECola(...)` imprime o QR Code à direita do código de barras |
| **[`bpp-cobranca-inter`](bpp-cobranca-inter/README.md)** | Cliente da API Cobrança v3 do Inter: emitir, consultar, cancelar, PDF e webhook |
| **Build reproduzível** | Versões fixas de dependências e compilação com `release 11` |
| **Correções** | Parâmetro bancário em texto na fachada, testes de imagem do PDF reativados e exemplos deste README |

A lista completa está no [CHANGELOG](CHANGELOG.md).

> [!IMPORTANT]
> O cliente da API do Inter foi testado **somente com respostas gravadas**, no formato da especificação oficial. Ele
> **ainda não foi executado no sandbox nem em produção**. Teste no sandbox antes de usar. Relatos são bem-vindos.

## Instalação

Precisa de JDK 11 ou superior e Maven. O build foi conferido com JDK 25 e Maven 3.6.3.

```bash
git clone https://github.com/sillassanttos/bopepo.git
cd bopepo
mvn clean install

# opcional: cliente da API do Banco Inter
mvn -f bpp-cobranca-inter/pom.xml clean install
```

Depois, no `pom.xml` do seu projeto:

```xml
<dependency>
    <groupId>io.github.braully</groupId>
    <artifactId>bpp-cobranca</artifactId>
    <version>2.0.2-SNAPSHOT</version>
</dependency>
```

> As mudanças deste fork **não estão no Maven Central**. Os artefatos publicados lá (como o `2.0.1`) são os do projeto
> `braully/bopepo`.

## Bancos e layouts

Todo boleto precisa ser **registrado no banco**, por API ou por arquivo de remessa. Gerar o PDF não registra a cobrança.

Boleto registrado: Banco do Brasil, Bradesco, Caixa, Itaú, Santander e Sicredi. No **Inter**, o registro é feito pela API
(módulo `bpp-cobranca-inter`). Outros bancos estão em `org.jrimum.bopepo.BancosSuportados`; confira a situação de cada um
antes de usar.

| Layout de cobrança | Remessa | Retorno | Observação |
|---|:---:|:---:|---|
| Febraban CNAB 240, versão 5.0 | ✔ | ✔ | [Padrão](https://portal.febraban.org.br/pagina/3053/33/pt-br/layout-240) |
| Banco do Brasil CNAB 240 | ✔ | ✔ | [Manual](https://www.bb.com.br/docs/pub/emp/empl/dwn/CNAB240SegPQRSTY.pdf) |
| Caixa CNAB 240 | ✔ | ✔ | Por @EdsonIsaac, [manual](http://www.caixa.gov.br/Downloads/cobranca-caixa/Manual_de_Leiaute_de_Arquivo_Eletronico_CNAB_240.pdf) |
| Bradesco CNAB 400 | ✔ | ✔ | Por @EdsonIsaac, [manual](https://banco.bradesco/assets/pessoajuridica/pdf/4008-524-0121-layout-cobranca-versao-portugues.pdf) |
| Itaú CNAB 240 | ✔ | ✔ | Baseado no Febraban; precisa de ajustes do banco |
| Santander CNAB 240 | ✔ | ✔ | Baseado no Febraban; precisa de ajustes do banco |
| Sicredi CNAB 240 | ✔ | ✔ | Baseado no Febraban; precisa de ajustes do banco |

## Exemplos

Todos os dados são fictícios, e os boletos gerados não podem ser pagos.

### Boleto simples

```java
import com.github.braully.boleto.BoletoCobranca;
import org.jrimum.bopepo.view.BoletoViewer;

public class ExemploBoletoSimples {

    public static void main(String... args) {
        BoletoCobranca boleto = new BoletoCobranca();
        boleto.sacado("Pagador de Demonstração").sacadoCpf("111.444.777-35");
        boleto.cedente("Beneficiário de Demonstração").cedenteCnpj("11.222.333/0001-81");
        boleto.banco("1").agencia("1").conta("1").carteira("1");
        boleto.numeroDocumento("1")
                .nossoNumero("1234567890")
                .valor(100.23).dataVencimento("15/12/2026");

        boleto.gerarLinhaDigitavel();
        System.out.println(boleto.getLinhaDigitavel().write());
        BoletoViewer.create(boleto).getPdfAsFile("boleto.pdf");
    }
}
```

### Banco do Brasil

Convênio de 7 posições, agência 8888-8, carteira 17 e nosso número com 17 posições. Confira a regra no manual do banco.

```java
import com.github.braully.boleto.BoletoCobranca;
import org.jrimum.bopepo.view.BoletoViewer;

public class ExemploBoletoBancoDoBrasil {

    public static void main(String... args) {
        BoletoCobranca boleto = new BoletoCobranca();
        boleto.sacado("Pagador de Demonstração").sacadoCpf("111.444.777-35");
        boleto.cedente("Beneficiário de Demonstração").cedenteCnpj("11.222.333/0001-81");
        boleto.banco("1")          // Banco do Brasil
                .agencia("8888-8") // agência com dígito
                .conta("1234567")  // código do convênio (7 posições)
                .carteira("17");   // cobrança registrada
        boleto.numeroDocumento("1")
                // nosso número com 17 posições (convênio + 10), único por boleto
                .nossoNumero("12345670000000001")
                .valor(100.23).dataVencimento("15/12/2026");

        boleto.gerarLinhaDigitavel();
        System.out.println(boleto.getLinhaDigitavel().write());
        BoletoViewer.create(boleto).getPdfAsFile("boleto-bb.pdf");
    }
}
```

![Boleto de exemplo do Banco do Brasil](doc/imgs/exemplo-boleto-bb.png)

### Banco Inter com QR Code Pix

O "Pix copia e cola" é devolvido pelo banco no registro da cobrança. A biblioteca desenha o QR Code a partir dele.

```java
import com.github.braully.boleto.BoletoCobranca;
import org.jrimum.bopepo.parametro.ParametroBancoInter;
import org.jrimum.bopepo.view.BoletoViewer;

public class ExemploBoletoInterPix {

    public static void main(String... args) {
        BoletoCobranca boleto = new BoletoCobranca();
        boleto.sacado("Pagador de Demonstração").sacadoCpf("111.444.777-35");
        boleto.cedente("Beneficiário de Demonstração").cedenteCnpj("11.222.333/0001-81");
        boleto.banco("077").agencia("1-9").conta("123456789-0").carteira("112")
                // número da operação informado pelo Inter (não é a conta corrente)
                .parametroBancario(ParametroBancoInter.NUMERO_DA_OPERACAO, "1234567");
        boleto.nossoNumero("1234567890") // sem o dígito: a biblioteca calcula
                .valor(150.00).dataVencimento("15/12/2026");

        // "Pix copia e cola" devolvido pelo banco; este texto é fictício e não paga nada
        boleto.setPixCopiaECola("00020101021226870014br.gov.bcb.pix2565qrcode.exemplo.invalido/pix/v2/cobv/demo"
                + "5204000053039865406150.005802BR5925BENEFICIARIO DE DEMONSTRA6014CIDADE EXEMPLO62070503***6304ABCD");

        boleto.gerarLinhaDigitavel();
        System.out.println(boleto.getLinhaDigitavel().write());
        BoletoViewer.create(boleto).getPdfAsFile("boleto-inter-pix.pdf");
    }
}
```

### Banco Inter pela API

Precisa das credenciais e do certificado da sua conta, **fora do repositório**. Veja o
[README do módulo](bpp-cobranca-inter/README.md).

```java
import com.github.braully.boleto.inter.*;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import org.jrimum.bopepo.Boleto;
import org.jrimum.bopepo.view.BoletoViewer;
import org.jrimum.domkee.banco.Cedente;
import org.jrimum.domkee.banco.NumeroDaConta;

public class ExemploInterApi {

    public static void main(String... args) throws Exception {
        CertificadoInter cert = CertificadoInter.dePem(
                Paths.get("local/inter/app.crt"), Paths.get("local/inter/app.key"));

        ClienteInterCobranca inter = ClienteInterCobranca.builder(AmbienteInter.SANDBOX)
                .credenciais(System.getenv("INTER_CLIENT_ID"), System.getenv("INTER_CLIENT_SECRET"))
                .certificado(cert)
                .build();

        NovaCobrancaInter nova = new NovaCobrancaInter("PED-1001", new BigDecimal("150.00"), LocalDate.of(2026, 12, 15))
                .pagador(PessoaInter.de("111.444.777-35", "Pagador de Demonstração")
                        .endereco("Rua Exemplo", "100", "Centro", "Cidade Exemplo", "MG", "30000-000"));

        CobrancaInter cobranca = inter.emitirEAguardar(nova, Duration.ofSeconds(30));

        // PDF desenhado pelo Bopepo, com o QR Code Pix
        Boleto boleto = BoletoInter.paraBoleto(cobranca,
                new Cedente("Beneficiário de Demonstração", "11.222.333/0001-81"),
                new NumeroDaConta(123456789, "0"));
        new BoletoViewer(boleto).getPdfAsFile("boleto.pdf");

        // ou o PDF do próprio banco
        byte[] pdfDoBanco = inter.pdf(cobranca.getCodigoSolicitacao());
    }
}
```

### Remessa CNAB 240

```java
import com.github.braully.boleto.LayoutsSuportados;
import com.github.braully.boleto.RemessaArquivo;
import java.util.Date;
import org.jrimum.utilix.DateFormat;

public class ExemploRemessa {

    public static void main(String... args) {
        RemessaArquivo remessa = new RemessaArquivo(LayoutsSuportados.LAYOUT_BB_CNAB240_COBRANCA_REMESSA);

        // cabeçalho do arquivo (obrigatório)
        remessa.addNovoCabecalho()
                .sequencialArquivo(1)
                .dataGeracao(new Date()).setVal("horaGeracao", new Date())
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .carteira("00");

        // cabeçalho do lote (obrigatório)
        remessa.addNovoCabecalhoLote()
                .operacao("R") // remessa
                .servico(1)    // cobrança
                .forma(1)      // crédito em conta
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .carteira("00");

        // um título: segmento P (cobrança) e segmento Q (pagador)
        remessa.addNovoDetalheSegmentoP()
                .valor(2.50)
                .valorDesconto(0).valorAcrescimo(0) // opcionais
                .dataGeracao(new Date())
                .dataVencimento(DateFormat.DDMMYYYY_B.parse("15/12/2026"))
                .numeroDocumento(1).nossoNumero(1)
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .sequencialRegistro(1)
                .carteira("00");

        remessa.addNovoDetalheSegmentoQ()
                .sacado("Pagador de Demonstracao", "11144477735")
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .sequencialRegistro(2)
                .carteira("00");

        // rodapé do lote (obrigatório)
        remessa.addNovoRodapeLote()
                .quantidadeRegistros(2)
                .valorTotalRegistros(1)
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .carteira("00");

        // rodapé do arquivo (obrigatório)
        remessa.addNovoRodape()
                .quantidadeRegistros(1)
                .valorTotalRegistros(1)
                .setVal("codigoRetorno", "1")
                .banco("0", "Banco").cedente("Empresa de Demonstracao", "1")
                .convenio("1", "1", "1", "1")
                .carteira("00");

        System.out.println(remessa.render());
    }
}
```

Saída (as datas de geração mudam a cada execução):

```text
00000000         200000000000001000000001001400000  00000100000000000011EMPRESA DE DEMONSTRACAO       BANCO                                   12811202605333300000110300000                                                                     
00000011R01  060 2000000000000001000000001001400000  00000100000000000011EMPRESA DE DEMONSTRACAO                                                                                       0000000000000000                                         
0000001300001P 01000001000000000000111                   11122000000000000001151220260000000000002.500000002N281120263000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000300000009           
0000001300002Q 011000011144477735PAGADOR DE DEMONSTRACAO                                                                        00000000                 0000000000000000                                        00000000000000000000000        
00000015         000002000000000000000001000000000000000000000000                                                                                                                                                                               
00099999         000001000001000000                                                                                                                                                                                                             
```

### Retorno CNAB 240

Use o layout do seu banco. A versão do layout também pode mudar os campos: confira a documentação.

```java
import com.github.braully.boleto.LayoutsSuportados;
import com.github.braully.boleto.RetornoArquivo;
import com.github.braully.boleto.TituloArquivo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public class ExemploRetorno {

    public static void main(String... args) throws IOException {
        // arquivo de retorno fornecido pelo banco
        List<String> linhas = Files.readAllLines(Paths.get(args[0]), StandardCharsets.ISO_8859_1);
        linhas.removeIf(String::isBlank); // uma linha em branco no fim faz a leitura falhar

        RetornoArquivo retorno = new RetornoArquivo(LayoutsSuportados.LAYOUT_FEBRABAN_CNAB240);
        retorno.parse(linhas);

        for (TituloArquivo titulo : retorno.detalhesAsTitulos()) {
            System.out.println("segmento=" + titulo.segmento()
                    + " nossoNumero=" + titulo.nossoNumero()
                    + " movimento=" + titulo.movimentoCodigo()
                    + " valorPago=" + titulo.valorPagamento()
                    + " rejeicoes=" + titulo.rejeicoes());
        }
    }
}
```

### Layout próprio de remessa ou retorno

```java
import com.github.braully.boleto.TagLayout;
import java.text.SimpleDateFormat;
import static com.github.braully.boleto.TagLayout.TagCreator.tag;

public class ExemploLayout {

    // exemplo completo: o layout FEBRABAN CNAB 240 em com.github.braully.boleto.LayoutsSuportados
    public static void main(String... args) {
        TagLayout arquivo = tag("arquivo");
        arquivo.with(
                tag("cabecalho").with(
                        tag("branco").length(240)),
                tag("detalhe").with(
                        tag("codigoBanco").length(3),
                        tag("branco").val("  "),                   // literal fixo
                        tag("codigoMoeda").val("09"),
                        tag("codigoRegistro").length(1).id(true),  // identifica o tipo da linha
                        tag("segmento").id(true).value("D"),
                        tag("dataVencimento").length(8).format(new SimpleDateFormat("ddMMyyyy"))),
                tag("rodape").with(
                        tag("branco").length(240)));

        System.out.println(arquivo);
    }
}
```

## Como contribuir

Faça um fork, altere, crie o teste e envie um pull request. Antes, rode:

```bash
mvn clean install
mvn -f bpp-cobranca-inter/pom.xml test
```

Nunca envie credenciais, certificados nem dados de pessoas ou empresas reais.

## Créditos e histórico

- **JRimum Bopepo**, projeto original: Gilmar P. S. L., Misael Barreto, Rômulo Augusto e colaboradores.
- **[`braully/bopepo`](https://github.com/braully/bopepo)**: Braully Rocha da Silva unificou as branches e os projetos
  `bopepo`, `domkee`, `utilix`, `vallia`, `texgit`, `texgit-febraban`, `helio` e `litio`, reduziu os pacotes, criou a
  fachada, atualizou a biblioteca para Java 11 e publicou no Maven Central.
- **Este fork**: as mudanças listadas em [O que este fork acrescenta](#o-que-este-fork-acrescenta).

Referências:

- [Curso em vídeo de boleto com Bopepo](https://t2ti.com/curso/video/java/bopepo/)
- [Grupo de discussão jrimum-community](https://groups.google.com/g/jrimum-community)
- [Documentação original (Web Archive)](http://web.archive.org/web/20210731153836/http://jrimum.org/bopepo/)

## Licença

[Apache License 2.0](LICENSE).
