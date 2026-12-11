package br.unitins.tp2.resource;

import java.util.List;

import br.unitins.tp2.dto.MarcaDTO;
import br.unitins.tp2.dto.MarcaResponseDTO;
import br.unitins.tp2.service.MarcaService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("marcas")
@jakarta.annotation.security.RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class MarcaResource {

    @Inject
    MarcaService service;

    @GET
    @jakarta.annotation.security.PermitAll
    public List<MarcaResponseDTO> findAll(
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("100")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return service.findAll(page, pageSize).stream().map(MarcaResponseDTO::valueOf).toList();
    }

    @GET
    @jakarta.annotation.security.PermitAll
    @Path("/nome/{nome}")
    public List<MarcaResponseDTO> findByNome(
            @PathParam("nome") String nome,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("100")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return service.findByNome(nome, page, pageSize).stream().map(MarcaResponseDTO::valueOf).toList();
    }

    // Todas as marcas, inclusive inativas, para o cadastro de produto (somente ADMIN).
    @GET
    @Path("/opcoes")
    public List<MarcaResponseDTO> opcoes() {
        return service.opcoes().stream().map(MarcaResponseDTO::valueOf).toList();
    }

    // Aviso antes de inativar: quantos produtos deixariam de aparecer na loja (somente ADMIN).
    @GET
    @Path("/{id}/produtos-a-venda")
    public java.util.Map<String, Long> produtosAVenda(@PathParam("id") long id) {
        return java.util.Map.of("quantidade", service.produtosAVenda(id));
    }

    @GET
    @jakarta.annotation.security.PermitAll
    @Path("/count")
    public long count() {
        return service.count();
    }

    @GET
    @jakarta.annotation.security.PermitAll
    @Path("/{id}")
    public MarcaResponseDTO findById(@PathParam("id") long id) {
        return MarcaResponseDTO.valueOf(service.findById(id));
    }

    @POST
    public Response create(@Valid MarcaDTO dto) {
        MarcaResponseDTO response = MarcaResponseDTO.valueOf(service.create(dto));
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path("/{id}")
    public MarcaResponseDTO update(@PathParam("id") long id, @Valid MarcaDTO dto) {
        return MarcaResponseDTO.valueOf(service.update(id, dto));
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") long id) {
        service.delete(id);
        return Response.noContent().build();
    }
}
