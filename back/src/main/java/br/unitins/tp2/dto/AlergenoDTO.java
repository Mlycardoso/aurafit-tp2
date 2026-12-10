package br.unitins.tp2.dto;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import br.unitins.tp2.model.Alergeno;
import br.unitins.tp2.model.AlergenoProduto;
import br.unitins.tp2.model.TipoAlergeno;
import jakarta.validation.constraints.NotNull;

/** Alergeno declarado no rotulo: CONTEM ou PODE_CONTER. Usado na entrada e na saida (admin e vitrine). */
public record AlergenoDTO(
        @NotNull(message = "Informe o alergênico.") Alergeno alergeno,
        @NotNull(message = "Informe se o produto contém ou pode conter o alergênico.") TipoAlergeno tipo) {

    /** Lista ordenada pela ordem do enum, para respostas estaveis. */
    public static List<AlergenoDTO> lista(Set<AlergenoProduto> alergenos) {
        return alergenos.stream()
                .sorted(Comparator.comparing(AlergenoProduto::getAlergeno))
                .map(a -> new AlergenoDTO(a.getAlergeno(), a.getTipo()))
                .toList();
    }
}
