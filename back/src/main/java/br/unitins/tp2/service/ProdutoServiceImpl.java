package br.unitins.tp2.service;

import java.time.LocalDateTime;
import java.util.List;

import br.unitins.tp2.dto.NutricaoDTO;
import br.unitins.tp2.dto.ProdutoDTO;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Categoria;
import br.unitins.tp2.model.FonteNutricao;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.ProdutoNutricao;
import br.unitins.tp2.repository.CategoriaRepository;
import br.unitins.tp2.repository.ProdutoNutricaoRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
public class ProdutoServiceImpl implements ProdutoService {

    @Inject
    ProdutoRepository repository;

    @Inject
    br.unitins.tp2.repository.FornecedorRepository fornecedorRepository;

    @Inject
    CategoriaRepository categoriaRepository;

    @Inject
    br.unitins.tp2.repository.MarcaRepository marcaRepository;

    @Inject
    ProdutoNutricaoRepository nutricaoRepository;

    /** Tolerancia para o relogio de quem importou; datas alem disso sao recusadas. */
    private static final java.time.Duration TOLERANCIA_RELOGIO = java.time.Duration.ofMinutes(5);

    @Override
    @Transactional
    public Produto create(ProdutoDTO dto) {
        validate(dto, null);
        Produto produto = new Produto();
        copy(dto, produto);
        repository.persist(produto);
        salvarNutricao(produto, dto.nutricao());
        return produto;
    }

    @Override
    @Transactional
    public Produto update(long id, ProdutoDTO dto) {
        validate(dto, id);
        Produto produto = findById(id);
        copy(dto, produto);
        salvarNutricao(produto, dto.nutricao());
        return produto;
    }

    @Override
    public ProdutoNutricao nutricao(long produtoId) {
        return nutricaoRepository.findById(produtoId);
    }

    @Override
    @Transactional
    public void removerNutricao(long produtoId) {
        findById(produtoId);
        nutricaoRepository.deleteById(produtoId);
    }

    @Override
    @Transactional
    public void delete(long id) {
        findById(id).setAtivo(false);
    }

    @Override
    public Produto findById(long id) {
        return repository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException("Produto nao encontrado."));
    }

    @Override
    public List<Produto> findAll(String nome, Boolean ativo, int page, int pageSize) {
        return repository.buscar(nome, ativo).page(page, pageSize).list();
    }

    @Override
    public long count(String nome, Boolean ativo) {
        return repository.buscar(nome, ativo).count();
    }

    private void validate(ProdutoDTO dto, Long id) {
        if (dto.sku() != null) {
            Produto existente = repository.find("upper(sku)", dto.sku().toUpperCase(java.util.Locale.ROOT)).firstResult();
            if (existente != null && !existente.getId().equals(id))
                throw ValidationException.of("sku", "Ja existe um produto com este codigo.");
        }
        if (repository.findByNomeExceptId(dto.nome().trim(), id) != null) {
            throw ValidationException.of("nome", "Ja existe um produto cadastrado com esse nome.");
        }
        String gtin = normalize(dto.gtin());
        if (gtin != null) {
            if (!Gtin.valido(gtin))
                throw ValidationException.of("gtin", "GTIN inválido: o dígito verificador não confere.");
            Produto existente = repository.find("gtin", gtin).firstResult();
            if (existente != null && !existente.getId().equals(id))
                throw ValidationException.of("gtin", "Já existe um produto com este GTIN.");
        }
        if (dto.nutricao() != null) validarNutricao(dto.nutricao());
    }

    /** Regras fisicas (as mesmas dos CHECKs da V5). As de sanidade sao so avisos na tela do admin. */
    private static void validarNutricao(NutricaoDTO n) {
        if (n.proteinasG().compareTo(n.porcaoG()) > 0)
            throw ValidationException.of("proteinasG", "A proteína não pode ser maior que a porção.");
        if (n.fonte() == FonteNutricao.OPEN_FOOD_FACTS) {
            if (n.importadoEm() == null)
                throw ValidationException.of("importadoEm", "Informe a data da importação do Open Food Facts.");
            if (n.importadoEm().isAfter(LocalDateTime.now().plus(TOLERANCIA_RELOGIO)))
                throw ValidationException.of("importadoEm", "A data da importação não pode estar no futuro.");
        }
    }

    private void salvarNutricao(Produto produto, NutricaoDTO dto) {
        if (dto == null) return;
        ProdutoNutricao n = nutricaoRepository.findById(produto.getId());
        boolean nova = n == null;
        if (nova) {
            n = new ProdutoNutricao();
            n.setProduto(produto);
        }
        n.setPorcaoG(dto.porcaoG());
        n.setMedidaCaseira(normalize(dto.medidaCaseira()));
        n.setValorEnergeticoKcal(dto.valorEnergeticoKcal());
        n.setCarboidratosG(dto.carboidratosG());
        n.setAcucaresTotaisG(dto.acucaresTotaisG());
        n.setAcucaresAdicionadosG(dto.acucaresAdicionadosG());
        n.setProteinasG(dto.proteinasG());
        n.setGordurasTotaisG(dto.gordurasTotaisG());
        n.setGordurasSaturadasG(dto.gordurasSaturadasG());
        n.setGordurasTransG(dto.gordurasTransG());
        n.setFibraAlimentarG(dto.fibraAlimentarG());
        n.setSodioMg(dto.sodioMg());
        n.setFonte(dto.fonte());
        n.setImportadoEm(dto.fonte() == FonteNutricao.OPEN_FOOD_FACTS ? dto.importadoEm() : null);
        if (nova) nutricaoRepository.persist(n);
    }

    private void copy(ProdutoDTO dto, Produto produto) {
        if (dto.idsFornecedores() != null) {
            if (dto.idsFornecedores().stream().distinct().count() != dto.idsFornecedores().size()) {
                throw ValidationException.of("idsFornecedores", "Nao repita o mesmo fornecedor.");
            }
            var fornecedores = dto.idsFornecedores().stream().map(id ->
                    fornecedorRepository.findByIdOptional(id).orElseThrow(() ->
                            ValidationException.of("idsFornecedores", "Fornecedor nao encontrado."))).toList();
            produto.getFornecedores().clear();
            produto.getFornecedores().addAll(fornecedores);
        }
        if (dto.sku() != null) produto.setSku(dto.sku().toUpperCase(java.util.Locale.ROOT));
        if (produto.getSku() == null) produto.setSku("AF-" + java.util.UUID.randomUUID().toString().replace("-", "").toUpperCase(java.util.Locale.ROOT));
        produto.setSabor(normalize(dto.sabor()));
        produto.setPesoGramas(dto.pesoGramas());
        produto.setGtin(normalize(dto.gtin()));
        produto.setZeroLactose(dto.zeroLactose());
        produto.setVegano(dto.vegano());
        produto.setSemAcucar(dto.semAcucar());
        produto.setIngredientes(normalize(dto.ingredientes()));
        if (dto.alergenos() != null) {
            var novos = dto.alergenos().stream()
                    .map(a -> new br.unitins.tp2.model.AlergenoProduto(a.alergeno(), a.tipo())).toList();
            if (novos.stream().map(br.unitins.tp2.model.AlergenoProduto::getAlergeno).distinct().count() != novos.size()) {
                throw ValidationException.of("alergenos", "Não repita o mesmo alergênico.");
            }
            produto.getAlergenos().clear();
            produto.getAlergenos().addAll(novos);
        }
        produto.setNome(dto.nome().trim());
        produto.setDescricao(normalize(dto.descricao()));
        produto.setPreco(dto.preco());
        produto.setEstoque(dto.estoque());
        produto.setAtivo(dto.ativo());
        Categoria categoriaAnterior = produto.getCategoria();
        var marcaAnterior = produto.getMarca();
        Categoria categoria = findCategoria(dto.idCategoria());
        if (!Boolean.TRUE.equals(categoria.getAtivo()) && !mesmoId(produto.getCategoria(), categoria.getId())) {
            throw ValidationException.of("idCategoria", "Esta categoria está inativa. Escolha uma categoria ativa.");
        }
        produto.setCategoria(categoria);
        if (dto.idMarca() == null) {
            produto.setMarca(null);
        } else {
            var marca = marcaRepository.findById(dto.idMarca());
            if (marca == null) {
                throw ValidationException.of("idMarca", "Marca nao encontrada.");
            }
            if (!Boolean.TRUE.equals(marca.getAtivo()) && !mesmoId(produto.getMarca(), marca.getId())) {
                throw ValidationException.of("idMarca", "Esta marca está inativa. Escolha uma marca ativa.");
            }
            boolean vinculada = marca.getCategorias().stream().anyMatch(c -> c.getId().equals(categoria.getId()));
            boolean semMudanca = mesmoId(marcaAnterior, marca.getId()) && mesmoId(categoriaAnterior, categoria.getId());
            if (!vinculada && !semMudanca) {
                throw ValidationException.of("idMarca", "A marca \"" + marca.getNome() + "\" não está vinculada à categoria \""
                        + categoria.getNome() + "\". Vincule a categoria na tela da marca.");
            }
            produto.setMarca(marca);
        }
    }

    private static boolean mesmoId(br.unitins.tp2.model.DefaultEntity atual, Long id) {
        return atual != null && id.equals(atual.getId());
    }

    private Categoria findCategoria(Long idCategoria) {
        Categoria categoria = categoriaRepository.findById(idCategoria);
        if (categoria == null) {
            throw ValidationException.of("idCategoria", "Categoria nao encontrada.");
        }
        return categoria;
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
