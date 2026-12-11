package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.unitins.tp2.dto.RelatorioDTOs;

class RelatorioExporterTest {
    private static RelatorioDTOs.Vendas relatorio(String nome) {
        return new RelatorioDTOs.Vendas(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"),
                new BigDecimal("125.50"), 1, new BigDecimal("125.50"), BigDecimal.ZERO, new BigDecimal("9.90"),
                List.of(new RelatorioDTOs.SerieDiaria(LocalDate.parse("2026-12-01"), new BigDecimal("125.50")),
                        new RelatorioDTOs.SerieDiaria(LocalDate.parse("2026-12-02"), BigDecimal.ZERO)),
                List.of(new RelatorioDTOs.Ranking(nome, "SKU-1", 1, new BigDecimal("125.50"))), List.of(), List.of(), List.of(), List.of());
    }

    @Test
    void csvIncluiBomSeparadorEProtegeTextoPerigoso() {
        byte[] bytes = new RelatorioCsvExporter().exportar(relatorio("=1+1"));
        assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, java.util.Arrays.copyOf(bytes, 3));
        String csv = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains(";"));
        assertTrue(csv.contains("\"'=1+1 (SKU-1)\""));
        assertTrue(csv.contains("125.50"));
    }

    @Test
    void pdfA4TemCabecalhoEConteudo() {
        byte[] bytes = new RelatorioPdfExporter().exportar(relatorio("Produto Teste"));
        assertTrue(bytes.length > 100);
        assertTrue(new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF"));
    }
}
