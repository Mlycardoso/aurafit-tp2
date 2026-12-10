package br.unitins.tp2.model;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Linha de produto_alergeno (V6). Igualdade pelo alergeno: um por produto. */
@Embeddable
public class AlergenoProduto {

    @Enumerated(EnumType.STRING)
    @Column(name = "alergeno", length = 20, nullable = false)
    private Alergeno alergeno;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", length = 20, nullable = false)
    private TipoAlergeno tipo;

    protected AlergenoProduto() {}

    public AlergenoProduto(Alergeno alergeno, TipoAlergeno tipo) {
        this.alergeno = alergeno;
        this.tipo = tipo;
    }

    public Alergeno getAlergeno() { return alergeno; }
    public TipoAlergeno getTipo() { return tipo; }

    @Override
    public boolean equals(Object o) {
        return o instanceof AlergenoProduto outro && alergeno == outro.alergeno;
    }

    @Override
    public int hashCode() {
        return Objects.hash(alergeno);
    }
}
