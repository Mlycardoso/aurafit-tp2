package br.unitins.tp2.resource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.service.VitrineService;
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
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = "A página deve ser 0 ou maior.") int page,
            @QueryParam("pageSize") @DefaultValue("12")
            @Min(value = 1, message = "O tamanho da página deve ser de 1 a 100.")
            @Max(value = 100, message = "O tamanho da página deve ser de 1 a 100.") int pageSize) {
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
    public VitrineDTOs.Filtros filtros() {
        return service.filtros();
    }

    @POST
    @Path("/carrinho/validar")
    public VitrineDTOs.CarrinhoValidado validarCarrinho(
            @NotNull(message = "Informe os itens do carrinho.") @Valid VitrineDTOs.CarrinhoRequest request) {
        return service.validarCarrinho(request);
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
