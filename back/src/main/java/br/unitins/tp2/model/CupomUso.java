package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Uso de um cupom por um pedido (V12): um por pedido. */
@Entity
@Table(name = "cupom_uso")
public class CupomUso {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "cupom_id", nullable = false)
    public Cupom cupom;
    @OneToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "pedido_id", nullable = false, unique = true)
    public Pedido pedido;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "cliente_id", nullable = false)
    public Cliente cliente;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    public StatusCupomUso status;
    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal desconto;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "atualizado_em", nullable = false)
    public OffsetDateTime atualizadoEm;

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAlterar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
