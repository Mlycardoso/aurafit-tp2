package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import br.unitins.tp2.dto.AlergenoDTO;
import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.dto.VitrineDTOs.Disponibilidade;
import br.unitins.tp2.dto.VitrineDTOs.ProdutoVitrine;
import br.unitins.tp2.dto.VitrineDTOs.Referencia;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.ProdutoNutricao;
import br.unitins.tp2.repository.ProdutoNutricaoRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

/** Consultas publicas da loja. Toda regra de "produto a venda" vem de {@link Produto#estaAVenda()}. */
@ApplicationScoped
public class VitrineService {

    /** Busca sem diferenciar acentos: o texto pesquisado tambem e normalizado em Java. */
    private static final String ACENTOS = "áàâãäéèêëíìîïóòôõöúùûüçñ";
    private static final String SEM_ACENTOS = "aaaaaeeeeiiiiooooouuuucn";
    public static final int MAX_IDS = 100;

    public enum Ordem {
        NOME("nome", "p.nome"),
        MENOR_PRECO("menor-preco", "p.preco asc, p.nome"),
        MAIOR_PRECO("maior-preco", "p.preco desc, p.nome"),
        /** Menor preco por grama de proteina (preco x porcao / (peso x proteinas da porcao)); sem tabela vai para o fim. */
        CUSTO_BENEFICIO("custo-beneficio",
                "(p.preco * n.porcaoG) / (p.pesoGramas * nullif(n.proteinasG, 0)) asc nulls last, p.nome");

        final String parametro;
        final String jpql;

        Ordem(String parametro, String jpql) { this.parametro = parametro; this.jpql = jpql; }

        public static Ordem of(String valor) {
            if (valor == null || valor.isBlank()) return NOME;
            for (Ordem ordem : values()) if (ordem.parametro.equalsIgnoreCase(valor.strip())) return ordem;
            throw ValidationException.of("ordenar", "Use nome, menor-preco, maior-preco ou custo-beneficio.");
        }
    }

    /** Filtros da vitrine; campos nulos ou vazios sao ignorados. */
    public record Consulta(String q, Long categoria, Long marca, String sabor, Integer peso, BigDecimal precoMax,
            Ordem ordem, List<Long> ids) {}

    @Inject ProdutoRepository produtos;
    @Inject ProdutoNutricaoRepository nutricoes;
    @Inject EntityManager entityManager;

    @ConfigProperty(name = "aurafit.loja.ultimas-unidades", defaultValue = "5")
    int ultimasUnidades;

    @ConfigProperty(name = "aurafit.loja.limite-por-item", defaultValue = "10")
    int limitePorItem;

    @Transactional
    public PageResponse<ProdutoVitrine> listar(Consulta consulta, int page, int pageSize) {
        Map<String, Object> params = new HashMap<>();
        StringBuilder where = new StringBuilder();
        if (consulta.ids() != null && !consulta.ids().isEmpty()) {
            // Favoritos: devolve os produtos pedidos mesmo fora de venda, marcados com vendavel=false.
            where.append("p.id in :ids");
            params.put("ids", consulta.ids());
        } else {
            where.append(ProdutoRepository.CONDICAO_A_VENDA);
        }
        String termo = normalizar(consulta.q());
        if (termo != null) {
            where.append(" and (").append(semAcento("p.nome")).append(" like :q escape '\\'")
                    .append(" or ").append(semAcento("c.nome")).append(" like :q escape '\\'")
                    .append(" or ").append(semAcento("coalesce(m.nome, '')")).append(" like :q escape '\\')");
            params.put("q", "%" + escaparLike(termo) + "%");
            params.put("de", ACENTOS);
            params.put("para", SEM_ACENTOS);
        }
        if (consulta.categoria() != null) { where.append(" and c.id = :categoria"); params.put("categoria", consulta.categoria()); }
        if (consulta.marca() != null) { where.append(" and m.id = :marca"); params.put("marca", consulta.marca()); }
        if (consulta.sabor() != null && !consulta.sabor().isBlank()) {
            where.append(" and lower(p.sabor) = :sabor");
            params.put("sabor", consulta.sabor().strip().toLowerCase(Locale.ROOT));
        }
        if (consulta.peso() != null) { where.append(" and p.pesoGramas = :peso"); params.put("peso", consulta.peso()); }
        if (consulta.precoMax() != null) { where.append(" and p.preco <= :precoMax"); params.put("precoMax", consulta.precoMax()); }

        String origem = ProdutoRepository.ORIGEM_A_VENDA + " where " + where;
        Ordem ordem = consulta.ordem() == null ? Ordem.NOME : consulta.ordem();
        // Esgotados no fim da lista, depois a ordem escolhida.
        String ordenacao = " order by case when p.estoque > 0 then 0 else 1 end, " + ordem.jpql + ", p.id";
        // A tabela nutricional (1:1) so entra no join quando a ordem depende dela; a contagem nao muda.
        String origemOrdenada = ordem == Ordem.CUSTO_BENEFICIO
                ? ProdutoRepository.ORIGEM_A_VENDA + " left join ProdutoNutricao n on n.produto = p where " + where
                : origem;
        List<Produto> itens = produtos.find("select p " + origemOrdenada + ordenacao, params).page(page, pageSize).list();
        var contagem = entityManager.createQuery("select count(p) " + origem, Long.class);
        params.forEach(contagem::setParameter);
        long total = contagem.getSingleResult();
        // Tabela nutricional da pagina numa consulta so, para o card mostrar o preco por grama de proteina.
        Map<Long, ProdutoNutricao> tabelas = new HashMap<>();
        if (!itens.isEmpty())
            nutricoes.list("produtoId in ?1", itens.stream().map(Produto::getId).toList())
                    .forEach(n -> tabelas.put(n.getProdutoId(), n));
        Map<Long, Object[]> resumos = resumos(itens.stream().map(Produto::getId).toList());
        return PageResponse.of(itens, page, pageSize, total, p -> paraVitrine(p, tabelas.get(p.getId()), false, resumos.get(p.getId())));
    }

    @Transactional
    public ProdutoVitrine detalhar(long id) {
        Produto produto = produtos.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException("Produto não encontrado."));
        return paraVitrine(produto, nutricoes.findById(produto.getId()), true, resumos(List.of(id)).get(id));
    }

    @Transactional
    public VitrineDTOs.Filtros filtros() {
        return filtros(null);
    }

    /** Com {@code categoria}, o filtro de marcas traz so as marcas com produtos a venda daquele tipo. */
    @Transactional
    public VitrineDTOs.Filtros filtros(Long categoria) {
        String origem = ProdutoRepository.ORIGEM_A_VENDA + " where " + ProdutoRepository.CONDICAO_A_VENDA;
        List<Referencia> categorias = entityManager.createQuery(
                "select distinct c.id, c.nome " + origem + " order by c.nome", Object[].class).getResultList()
                .stream().map(r -> new Referencia((Long) r[0], (String) r[1])).toList();
        var consultaMarcas = entityManager.createQuery("select distinct m.id, m.nome " + origem + " and m is not null"
                + (categoria == null ? "" : " and c.id = :categoria") + " order by m.nome", Object[].class);
        if (categoria != null) consultaMarcas.setParameter("categoria", categoria);
        List<Referencia> marcas = consultaMarcas.getResultList()
                .stream().map(r -> new Referencia((Long) r[0], (String) r[1])).toList();
        List<String> sabores = entityManager.createQuery(
                "select distinct p.sabor " + origem + " and p.sabor is not null order by p.sabor", String.class).getResultList();
        List<Integer> pesos = entityManager.createQuery(
                "select distinct p.pesoGramas " + origem + " and p.pesoGramas is not null order by p.pesoGramas", Integer.class).getResultList();
        Object[] faixa = entityManager.createQuery("select min(p.preco), max(p.preco) " + origem, Object[].class).getSingleResult();
        return new VitrineDTOs.Filtros(categorias, marcas, sabores, pesos, (BigDecimal) faixa[0], (BigDecimal) faixa[1]);
    }

    @Transactional
    public VitrineDTOs.CarrinhoValidado validarCarrinho(VitrineDTOs.CarrinhoRequest request) {
        Set<Long> vistos = new HashSet<>();
        for (VitrineDTOs.ItemCarrinho item : request.itens())
            if (!vistos.add(item.produtoId())) throw ValidationException.of("itens", "Não repita o mesmo produto no carrinho.");

        Map<Long, Produto> encontrados = new LinkedHashMap<>();
        produtos.list("id in ?1", List.copyOf(vistos)).forEach(p -> encontrados.put(p.getId(), p));

        List<VitrineDTOs.ItemValidado> itens = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        boolean valido = true;
        for (VitrineDTOs.ItemCarrinho item : request.itens()) {
            Produto produto = encontrados.get(item.produtoId());
            String mensagem = motivoRecusa(produto, item.quantidade());
            boolean atende = mensagem == null;
            if (atende) subtotal = subtotal.add(produto.getPreco().multiply(BigDecimal.valueOf(item.quantidade())));
            else valido = false;
            itens.add(new VitrineDTOs.ItemValidado(item.produtoId(), item.quantidade(),
                    produto == null ? null : paraVitrine(produto), atende, mensagem));
        }
        return new VitrineDTOs.CarrinhoValidado(itens, valido, subtotal);
    }

    public ProdutoVitrine paraVitrine(Produto produto) {
        return paraVitrine(produto, null, false, null);
    }

    /** {@code detalhe}: inclui ingredientes e alergenos (colecao lazy, lida so no detalhe). */
    private ProdutoVitrine paraVitrine(Produto produto, ProdutoNutricao nutricao, boolean detalhe, Object[] resumo) {
        boolean vendavel = produto.estaAVenda() && produto.temPeso();
        Disponibilidade disponibilidade = disponibilidade(produto, vendavel);
        boolean compravel = disponibilidade == Disponibilidade.DISPONIVEL || disponibilidade == Disponibilidade.ULTIMAS_UNIDADES;
        return new ProdutoVitrine(produto.getId(), produto.getNome(), produto.getDescricao(), produto.getPreco(),
                produto.getSku(), produto.getSabor(), produto.getPesoGramas(), imagemUrl(produto),
                new Referencia(produto.getCategoria().getId(), produto.getCategoria().getNome()),
                produto.getMarca() == null ? null : new Referencia(produto.getMarca().getId(), produto.getMarca().getNome()),
                disponibilidade, vendavel, compravel ? limitePorItem : 0,
                produto.getGtin(), detalhe ? paraVitrine(nutricao, produto.getPesoGramas()) : null,
                produto.getZeroLactose(), produto.getVegano(), produto.getSemAcucar(),
                detalhe ? produto.getIngredientes() : null,
                detalhe ? AlergenoDTO.lista(produto.getAlergenos()) : null,
                resumo == null ? 0d : ((Number) resumo[0]).doubleValue(),
                resumo == null ? 0L : ((Number) resumo[1]).longValue());
    }

    private Map<Long, Object[]> resumos(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return entityManager.createQuery("select a.produto.id, avg(a.nota), count(a) from Avaliacao a where a.produto.id in :ids and a.status=:status group by a.produto.id", Object[].class)
                .setParameter("ids", ids).setParameter("status", br.unitins.tp2.model.StatusAvaliacao.APROVADA)
                .getResultList().stream().collect(java.util.stream.Collectors.toMap(r -> (Long) r[0], r -> new Object[]{r[1], r[2]}));
    }

    static VitrineDTOs.NutricaoVitrine paraVitrine(ProdutoNutricao n, Integer pesoGramas) {
        if (n == null) return null;
        BigDecimal porcao = n.getPorcaoG();
        Integer percentual = n.getProteinasG().multiply(BigDecimal.valueOf(100))
                .divide(porcao, 0, RoundingMode.HALF_UP).intValue();
        Integer doses = pesoGramas == null ? null
                : BigDecimal.valueOf(pesoGramas).divide(porcao, 0, RoundingMode.FLOOR).intValue();
        return new VitrineDTOs.NutricaoVitrine(porcao, n.getMedidaCaseira(), n.getValorEnergeticoKcal(),
                n.getCarboidratosG(), n.getAcucaresTotaisG(), n.getAcucaresAdicionadosG(), n.getProteinasG(),
                n.getGordurasTotaisG(), n.getGordurasSaturadasG(), n.getGordurasTransG(), n.getFibraAlimentarG(),
                n.getSodioMg(), n.getFonte(), n.getProteinasG(), percentual, doses);
    }

    private Disponibilidade disponibilidade(Produto produto, boolean vendavel) {
        if (!vendavel) return Disponibilidade.INDISPONIVEL;
        int estoque = produto.getEstoque() == null ? 0 : produto.getEstoque();
        if (estoque <= 0) return Disponibilidade.ESGOTADO;
        if (estoque <= ultimasUnidades) return Disponibilidade.ULTIMAS_UNIDADES;
        return Disponibilidade.DISPONIVEL;
    }

    private String motivoRecusa(Produto produto, int quantidade) {
        if (produto == null) return "Produto não encontrado.";
        if (!produto.estaAVenda()) return "Produto indisponível no momento.";
        if (!produto.temPeso()) return "Frete indisponível para este produto: peso não cadastrado.";
        int estoque = produto.getEstoque() == null ? 0 : produto.getEstoque();
        if (estoque <= 0) return "Produto esgotado.";
        if (quantidade > limitePorItem) return "Limite de " + limitePorItem + " unidades por produto.";
        if (quantidade > estoque) return "Não há estoque para essa quantidade. Diminua a quantidade.";
        return null;
    }

    static String imagemUrl(Produto produto) {
        String chave = produto.getImagemChave();
        if (chave == null) return null;
        return "/produtos/" + produto.getId() + "/imagem?v=" + chave.substring(chave.lastIndexOf('/') + 1);
    }

    private static String semAcento(String expressao) {
        return "cast(function('translate', lower(" + expressao + "), :de, :para) as String)";
    }

    /** Minusculas e sem acentos (mesma transformacao feita no banco com translate). */
    static String normalizar(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String semMarcas = Normalizer.normalize(texto.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return semMarcas.isEmpty() ? null : semMarcas;
    }

    private static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
