package br.unitins.tp2.service;
import java.util.List;
import java.util.Locale;
import br.unitins.tp2.dto.*;
import br.unitins.tp2.model.*;
import br.unitins.tp2.repository.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;
import br.unitins.tp2.exception.ValidationException;
@ApplicationScoped
public class FornecedorServiceImpl implements FornecedorService {
    @Inject FornecedorRepository fornecedores;
    @Inject MunicipioRepository municipios;
    @Inject EstadoRepository estados;
    @Inject CepService ceps;
    @Override
    @Transactional
    public Fornecedor create(FornecedorRequestDTO dto) {
        return salvar(null, dto);
    }
    @Override
    @Transactional
    public void update(long id, FornecedorRequestDTO dto) {
        salvar(id, dto);
    }
    @Override
    @Transactional
    public void delete(long id) {
        // Fornecedor nao e apagado: inativar preserva os vinculos com produtos e o historico.
        // Reativacao pela edicao (campo ativo).
        findById(id).ativo = false;
    }
    @Override
    @Transactional
    public void reativar(long id) {
        findById(id).ativo = true;
    }

    /** Colunas ordenáveis (lista branca): o valor do parâmetro nunca entra no JPQL. */
    private static final java.util.Map<String, String> ORDENACAO = java.util.Map.of(
            "nome", "lower(f.nome)",
            "cnpj", "f.cnpj",
            "municipio", "lower(m.nome)",
            "uf", "e.sigla",
            "situacao", "f.ativo",
            "produtos", "(select count(p) from Produto p join p.fornecedores pf where pf = f)");

    @Override
    @Transactional
    public PageResponse<FornecedorResponseDTO> buscar(FornecedorFiltro filtro, int page, int pageSize) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        String q = filtro.q() == null ? "" : filtro.q().trim();
        if (!q.isEmpty()) {
            String documento = q.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
            where.append(" and (lower(f.nome) like :nome");
            params.put("nome", filtro(q));
            if (!documento.isEmpty()) {
                where.append(" or f.cnpj like :cnpj");
                params.put("cnpj", "%" + documento + "%");
            }
            where.append(")");
        }
        if (filtro.uf() != null && !filtro.uf().isBlank()) {
            where.append(" and upper(e.sigla) = :uf");
            params.put("uf", filtro.uf().trim().toUpperCase(Locale.ROOT));
        }
        if (filtro.municipio() != null && !filtro.municipio().isBlank()) {
            where.append(" and lower(m.nome) like :municipio");
            params.put("municipio", filtro(filtro.municipio()));
        }
        if ("ativos".equals(filtro.situacao()) || "inativos".equals(filtro.situacao())) {
            where.append(" and f.ativo = :ativo");
            params.put("ativo", "ativos".equals(filtro.situacao()));
        }
        String origem = "from Fornecedor f join f.municipio m join m.estado e" + where;
        String coluna = ORDENACAO.getOrDefault(filtro.sort() == null ? "nome" : filtro.sort(), ORDENACAO.get("nome"));
        String direcao = "desc".equals(filtro.dir()) ? "desc" : "asc";
        List<Fornecedor> itens = fornecedores.find("select f " + origem + " order by " + coluna + " " + direcao + ", f.id", params)
                .page(page, pageSize).list();
        var contagem = fornecedores.getEntityManager().createQuery("select count(f) " + origem, Long.class);
        params.forEach(contagem::setParameter);
        long total = contagem.getSingleResult();

        java.util.Map<Long, Long> produtos = new java.util.HashMap<>();
        if (!itens.isEmpty()) {
            fornecedores.getEntityManager().createQuery(
                    "select pf.id, count(p) from Produto p join p.fornecedores pf where pf.id in :ids group by pf.id", Object[].class)
                    .setParameter("ids", itens.stream().map(Fornecedor::getId).toList())
                    .getResultList().forEach(r -> produtos.put((Long) r[0], (Long) r[1]));
        }
        return PageResponse.of(itens, page, pageSize, total,
                f -> br.unitins.tp2.mapper.FornecedorResponseMapper.toResponse(f, produtos.getOrDefault(f.getId(), 0L)));
    }

    @Override
    public Fornecedor findById(long id) {
        return fornecedores.findByIdOptional(id).orElseThrow(NotFoundException::new);
    }
    @Override
    public Fornecedor findByCnpj(String cnpj) {
        return fornecedores.find("cnpj", cnpj).firstResultOptional().orElseThrow(NotFoundException::new);
    }
    @Override
    public List<Fornecedor> findAll(int page, int pageSize) {
        return fornecedores.find("order by nome, id").page(page, pageSize).list();
    }
    @Override
    public List<Fornecedor> findByNome(String nome, int page, int pageSize) {
        return fornecedores.find("lower(nome) like ?1 order by nome, id", filtro(nome))
                .page(page, pageSize).list();
    }
    @Override
    public long count() { return fornecedores.count(); }
    @Override
    public long count(String nome) { return fornecedores.count("lower(nome) like ?1", filtro(nome)); }
    private String filtro(String nome) {
        return "%" + nome.trim().toLowerCase(Locale.ROOT) + "%";
    }
    private Fornecedor salvar(Long id, FornecedorRequestDTO dto) {
        Fornecedor fornecedor = id == null ? new Fornecedor() : fornecedores.findByIdOptional(id).orElseThrow(NotFoundException::new);
        if (dto.cnpj() != null) {
            Fornecedor existente = fornecedores.find("cnpj", dto.cnpj()).firstResult();
            if (existente != null && !existente.getId().equals(id)) {
                throw ValidationException.of("cnpj", "Ja existe um fornecedor com este CNPJ.");
            }
        }
        if (dto.telefones() != null && dto.telefones().stream().distinct().count() != dto.telefones().size()) {
            throw ValidationException.of("telefones", "Nao repita o mesmo telefone.");
        }
        // A cidade e o estado sao confirmados pelo servidor, nunca aceitos do formulario.
        CepDTO cep = ceps.consultar(dto.cep());
        Estado estado = estados.find("sigla", cep.uf()).firstResult();
        if (estado == null) {
            estado = new Estado(); estado.sigla = cep.uf(); estado.nome = cep.estado(); estados.persist(estado);
        }
        Municipio municipio = municipios.find("codigoIbge", cep.codigoIbge()).firstResult();
        if (municipio == null) {
            municipio = new Municipio(); municipio.codigoIbge = cep.codigoIbge();
            municipio.nome = cep.municipio(); municipio.estado = estado; municipios.persist(municipio);
        }
        fornecedor.nome = dto.nome().trim(); fornecedor.email = dto.email().trim();
        fornecedor.cnpj = dto.cnpj();
        if (dto.ativo() != null) fornecedor.ativo = dto.ativo();
        fornecedor.telefones.clear();
        fornecedor.telefones.addAll(dto.telefones() == null ? List.of(dto.telefone()) : dto.telefones());
        fornecedor.telefone = fornecedor.telefones.getFirst(); fornecedor.cep = dto.cep();
        fornecedor.logradouro = dto.logradouro().trim(); fornecedor.bairro = dto.bairro().trim();
        fornecedor.numero = dto.numero().trim(); fornecedor.complemento = dto.complemento() == null ? "" : dto.complemento().trim();
        fornecedor.municipio = municipio;
        if (id == null) fornecedores.persist(fornecedor);
        return fornecedor;
    }
}
