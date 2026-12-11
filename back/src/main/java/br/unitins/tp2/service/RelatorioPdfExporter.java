package br.unitins.tp2.service;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import br.unitins.tp2.dto.RelatorioDTOs;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RelatorioPdfExporter {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Font TITULO = new Font(Font.HELVETICA, 20, Font.BOLD);
    private static final Font SECAO = new Font(Font.HELVETICA, 13, Font.BOLD);
    private static final Font TEXTO = new Font(Font.HELVETICA, 9);

    public byte[] exportar(RelatorioDTOs.Vendas r) {
        try (var out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 36, 36, 38, 38);
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("AuraFit", TITULO));
            document.add(new Paragraph("Relatório de vendas · " + DATA.format(r.de()) + " a " + DATA.format(r.ate()), TEXTO));
            document.add(Chunk.NEWLINE);
            secao(document, "Totais do período");
            PdfPTable totais = tabela("Indicador", "Valor");
            linha(totais, "Faturamento", moeda(r.faturamento()));
            linha(totais, "Pedidos pagos", Long.toString(r.pedidosPagos()));
            linha(totais, "Ticket médio", moeda(r.ticketMedio()));
            linha(totais, "Descontos de cupom", moeda(r.descontosCupons()));
            linha(totais, "Frete cobrado", moeda(r.freteCobrado()));
            document.add(totais);
            tabelaDiaria(document, r);
            tabelaRanking(document, "Produtos", r.produtos());
            tabelaRanking(document, "Marcas", r.marcas());
            secao(document, "Formas de pagamento");
            PdfPTable formas = tabela("Forma", "Pedidos", "Valor");
            r.formasPagamento().forEach(x -> linha(formas, x.forma().name(), Long.toString(x.quantidade()), moeda(x.valor())));
            document.add(formas);
            secao(document, "Tipos de entrega");
            PdfPTable entregas = tabela("Entrega", "Pedidos", "Frete");
            r.tiposEntrega().forEach(x -> linha(entregas, x.tipo().name(), Long.toString(x.quantidade()), moeda(x.valorFrete())));
            document.add(entregas);
            secao(document, "Cupons usados");
            PdfPTable cupons = tabela("Cupom", "Usos", "Desconto");
            r.cupons().forEach(x -> linha(cupons, x.codigo(), Long.toString(x.usos()), moeda(x.desconto())));
            document.add(cupons);
            document.close();
            return out.toByteArray();
        } catch (DocumentException | java.io.IOException e) {
            throw new IllegalStateException("Não foi possível gerar o PDF do relatório.", e);
        }
    }

    private static void tabelaDiaria(Document document, RelatorioDTOs.Vendas r) throws DocumentException {
        secao(document, "Faturamento diário");
        PdfPTable t = tabela("Dia", "Faturamento");
        r.serieDiaria().forEach(x -> linha(t, DATA.format(x.dia()), moeda(x.faturamento())));
        document.add(t);
    }
    private static void tabelaRanking(Document document, String titulo, java.util.List<RelatorioDTOs.Ranking> linhas) throws DocumentException {
        secao(document, "Ranking por " + titulo.toLowerCase(Locale.ROOT));
        PdfPTable t = tabela("Nome", "Quantidade", "Valor");
        linhas.forEach(x -> linha(t, x.nome(), Long.toString(x.quantidade()), moeda(x.valor())));
        document.add(t);
    }
    private static void secao(Document d, String titulo) throws DocumentException {
        d.add(new Paragraph(titulo, SECAO)); d.add(new Paragraph(" ", TEXTO));
    }
    private static PdfPTable tabela(String... titulos) throws DocumentException {
        PdfPTable tabela = new PdfPTable(titulos.length);
        tabela.setWidthPercentage(100);
        for (String titulo : titulos) {
            com.lowagie.text.pdf.PdfPCell celula = new com.lowagie.text.pdf.PdfPCell(new Phrase(titulo, new Font(Font.HELVETICA, 9, Font.BOLD)));
            celula.setBackgroundColor(new java.awt.Color(232, 235, 240));
            tabela.addCell(celula);
        }
        return tabela;
    }
    private static void linha(PdfPTable t, String... valores) {
        for (String valor : valores) t.addCell(new Phrase(valor == null ? "" : valor, TEXTO));
    }
    private static String moeda(java.math.BigDecimal valor) {
        return String.format(Locale.forLanguageTag("pt-BR"), "R$ %,.2f", valor);
    }
}
