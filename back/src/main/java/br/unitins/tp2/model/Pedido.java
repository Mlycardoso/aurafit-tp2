package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

@Entity
public class Pedido extends DefaultEntity {
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "cliente_id", nullable = false)
    public Cliente cliente;
    @Column(nullable = false) public OffsetDateTime dataHora;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public StatusPedido status;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public TipoEntrega tipoEntrega;
    @Column(nullable = false, precision = 10, scale = 2) public BigDecimal frete;
    @Column(nullable = false) public LocalDate prazoEntrega;
    @Column(nullable = false, length = 120) public String nomeCliente;
    @Column(nullable = false, length = 8) public String cep;
    @Column(nullable = false, length = 160) public String logradouro;
    @Column(nullable = false, length = 20) public String numero;
    @Column(length = 100) public String complemento;
    @Column(nullable = false, length = 100) public String bairro;
    @Column(nullable = false, length = 100) public String municipio;
    @Column(nullable = false, length = 60) public String estado;
    /** Soma dos itens (V10). total = subtotal - desconto + frete. */
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal subtotal;
    /** Desconto do cupom, so sobre os produtos (V10). */
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal desconto = BigDecimal.ZERO;
    @Column(name = "cupom_codigo", length = 40) public String cupomCodigo;
    @Column(name = "peso_total_gramas") public Integer pesoTotalGramas;
    /** Ate quando o estoque fica reservado esperando o pagamento (obrigatorio em AGUARDANDO_PAGAMENTO). */
    @Column(name = "reserva_expira_em") public OffsetDateTime reservaExpiraEm;
    @Column(name = "tentativas_pagamento", nullable = false) public int tentativasPagamento;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal total;
    /** Quando o admin marcou como enviado (V7); null nos pendentes e nos enviados antes da V7. */
    @Column(name = "dataenvio") public OffsetDateTime dataEnvio;
    // BatchSize: a lista paginada carrega os itens de varios pedidos numa consulta so (evita N+1).
    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @org.hibernate.annotations.BatchSize(size = 100)
    public List<ItemPedido> itens = new ArrayList<>();
}
