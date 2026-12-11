package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class PedidoDTOs {
    private PedidoDTOs() {}
    public record ItemRequest(@Positive(message = "Produto inválido.") long produtoId,
            @Min(value = 1, message = "A quantidade mínima é 1.") int quantidade) {}
    public record CreateRequest(@NotNull(message = "Escolha o tipo de entrega.") TipoEntrega tipoEntrega,
            @NotEmpty(message = "O pedido precisa de pelo menos um item.") List<@NotNull(message = "Item inválido.") @Valid ItemRequest> itens,
            /** Codigo do cupom (opcional, Fase 2.6); validado de novo e reservado na criacao do pedido. */
            @Size(max = 40, message = "Cupom inválido.") String cupom) {}
    public record ItemResponse(Long produtoId, String nomeProduto, String sku, int quantidade, BigDecimal precoUnitario) {}
    public record Response(Long id, OffsetDateTime dataHora, StatusPedido status, OffsetDateTime dataEnvio, TipoEntrega tipoEntrega,
            BigDecimal frete, LocalDate prazoEntrega, String nomeCliente, String cep, String logradouro,
            String numero, String complemento, String bairro, String municipio, String estado,
            BigDecimal total, List<ItemResponse> itens, BigDecimal subtotal, BigDecimal desconto, String cupomCodigo,
            OffsetDateTime reservaExpiraEm) {}
    public record OpcaoEntrega(TipoEntrega tipo, String nome, BigDecimal frete, int diasUteis, LocalDate prazoEstimado) {}

    /**
     * Filtros da lista do admin (GET /pedidos). Datas sao dias do fuso America/Sao_Paulo aplicados sobre
     * {@code dataHora}; {@code atrasados} = pendentes com prazo anterior a hoje. {@code sort} vem da lista branca.
     */
    public record Filtro(StatusPedido status, String nome, LocalDate de, LocalDate ate, TipoEntrega tipoEntrega,
            boolean atrasados, String sort, String dir) {
        public static final String ORDENS = "dataHora|prazoEntrega|total|nomeCliente";
        public static final String DIRECOES = "asc|desc";
    }

    /** Contadores do topo da tela de pedidos do admin. */
    public record Resumo(long pendentes, long atrasados, long enviadosHoje) {}
}
