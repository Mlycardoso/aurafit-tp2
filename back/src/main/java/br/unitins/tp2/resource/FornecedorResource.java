package br.unitins.tp2.resource;
import br.unitins.tp2.dto.*;
import br.unitins.tp2.mapper.FornecedorResponseMapper;
import br.unitins.tp2.service.*;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
@Path("fornecedores")
@jakarta.annotation.security.RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class FornecedorResource {
    @Inject FornecedorService service;
    @Inject CepService ceps;
    @GET
    public PageResponse<FornecedorResponseDTO> buscarTodos(
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("10")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize,
            @QueryParam("q") @jakarta.validation.constraints.Size(max = 120, message = "A busca deve ter no máximo 120 caracteres.") String q,
            @QueryParam("uf") @Pattern(regexp = "[A-Za-z]{2}", message = "Informe a UF com 2 letras.") String uf,
            @QueryParam("municipio") @jakarta.validation.constraints.Size(max = 120, message = "O município deve ter no máximo 120 caracteres.") String municipio,
            @QueryParam("situacao") @DefaultValue("todos")
            @Pattern(regexp = br.unitins.tp2.dto.FornecedorFiltro.SITUACOES, message = "Situação inválida. Use todos, ativos ou inativos.") String situacao,
            @QueryParam("sort") @DefaultValue("nome")
            @Pattern(regexp = br.unitins.tp2.dto.FornecedorFiltro.ORDENS, message = "Ordenação inválida.") String sort,
            @QueryParam("dir") @DefaultValue("asc")
            @Pattern(regexp = br.unitins.tp2.dto.FornecedorFiltro.DIRECOES, message = "Direção inválida. Use asc ou desc.") String dir) {
        return service.buscar(new br.unitins.tp2.dto.FornecedorFiltro(q, uf, municipio, situacao, sort, dir), page, pageSize);
    }
    @GET @Path("/nome/{nome}")
    public PageResponse<FornecedorResponseDTO> buscarPorNome(@PathParam("nome") String nome,
            @QueryParam("page") @DefaultValue("0") @Min(value = 0, message = Paginacao.PAGINA) int page,
            @QueryParam("pageSize") @DefaultValue("10")
            @Min(value = 1, message = Paginacao.TAMANHO) @Max(value = 100, message = Paginacao.TAMANHO) int pageSize) {
        return PageResponse.of(service.findByNome(nome, page, pageSize), page, pageSize, service.count(nome),
                FornecedorResponseMapper::toResponse);
    }
    @GET @Path("cep/{cep}") @jakarta.annotation.security.PermitAll
    public CepDTO consultar(@PathParam("cep") String cep) { return ceps.consultar(cep); }
    @GET @Path("cnpj/{cnpj}")
    public FornecedorResponseDTO buscarPorCnpj(@PathParam("cnpj") @Pattern(regexp="[A-Z0-9]{12}[0-9]{2}") String cnpj) {
        return FornecedorResponseMapper.toResponse(service.findByCnpj(cnpj));
    }
    @GET @Path("{id}")
    public FornecedorResponseDTO buscarPorId(@PathParam("id") long id) {
        return FornecedorResponseMapper.toResponse(service.findById(id));
    }
    @POST
    public FornecedorResponseDTO incluir(@Valid FornecedorRequestDTO dto) {
        return FornecedorResponseMapper.toResponse(service.create(dto));
    }
    @PUT @Path("{id}")
    public void alterar(@PathParam("id") long id, @Valid FornecedorRequestDTO dto) { service.update(id, dto); }
    @jakarta.ws.rs.PATCH @Path("{id}/inativar")
    public void inativar(@PathParam("id") long id) {
        service.delete(id);
    }
    @jakarta.ws.rs.PATCH @Path("{id}/reativar")
    public void reativar(@PathParam("id") long id) {
        service.reativar(id);
    }
    // Compatibilidade: DELETE tambem apenas inativa, preservando vinculos e historico.
    @DELETE @Path("{id}")
    public void apagar(@PathParam("id") long id) {
        service.delete(id);
    }
}
