package br.unitins.tp2.dto;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import br.unitins.tp2.model.StatusAvaliacao;

public final class AvaliacaoDTOs {
    private AvaliacaoDTOs() {}
    public record Criar(@NotNull @Min(1) @Max(5) Integer nota, @NotBlank @Size(max=1000) String comentario,
            @NotNull @Positive Long pedidoId) {}
    public record Publica(Long id, String autor, short nota, String comentario, LocalDateTime data) {}
    public record Admin(Long id, Long produtoId, String produto, short nota, String comentario, String autor,
            Long pedidoId, StatusAvaliacao status, LocalDateTime data, OffsetDateTime moderadoEm) {}
    public record Elegibilidade(boolean podeAvaliar, boolean jaAvaliou, Long pedidoId) {}
    public record Resumo(double mediaAvaliacoes, long quantidadeAvaliacoes) {}
}
