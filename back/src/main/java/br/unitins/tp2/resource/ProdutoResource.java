package br.unitins.tp2.resource;

import java.util.List;

import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.ProdutoDTO;
import br.unitins.tp2.dto.ProdutoResponseDTO;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.service.ProdutoService;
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

@Path("produtos")
@jakarta.annotation.security.RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ProdutoResource {

    @Inject
    ProdutoService service;

    // Cadastro completo (estoque e fornecedores): somente ADMIN. A loja usa /vitrine.
    @GET
    public PageResponse<ProdutoResponseDTO> findAll(
            @QueryParam("situacao") String situacao,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("5")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return listar(null, situacao, page, pageSize);
    }

    @GET
    @Path("/nome/{nome}")
    public PageResponse<ProdutoResponseDTO> findByNome(
            @PathParam("nome") String nome,
            @QueryParam("situacao") String situacao,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("5")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return listar(nome, situacao, page, pageSize);
    }

    private PageResponse<ProdutoResponseDTO> listar(String nome, String situacao, int page, int pageSize) {
        Boolean ativo = ativo(situacao);
        List<Produto> produtos = service.findAll(nome, ativo, page, pageSize);
        return PageResponse.of(produtos, page, pageSize, service.count(nome, ativo), ProdutoResponseDTO::valueOf);
    }

    /** situacao: ativos, inativos ou todos (padrao). */
    private static Boolean ativo(String situacao) {
        if (situacao == null || situacao.isBlank() || situacao.equalsIgnoreCase("todos")) return null;
        if (situacao.equalsIgnoreCase("ativos")) return Boolean.TRUE;
        if (situacao.equalsIgnoreCase("inativos")) return Boolean.FALSE;
        throw br.unitins.tp2.exception.ValidationException.of("situacao", "Use ativos, inativos ou todos.");
    }

    @GET
    @Path("/{id}")
    public ProdutoResponseDTO findById(@PathParam("id") long id) {
        return comNutricao(service.findById(id));
    }

    private ProdutoResponseDTO comNutricao(Produto produto) {
        return ProdutoResponseDTO.valueOf(produto, service.nutricao(produto.getId()));
    }

    /** Remove a tabela nutricional do produto (enviar nutricao null no PUT apenas a preserva). */
    @DELETE
    @Path("/{id}/nutricao")
    public Response removerNutricao(@PathParam("id") long id) {
        service.removerNutricao(id);
        return Response.noContent().build();
    }

    @POST
    public Response create(@Valid ProdutoDTO dto) {
        ProdutoResponseDTO response = comNutricao(service.create(dto));
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path("/{id}")
    @jakarta.transaction.Transactional
    public ProdutoResponseDTO update(@PathParam("id") long id, @Valid ProdutoDTO dto) {
        return comNutricao(service.update(id, dto));
    }

    @jakarta.ws.rs.PATCH
    @Path("/{id}/inativar")
    public Response inativar(@PathParam("id") long id) {
        service.delete(id);
        return Response.noContent().build();
    }

    // Compatibilidade: DELETE também apenas inativa, preservando o histórico.
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") long id) {
        service.delete(id);
        return Response.noContent().build();
    }
}
