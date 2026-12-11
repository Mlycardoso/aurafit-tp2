package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Uma linha da tabela de frete (V11): UF (ou nacional, quando {@code uf} e nulo), faixa de peso e tipo de entrega. */
@Entity
@Table(name = "faixa_frete")
public class FaixaFrete {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** Nulo = vale para todo o Brasil (usada quando a UF nao tem faixa propria). */
    @Column(length = 2)
    public String uf;
    @Column(name = "peso_min_g", nullable = false)
    public int pesoMinG;
    @Column(name = "peso_max_g", nullable = false)
    public int pesoMaxG;
    @Enumerated(EnumType.STRING) @Column(name = "tipo_entrega", nullable = false, length = 10)
    public TipoEntrega tipoEntrega;
    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal valor;
    @Column(name = "dias_uteis", nullable = false)
    public int diasUteis;
    @Column(nullable = false)
    public boolean ativo = true;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "atualizado_em", nullable = false)
    public OffsetDateTime atualizadoEm;

    public boolean cobre(int pesoGramas) {
        return pesoGramas >= pesoMinG && pesoGramas <= pesoMaxG;
    }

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
