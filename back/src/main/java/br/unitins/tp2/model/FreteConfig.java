package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Configuracao unica do frete gratis (linha id = 1, V11). Sem a linha, vale o padrao: frete gratis desligado. */
@Entity
@Table(name = "frete_config")
public class FreteConfig {
    public static final int ID = 1;

    @Id
    public Integer id = ID;
    /** Subtotal dos produtos (ja com desconto) a partir do qual o frete fica gratis. Nulo = desligado. */
    @Column(name = "gratis_a_partir_de", precision = 10, scale = 2)
    public BigDecimal gratisAPartirDe;
    @Enumerated(EnumType.STRING) @Column(name = "gratis_tipo_entrega", nullable = false, length = 10)
    public TipoEntrega gratisTipoEntrega = TipoEntrega.NORMAL;
    @Column(name = "atualizado_em", nullable = false)
    public OffsetDateTime atualizadoEm;

    @PrePersist @PreUpdate
    void aoGravar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
