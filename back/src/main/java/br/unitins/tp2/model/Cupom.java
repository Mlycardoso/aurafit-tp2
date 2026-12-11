package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

/** Cupom de desconto cadastrado pelo admin (V12). O desconto vale so sobre os produtos. */
@Entity
@Table(name = "cupom")
public class Cupom {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** Maiusculas, digitos, hifen e sublinhado (3 a 40). */
    @Column(nullable = false, unique = true, length = 40)
    public String codigo;
    @Column(length = 120)
    public String descricao;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    public TipoCupom tipo;
    /** Percentual (0 a 100, exclusivo) ou reais, conforme o tipo. */
    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal valor;
    @Column(name = "valor_minimo", precision = 10, scale = 2)
    public BigDecimal valorMinimo;
    public OffsetDateTime inicio;
    public OffsetDateTime fim;
    @Column(name = "limite_total")
    public Integer limiteTotal;
    @Column(name = "limite_por_cliente")
    public Integer limitePorCliente;
    @Column(nullable = false)
    public boolean ativo = true;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "atualizado_em", nullable = false)
    public OffsetDateTime atualizadoEm;

    /** Desconto sobre o subtotal dos produtos, arredondado ao centavo e nunca maior que o subtotal. */
    public BigDecimal descontoSobre(BigDecimal subtotal) {
        BigDecimal desconto = tipo == TipoCupom.PERCENTUAL
                ? subtotal.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : valor.setScale(2, RoundingMode.HALF_UP);
        return desconto.min(subtotal).setScale(2, RoundingMode.HALF_UP);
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
