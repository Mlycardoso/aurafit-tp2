package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import br.unitins.tp2.dto.CepDTO;
import br.unitins.tp2.dto.FreteDTOs;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.UnprocessableException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.FaixaFrete;
import br.unitins.tp2.model.FreteConfig;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.TipoEntrega;
import br.unitins.tp2.repository.FaixaFreteRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

/**
 * Frete por tabela do back-end (V11): UF do endereco + peso total + tipo de entrega. A faixa da UF tem prioridade
 * sobre a nacional ({@code uf} nulo). Frete gratis, quando ligado, vale para um tipo de entrega e compara o subtotal
 * dos produtos ja com o desconto. Nao ha cotacao de transportadora.
 */
@ApplicationScoped
public class FreteService {
    public static final Set<String> UFS = Set.of("AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS",
            "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");
    public static final String SEM_PESO = "Frete indisponível para este produto: peso não cadastrado.";
    public static final String SEM_FAIXA = "Ainda não entregamos para essa região com esse peso. Fale com a loja.";
    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Inject FaixaFreteRepository faixas;
    @Inject ProdutoRepository produtos;
    @Inject CepService cep;
    @Inject EntityManager entityManager;

    // ---------------------------------------------------------------- cotacao

    /**
     * Opcoes de entrega para a UF e o peso. {@code uf} nulo = so faixas nacionais. {@code subtotalComDesconto} nulo =
     * nao aplica frete gratis. Tipos sem faixa que atenda ficam fora da lista.
     */
    @Transactional
    public List<FreteDTOs.Opcao> opcoes(String uf, int pesoGramas, BigDecimal subtotalComDesconto) {
        FreteConfig config = config();
        LocalDate hoje = LocalDate.now(FUSO);
        Map<TipoEntrega, FaixaFrete> escolhidas = new EnumMap<>(TipoEntrega.class);
        for (FaixaFrete faixa : faixas.candidatas(uf, pesoGramas)) {
            FaixaFrete atual = escolhidas.get(faixa.tipoEntrega);
            if (atual == null || PRIORIDADE.compare(faixa, atual) < 0) escolhidas.put(faixa.tipoEntrega, faixa);
        }
        List<FreteDTOs.Opcao> opcoes = new ArrayList<>();
        for (var e : escolhidas.entrySet()) {
            FaixaFrete faixa = e.getValue();
            boolean gratis = config.gratisAPartirDe != null && subtotalComDesconto != null
                    && e.getKey() == config.gratisTipoEntrega && subtotalComDesconto.compareTo(config.gratisAPartirDe) >= 0;
            opcoes.add(new FreteDTOs.Opcao(e.getKey(), e.getKey().getNome(), gratis ? BigDecimal.ZERO.setScale(2) : faixa.valor,
                    faixa.valor, gratis, faixa.diasUteis, prazo(hoje, faixa.diasUteis)));
        }
        return opcoes;
    }

    /** A faixa da UF vence a nacional; entre iguais, a de menor id (sobreposicao e barrada no cadastro). */
    private static final Comparator<FaixaFrete> PRIORIDADE =
            Comparator.<FaixaFrete, Integer>comparing(f -> f.uf == null ? 1 : 0).thenComparing(f -> f.id);

    /** A opcao do tipo pedido, ou 422 se a tabela nao atende a UF e o peso. */
    @Transactional
    public FreteDTOs.Opcao opcao(String uf, int pesoGramas, BigDecimal subtotalComDesconto, TipoEntrega tipo) {
        return opcoes(uf, pesoGramas, subtotalComDesconto).stream().filter(o -> o.tipo() == tipo).findFirst()
                .orElseThrow(() -> new UnprocessableException("A entrega " + tipo.getNome()
                        + " não está disponível para o seu endereço com esse peso. Escolha outra entrega ou fale com a loja."));
    }

    /** Cotacao publica do carrinho (POST /vitrine/frete). O CEP so e usado para descobrir a UF; nada e gravado. */
    @Transactional
    public FreteDTOs.Cotacao cotar(String cepInformado, List<VitrineDTOs.ItemCarrinho> itens) {
        Map<Long, Integer> porProduto = new LinkedHashMap<>();
        for (VitrineDTOs.ItemCarrinho item : itens) porProduto.merge(item.produtoId(), item.quantidade(), Integer::sum);
        long peso = 0;
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var e : porProduto.entrySet()) {
            Produto produto = produtos.findById(e.getKey());
            if (produto == null || !produto.estaAVenda())
                throw new UnprocessableException("Um ou mais produtos não estão disponíveis para compra.");
            if (!produto.temPeso()) throw new UnprocessableException(SEM_PESO + " (" + produto.getNome() + ")");
            peso += (long) produto.getPesoGramas() * e.getValue();
            subtotal = subtotal.add(produto.getPreco().multiply(BigDecimal.valueOf(e.getValue())));
        }
        return cotacao(cepInformado, pesoTotal(peso), subtotal);
    }

    /** Cotacao de 1 unidade do produto (GET /vitrine/produtos/{id}/frete). */
    @Transactional
    public FreteDTOs.Cotacao cotarProduto(long produtoId, String cepInformado) {
        Produto produto = produtos.findById(produtoId);
        if (produto == null || !produto.estaAVenda()) throw new NotFoundException("Produto não encontrado.");
        if (!produto.temPeso()) throw new UnprocessableException(SEM_PESO);
        return cotacao(cepInformado, produto.getPesoGramas(), produto.getPreco());
    }

    private FreteDTOs.Cotacao cotacao(String cepInformado, int peso, BigDecimal subtotal) {
        String digitos = cepInformado == null ? "" : cepInformado.replaceAll("\\D", "");
        if (digitos.length() != 8) throw ValidationException.of("cep", "Informe um CEP com 8 números.");
        CepDTO endereco = cep.consultar(digitos);
        String uf = endereco.uf() == null ? null : endereco.uf().toUpperCase(Locale.ROOT);
        if (uf == null || !UFS.contains(uf)) throw ValidationException.of("cep", "CEP não encontrado.");
        List<FreteDTOs.Opcao> opcoes = opcoes(uf, peso, subtotal);
        if (opcoes.isEmpty()) throw new UnprocessableException(SEM_FAIXA);
        FreteConfig config = config();
        return new FreteDTOs.Cotacao(endereco.cep(), endereco.municipio(), uf, peso, subtotal,
                config.gratisAPartirDe, config.gratisTipoEntrega, opcoes);
    }

    /** Soma de pesos limitada ao maximo da tabela: acima disso nenhuma faixa atende. */
    public static int pesoTotal(long gramas) {
        if (gramas > FreteDTOs.PESO_MAXIMO_G) throw new UnprocessableException(SEM_FAIXA);
        return (int) gramas;
    }

    /** Data de entrega contando so dias uteis (sabado e domingo nao contam; feriados nao sao considerados). */
    public static LocalDate prazo(LocalDate inicio, int diasUteis) {
        LocalDate data = inicio;
        int dias = 0;
        while (dias < diasUteis) {
            data = data.plusDays(1);
            if (data.getDayOfWeek() != DayOfWeek.SATURDAY && data.getDayOfWeek() != DayOfWeek.SUNDAY) dias++;
        }
        return data;
    }

    // ---------------------------------------------------------------- administracao

    @Transactional
    public FreteDTOs.Tabela tabela() {
        List<FaixaFrete> todas = faixas.todas();
        List<String> avisos = new ArrayList<>();
        for (TipoEntrega tipo : TipoEntrega.values())
            if (todas.stream().noneMatch(f -> f.ativo && f.uf == null && f.tipoEntrega == tipo))
                avisos.add("Não há faixa nacional ativa para a entrega " + tipo.getNome()
                        + ": UFs sem faixa própria não terão essa opção.");
        long semPeso = produtos.getEntityManager().createQuery(
                "select count(p) from Produto p join p.categoria c left join p.marca m where "
                        + ProdutoRepository.CONDICAO_A_VENDA + " and (p.pesoGramas is null or p.pesoGramas <= 0)", Long.class)
                .getSingleResult();
        if (semPeso > 0)
            avisos.add(semPeso + (semPeso == 1 ? " produto ativo está" : " produtos ativos estão")
                    + " sem peso e não pode" + (semPeso == 1 ? "" : "m") + " ser vendido" + (semPeso == 1 ? "" : "s")
                    + ". Cadastre o peso em Produtos.");
        return new FreteDTOs.Tabela(todas.stream().map(FreteDTOs.FaixaResponse::de).toList(), avisos, semPeso);
    }

    @Transactional
    public FreteDTOs.FaixaResponse criar(FreteDTOs.FaixaRequest request) {
        travarTabela();
        FaixaFrete faixa = new FaixaFrete();
        aplicar(faixa, request);
        faixas.persistAndFlush(faixa);
        return FreteDTOs.FaixaResponse.de(faixa);
    }

    @Transactional
    public FreteDTOs.FaixaResponse alterar(long id, FreteDTOs.FaixaRequest request) {
        travarTabela();
        FaixaFrete faixa = faixas.findByIdOptional(id).orElseThrow(() -> new NotFoundException("Faixa de frete não encontrada."));
        aplicar(faixa, request);
        faixas.flush();
        return FreteDTOs.FaixaResponse.de(faixa);
    }

    /** Exclusao fisica: pedidos guardam frete e prazo por snapshot e nao apontam para a faixa. */
    @Transactional
    public void excluir(long id) {
        travarTabela();
        if (!faixas.deleteById(id)) throw new NotFoundException("Faixa de frete não encontrada.");
    }

    @Transactional
    public FreteDTOs.ConfigResponse configuracao() {
        return FreteDTOs.ConfigResponse.de(config());
    }

    @Transactional
    public FreteDTOs.ConfigResponse alterarConfiguracao(FreteDTOs.ConfigRequest request) {
        FreteConfig config = travarTabela();
        config.gratisAPartirDe = request.gratisAPartirDe() == null ? null : request.gratisAPartirDe().setScale(2);
        config.gratisTipoEntrega = request.gratisTipoEntrega();
        entityManager.flush();
        return FreteDTOs.ConfigResponse.de(config);
    }

    private void aplicar(FaixaFrete faixa, FreteDTOs.FaixaRequest r) {
        String uf = r.uf() == null || r.uf().isBlank() ? null : r.uf().strip().toUpperCase(Locale.ROOT);
        if (uf != null && !UFS.contains(uf)) throw ValidationException.of("uf", "UF inválida. Use a sigla, por exemplo SP.");
        if (r.pesoMaxG() < r.pesoMinG())
            throw ValidationException.of("pesoMaxG", "O peso final deve ser maior ou igual ao peso inicial.");
        if (Boolean.TRUE.equals(r.ativo())) {
            Optional<FaixaFrete> conflito = faixas.mesmoGrupo(uf, r.tipoEntrega()).stream()
                    .filter(f -> !f.id.equals(faixa.id))
                    .filter(f -> f.pesoMinG <= r.pesoMaxG() && r.pesoMinG() <= f.pesoMaxG)
                    .findFirst();
            if (conflito.isPresent())
                throw new ConflitoException("Já existe uma faixa ativa de " + conflito.get().pesoMinG + " g a "
                        + conflito.get().pesoMaxG + " g para a entrega " + r.tipoEntrega().getNome() + " em "
                        + (uf == null ? "todo o Brasil" : uf) + ". Ajuste os pesos ou inative a outra faixa.");
        }
        faixa.uf = uf;
        faixa.pesoMinG = r.pesoMinG();
        faixa.pesoMaxG = r.pesoMaxG();
        faixa.tipoEntrega = r.tipoEntrega();
        faixa.valor = r.valor().setScale(2);
        faixa.diasUteis = r.diasUteis();
        faixa.ativo = r.ativo();
    }

    /**
     * Toda escrita na tabela de frete trava a linha unica de configuracao: dois admins salvando ao mesmo tempo nao
     * criam faixas sobrepostas. Sem a linha (dev/test), cria a configuracao padrao.
     */
    private FreteConfig travarTabela() {
        FreteConfig config = entityManager.find(FreteConfig.class, FreteConfig.ID, LockModeType.PESSIMISTIC_WRITE);
        if (config == null) {
            config = new FreteConfig();
            entityManager.persist(config);
            entityManager.flush();
        }
        return config;
    }

    /** Leitura sem trava; sem a linha vale o padrao (frete gratis desligado). */
    private FreteConfig config() {
        FreteConfig config = entityManager.find(FreteConfig.class, FreteConfig.ID);
        return config == null ? new FreteConfig() : config;
    }
}
