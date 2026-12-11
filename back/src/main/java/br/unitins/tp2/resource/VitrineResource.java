package br.unitins.tp2.resource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import br.unitins.tp2.dto.CupomDTOs;
import br.unitins.tp2.dto.FreteDTOs;
import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.service.CupomService;
import br.unitins.tp2.service.FreteService;
import br.unitins.tp2.service.VitrineService;
import jakarta.validation.constraints.NotBlank;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * API publica da loja: so devolve o DTO de vitrine (sem estoque exato, fornecedores ou dados administrativos).
 * O cadastro completo continua em {@code /produtos}, restrito ao ADMIN.
 */
@Path("vitrine")
@PermitAll
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class VitrineResource {

    @Inject
    VitrineService service;

    @Inject
    FreteService fretes;

    @Inject
    CupomService cupons;

    @GET
    @Path("/produtos")
    public PageResponse<VitrineDTOs.ProdutoVitrine> listar(
            @QueryParam("q") @Size(max = 80, message = "A busca aceita no máximo 80 caracteres.") String q,
            @QueryParam("categoria") @Positive(message = "Categoria inválida.") Long categoria,
            @QueryParam("marca") @Positive(message = "Marca inválida.") Long marca,
            @QueryParam("sabor") @Size(max = 60, message = "Sabor inválido.") String sabor,
            @QueryParam("peso") @Positive(message = "Peso inválido.") Integer peso,
            @QueryParam("precoMax") @DecimalMin(value = "0", message = "Preço máximo inválido.") BigDecimal precoMax,
            @QueryParam("ordenar") String ordenar,
            @QueryParam("ids") String ids,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("12")
            @Min(value = 1, message = Paginacao.TAMANHO)
            @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        var consulta = new VitrineService.Consulta(q, categoria, marca, sabor, peso, precoMax,
                VitrineService.Ordem.of(ordenar), ids(ids));
        return service.listar(consulta, page, pageSize);
    }

    @GET
    @Path("/produtos/{id}")
    public VitrineDTOs.ProdutoVitrine detalhar(@PathParam("id") long id) {
        return service.detalhar(id);
    }

    @GET
    @Path("/filtros")
    public VitrineDTOs.Filtros filtros(@QueryParam("categoria") Long categoria) {
        return service.filtros(categoria);
    }

    @POST
    @Path("/carrinho/validar")
    public VitrineDTOs.CarrinhoValidado validarCarrinho(
            @NotNull(message = "Informe os itens do carrinho.") @Valid VitrineDTOs.CarrinhoRequest request) {
        return service.validarCarrinho(request);
    }

    /** Cotacao do carrinho pelo CEP (so a UF e usada). Limitada por IP no Nginx, como a consulta de CEP. */
    @POST
    @Path("/frete")
    public FreteDTOs.Cotacao cotarFrete(@NotNull(message = "Informe o CEP e os itens.") @Valid FreteDTOs.CotacaoRequest request) {
        return fretes.cotar(request.cep(), request.itens());
    }

    /** Cotacao de 1 unidade na pagina do produto. Limitada por IP no Nginx. */
    @GET
    @Path("/produtos/{id}/frete")
    public FreteDTOs.Cotacao cotarFreteProduto(@PathParam("id") long id,
            @QueryParam("cep") @NotBlank(message = "Informe o CEP.") @Size(max = 9, message = "CEP inválido.") String cep) {
        return fretes.cotarProduto(id, cep);
    }

    /** Confere o cupom no carrinho (so CLIENTE: os limites sao por cliente). Limitado por IP no Nginx. */
    @POST
    @Path("/cupons/validar")
    @jakarta.annotation.security.RolesAllowed("CLIENTE")
    public CupomDTOs.Validado validarCupom(@NotNull(message = "Informe o cupom e os itens.") @Valid CupomDTOs.ValidarRequest request,
            @jakarta.ws.rs.core.Context jakarta.ws.rs.core.SecurityContext context) {
        return cupons.validar(request, context);
    }

    private static List<Long> ids(String valor) {
        if (valor == null || valor.isBlank()) return List.of();
        String[] partes = valor.split(",");
        if (partes.length > VitrineService.MAX_IDS)
            throw ValidationException.of("ids", "Informe no máximo " + VitrineService.MAX_IDS + " produtos.");
        List<Long> ids = new ArrayList<>();
        for (String parte : partes) {
            try {
                long id = Long.parseLong(parte.strip());
                if (id <= 0) throw new NumberFormatException();
                if (!ids.contains(id)) ids.add(id);
            } catch (NumberFormatException e) {
                throw ValidationException.of("ids", "Use números de produto separados por vírgula.");
            }
        }
        return ids;
    }
}
