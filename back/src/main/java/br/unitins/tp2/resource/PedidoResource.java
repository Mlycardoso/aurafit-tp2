package br.unitins.tp2.resource;

import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.PedidoDTOs;
import br.unitins.tp2.dto.PagamentoDTOs;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoEntrega;
import java.time.LocalDate;
import br.unitins.tp2.service.PedidoService;
import br.unitins.tp2.service.PagamentoService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;

@Path("/pedidos")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PedidoResource {
    @Inject PedidoService service;
    @Inject PagamentoService pagamentos;

    @POST @RolesAllowed("CLIENTE")
    public Response create(@NotNull @Valid PedidoDTOs.CreateRequest request, @Context SecurityContext context) {
        return Response.status(Response.Status.CREATED).entity(service.create(request, context)).build();
    }

    // Frete e prazo publicos sem CEP (faixas nacionais da tabela de frete, V11).
    @GET @Path("/opcoes-entrega") @jakarta.annotation.security.PermitAll
    public java.util.List<PedidoDTOs.OpcaoEntrega> opcoesEntrega() { return service.opcoesEntrega(); }

    @GET @Path("/meus") @RolesAllowed("CLIENTE")
    public PageResponse<PedidoDTOs.Response> mine(@Context SecurityContext context,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("10")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return service.mine(context, page, pageSize);
    }

    @GET @RolesAllowed("ADMIN")
    public PageResponse<PedidoDTOs.Response> list(@QueryParam("status") StatusPedido status,
            @QueryParam("nome") @Size(max = 120, message = "A busca deve ter no máximo 120 caracteres.") String name,
            @QueryParam("de") String de, @QueryParam("ate") String ate,
            @QueryParam("tipoEntrega") TipoEntrega tipoEntrega,
            @QueryParam("atrasados") @DefaultValue("false") boolean atrasados,
            @QueryParam("sort") @DefaultValue("dataHora")
            @Pattern(regexp = PedidoDTOs.Filtro.ORDENS, message = "Ordenação inválida. Use dataHora, prazoEntrega, total ou nomeCliente.") String sort,
            @QueryParam("dir") @DefaultValue("desc")
            @Pattern(regexp = PedidoDTOs.Filtro.DIRECOES, message = "Direção inválida. Use asc ou desc.") String dir,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("10")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return service.list(new PedidoDTOs.Filtro(status, name, data("de", de), data("ate", ate), tipoEntrega, atrasados, sort, dir), page, pageSize);
    }

    /** Data AAAA-MM-DD do filtro; invalida -> 400 no campo (a conversao automatica do JAX-RS daria 404). */
    private static LocalDate data(String campo, String valor) {
        if (valor == null || valor.isBlank()) return null;
        try {
            return LocalDate.parse(valor.strip());
        } catch (java.time.format.DateTimeParseException e) {
            throw br.unitins.tp2.exception.ValidationException.of(campo, "Data inválida. Use o formato AAAA-MM-DD.");
        }
    }

    /** Contadores do painel de pedidos: pendentes, atrasados e enviados hoje. */
    @GET @Path("/resumo") @RolesAllowed("ADMIN")
    public PedidoDTOs.Resumo resumo() { return service.resumo(); }

    @GET @Path("/{id}") @RolesAllowed({"ADMIN", "CLIENTE"})
    public PedidoDTOs.Response find(@PathParam("id") long id, @Context SecurityContext context) { return service.find(id, context); }

    @PATCH @Path("/{id}/enviar") @RolesAllowed("ADMIN")
    public PedidoDTOs.Response markSent(@PathParam("id") long id) { return service.markSent(id); }

    // ---- Pagamento (Fase 2.6). O valor e sempre o total gravado no pedido.

    /** Nova tentativa de pagamento do proprio pedido (Pix, boleto ou cartao ja tokenizado no navegador). */
    @POST @Path("/{id}/pagamentos") @RolesAllowed("CLIENTE")
    public PagamentoDTOs.Situacao pagar(@PathParam("id") long id, @NotNull(message = "Escolha a forma de pagamento.") @Valid PagamentoDTOs.PagarRequest request,
            @Context SecurityContext context) {
        return pagamentos.pagar(id, request, context);
    }

    @GET @Path("/{id}/pagamento") @RolesAllowed({"ADMIN", "CLIENTE"})
    public PagamentoDTOs.Situacao pagamento(@PathParam("id") long id, @Context SecurityContext context) {
        return pagamentos.situacao(id, context);
    }

    /** Consulta o gateway de novo (botao "ja paguei" e acompanhamento do Pix). */
    @POST @Path("/{id}/pagamento/verificar") @RolesAllowed("CLIENTE")
    public PagamentoDTOs.Situacao verificar(@PathParam("id") long id, @Context SecurityContext context) {
        return pagamentos.verificar(id, context);
    }

    @POST @Path("/{id}/cancelar") @RolesAllowed("CLIENTE")
    public PagamentoDTOs.Situacao cancelar(@PathParam("id") long id, @Context SecurityContext context) {
        return pagamentos.cancelar(id, context);
    }

    @POST @Path("/{id}/reembolsar") @RolesAllowed("ADMIN")
    public PagamentoDTOs.Situacao reembolsar(@PathParam("id") long id, @Context SecurityContext context) {
        return pagamentos.reembolsar(id, context);
    }

    /** So no modo demonstracao: o ADMIN aprova o boleto pendente. */
    @POST @Path("/{id}/pagamento/aprovar-boleto") @RolesAllowed("ADMIN")
    public PagamentoDTOs.Situacao aprovarBoleto(@PathParam("id") long id) {
        return pagamentos.aprovarBoletoSimulado(id);
    }
}
