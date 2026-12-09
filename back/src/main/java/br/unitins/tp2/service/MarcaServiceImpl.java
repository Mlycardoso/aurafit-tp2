package br.unitins.tp2.service;

import java.util.List;

import br.unitins.tp2.dto.MarcaDTO;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Marca;
import br.unitins.tp2.repository.MarcaRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
public class MarcaServiceImpl implements MarcaService {

    @Inject
    MarcaRepository repository;

    @Inject
    br.unitins.tp2.repository.ProdutoRepository produtoRepository;

    @Inject
    br.unitins.tp2.repository.CategoriaRepository categoriaRepository;

    @Override
    @Transactional
    public Marca create(MarcaDTO dto) {
        validate(dto, null);
        Marca marca = new Marca();
        copy(dto, marca);
        repository.persist(marca);
        return marca;
    }

    @Override
    @Transactional
    public Marca update(long id, MarcaDTO dto) {
        validate(dto, id);
        Marca marca = findById(id);
        copy(dto, marca);
        return marca;
    }

    @Override
    @Transactional
    public void delete(long id) {
        if (produtoRepository.count("marca.id", id) > 0) {
            throw ValidationException.of("id", "A marca possui produtos vinculados.");
        }
        Marca marca = findById(id);
        marca.getCategorias().clear();
        repository.delete(marca);
    }

    @Override
    public Marca findById(long id) {
        return repository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException("Marca nao encontrada."));
    }

    @Override
    public List<Marca> opcoes() {
        return repository.findAll().list();
    }

    @Override
    public List<Marca> findAll(int page, int pageSize) {
        return repository.findAll().page(page, pageSize).list();
    }

    @Override
    public List<Marca> findByNome(String nome, int page, int pageSize) {
        return repository.searchByNome(nome).page(page, pageSize).list();
    }

    @Override
    public long count() {
        return repository.count();
    }

    @Override
    public long count(String nome) {
        return repository.searchByNome(nome).count();
    }

    @Override
    public long produtosAVenda(long id) {
        findById(id);
        return produtoRepository.contarAVendaNaMarca(id);
    }

    private void vincularCategorias(Marca marca, java.util.List<Long> ids) {
        if (ids.stream().distinct().count() != ids.size()) {
            throw ValidationException.of("idsCategorias", "Não repita a mesma categoria.");
        }
        var novas = ids.stream().map(idCategoria -> categoriaRepository.findByIdOptional(idCategoria)
                .orElseThrow(() -> ValidationException.of("idsCategorias", "Categoria não encontrada."))).toList();
        if (marca.getId() != null) {
            for (var atual : marca.getCategorias()) {
                boolean removida = novas.stream().noneMatch(c -> c.getId().equals(atual.getId()));
                if (removida && produtoRepository.count("marca.id = ?1 and categoria.id = ?2", marca.getId(), atual.getId()) > 0) {
                    throw ValidationException.of("idsCategorias", "A categoria \"" + atual.getNome()
                            + "\" tem produtos desta marca. Troque a marca ou a categoria desses produtos antes de remover o vínculo.");
                }
            }
        }
        marca.getCategorias().clear();
        marca.getCategorias().addAll(novas);
    }

    private void validate(MarcaDTO dto, Long id) {
        if (repository.findByNomeExceptId(dto.nome().trim(), id) != null) {
            throw ValidationException.of("nome", "Ja existe uma marca cadastrada com esse nome.");
        }
    }

    private void copy(MarcaDTO dto, Marca marca) {
        marca.setNome(dto.nome().trim());
        marca.setDescricao(normalize(dto.descricao()));
        marca.setAtivo(dto.ativo());
        if (dto.idsCategorias() != null) vincularCategorias(marca, dto.idsCategorias());
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
