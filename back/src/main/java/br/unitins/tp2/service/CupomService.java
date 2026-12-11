package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import br.unitins.tp2.dto.CupomDTOs;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.UnprocessableException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.Cupom;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusCupomUso;
import br.unitins.tp2.model.TipoCupom;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.CupomRepository;
import br.unitins.tp2.repository.CupomUsoRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.SecurityContext;

/**
 * Cupons cadastrados pelo admin (V12). O desconto vale so sobre os produtos e e sempre calculado aqui. Os limites
 * (total e por cliente) contam os usos RESERVADO e CONFIRMADO; o pedido (commit 5 da Fase 2.6) trava o cupom antes
 * de reservar, para dois pedidos simultaneos nao passarem do limite.
 */
@ApplicationScoped
public class CupomService {
    static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    public static final String INVALIDO = "Cupom inválido.";

    @Inject CupomRepository cupons;
    @Inject CupomUsoRepository usos;
    @Inject ProdutoRepository produtos;
    @Inject UsuarioRepository usuarios;
    @Inject EntityManager entityManager;

    /** Substituivel nos testes. */
    Clock relogio = Clock.systemUTC();

    // ---------------------------------------------------------------- loja

    /** Validacao no carrinho (CLIENTE). Nada e gravado; o pedido valida tudo de novo. */
    @Transactional
    public CupomDTOs.Validado validar(CupomDTOs.ValidarRequest request, SecurityContext context) {
        Cliente cliente = cliente(context);
        BigDecimal subtotal = subtotal(request.itens());
        Cupom cupom = cupons.porCodigo(normalizar(request.codigo())).orElseThrow(() -> new UnprocessableException(INVALIDO));
        BigDecimal desconto = desconto(cupom, subtotal, cliente.getId());
        return new CupomDTOs.Validado(cupom.codigo, cupom.descricao, cupom.tipo, cupom.valor, subtotal, desconto,
                subtotal.subtract(desconto));
    }

    /** Cupom travado (PESSIMISTIC_WRITE) para reservar um uso no pedido; 422 se o codigo nao existir. */
    public Cupom travarPorCodigo(String codigo) {
        Cupom cupom = cupons.porCodigo(normalizar(codigo)).orElseThrow(() -> new UnprocessableException(INVALIDO));
        entityManager.lock(cupom, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(cupom);
        return cupom;
    }

    /** Desconto do cupom sobre o subtotal dos produtos, ou 422 com o motivo. */
    public BigDecimal desconto(Cupom cupom, BigDecimal subtotal, long clienteId) {
        OffsetDateTime agora = OffsetDateTime.now(relogio);
        if (!cupom.ativo) throw new UnprocessableException(INVALIDO);
        if (cupom.inicio != null && agora.isBefore(cupom.inicio)) throw new UnprocessableException("Este cupom ainda não está valendo.");
        if (cupom.fim != null && !agora.isBefore(cupom.fim)) throw new UnprocessableException("Este cupom expirou.");
        if (cupom.valorMinimo != null && subtotal.compareTo(cupom.valorMinimo) < 0)
            throw new UnprocessableException("Este cupom vale para compras a partir de " + reais(cupom.valorMinimo) + " em produtos.");
        if (cupom.limiteTotal != null && usos.ocupados(cupom.id) >= cupom.limiteTotal)
            throw new UnprocessableException("Este cupom esgotou.");
        if (cupom.limitePorCliente != null && usos.ocupadosPeloCliente(cupom.id, clienteId) >= cupom.limitePorCliente)
            throw new UnprocessableException("Você já usou este cupom o máximo de vezes permitido.");
        return cupom.descontoSobre(subtotal);
    }

    private BigDecimal subtotal(List<VitrineDTOs.ItemCarrinho> itens) {
        Map<Long, Integer> porProduto = new LinkedHashMap<>();
        for (VitrineDTOs.ItemCarrinho item : itens) porProduto.merge(item.produtoId(), item.quantidade(), Integer::sum);
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var e : porProduto.entrySet()) {
            Produto produto = produtos.findById(e.getKey());
            if (produto == null || !produto.estaAVenda() || !produto.temPeso())
                throw new UnprocessableException("Um ou mais produtos não estão disponíveis para compra.");
            subtotal = subtotal.add(produto.getPreco().multiply(BigDecimal.valueOf(e.getValue())));
        }
        return subtotal.setScale(2);
    }

    private Cliente cliente(SecurityContext context) {
        String subject = context.getUserPrincipal() == null ? null : context.getUserPrincipal().getName();
        Usuario usuario = usuarios.find("keycloakId", subject).firstResultOptional()
                .orElseThrow(() -> new NotFoundException("Usuário AuraFit não encontrado."));
        if (usuario.cliente == null || !usuario.cliente.ativo) throw new NotFoundException("Cadastro de cliente não encontrado.");
        return usuario.cliente;
    }

    // ---------------------------------------------------------------- administracao

    @Transactional
    public List<CupomDTOs.Response> listar() {
        var contagens = usos.contagens();
        return cupons.todos().stream().map(c -> response(c, contagens.getOrDefault(c.id, Map.of()))).toList();
    }

    @Transactional
    public CupomDTOs.Response criar(CupomDTOs.Request request) {
        Cupom cupom = new Cupom();
        aplicar(cupom, request, false);
        cupons.persistAndFlush(cupom);
        return response(cupom, Map.of());
    }

    @Transactional
    public CupomDTOs.Response alterar(long id, CupomDTOs.Request request) {
        Cupom cupom = cupons.findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new NotFoundException("Cupom não encontrado."));
        aplicar(cupom, request, usos.temUso(id));
        cupons.flush();
        return response(cupom, usos.contagens().getOrDefault(id, Map.of()));
    }

    /** So cupom nunca usado pode ser excluido; o usado e inativado (o historico dos pedidos aponta para ele). */
    @Transactional
    public void excluir(long id) {
        Cupom cupom = cupons.findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(() -> new NotFoundException("Cupom não encontrado."));
        if (usos.temUso(id)) throw new ConflitoException("Este cupom já foi usado em pedidos. Inative-o em vez de excluir.");
        cupons.delete(cupom);
    }

    private void aplicar(Cupom cupom, CupomDTOs.Request r, boolean temUso) {
        String codigo = normalizar(r.codigo());
        if (!codigo.matches("[A-Z0-9_-]{3,40}"))
            throw ValidationException.of("codigo", "Use de 3 a 40 letras sem acento, números, hífen ou sublinhado.");
        if (temUso && !codigo.equals(cupom.codigo))
            throw new ConflitoException("Este cupom já foi usado em pedidos: o código não pode mudar.");
        if (cupons.porCodigo(codigo).filter(outro -> !outro.id.equals(cupom.id)).isPresent())
            throw new ConflitoException("Já existe um cupom com o código " + codigo + ".");
        if (r.tipo() == TipoCupom.PERCENTUAL && r.valor().compareTo(BigDecimal.valueOf(100)) >= 0)
            throw ValidationException.of("valor", "O percentual deve ser menor que 100%.");
        if (r.tipo() == TipoCupom.VALOR_FIXO && (r.valorMinimo() == null || r.valorMinimo().compareTo(r.valor()) <= 0))
            throw ValidationException.of("valorMinimo", "No desconto em reais, informe um valor mínimo de compra maior que o desconto.");
        if (r.validoDe() != null && r.validoAte() != null && r.validoAte().isBefore(r.validoDe()))
            throw ValidationException.of("validoAte", "A data final deve ser igual ou posterior à data inicial.");
        cupom.codigo = codigo;
        cupom.descricao = r.descricao() == null || r.descricao().isBlank() ? null : r.descricao().strip();
        cupom.tipo = r.tipo();
        cupom.valor = r.valor().setScale(2);
        cupom.valorMinimo = r.valorMinimo() == null ? null : r.valorMinimo().setScale(2);
        cupom.inicio = r.validoDe() == null ? null : r.validoDe().atStartOfDay(ZONA).toOffsetDateTime();
        cupom.fim = r.validoAte() == null ? null : r.validoAte().plusDays(1).atStartOfDay(ZONA).toOffsetDateTime();
        cupom.limiteTotal = r.limiteTotal();
        cupom.limitePorCliente = r.limitePorCliente();
        cupom.ativo = r.ativo();
    }

    private CupomDTOs.Response response(Cupom c, Map<StatusCupomUso, Long> contagem) {
        long reservados = contagem.getOrDefault(StatusCupomUso.RESERVADO, 0L);
        long confirmados = contagem.getOrDefault(StatusCupomUso.CONFIRMADO, 0L);
        OffsetDateTime agora = OffsetDateTime.now(relogio);
        CupomDTOs.Situacao situacao;
        if (!c.ativo) situacao = CupomDTOs.Situacao.INATIVO;
        else if (c.fim != null && !agora.isBefore(c.fim)) situacao = CupomDTOs.Situacao.EXPIRADO;
        else if (c.inicio != null && agora.isBefore(c.inicio)) situacao = CupomDTOs.Situacao.AGENDADO;
        else if (c.limiteTotal != null && reservados + confirmados >= c.limiteTotal) situacao = CupomDTOs.Situacao.ESGOTADO;
        else situacao = CupomDTOs.Situacao.VALENDO;
        LocalDate de = c.inicio == null ? null : c.inicio.atZoneSameInstant(ZONA).toLocalDate();
        LocalDate ate = c.fim == null ? null : c.fim.atZoneSameInstant(ZONA).toLocalDate().minusDays(1);
        return new CupomDTOs.Response(c.id, c.codigo, c.descricao, c.tipo, c.valor, c.valorMinimo, de, ate,
                c.limiteTotal, c.limitePorCliente, c.ativo, reservados, confirmados, situacao);
    }

    static String normalizar(String codigo) {
        return codigo == null ? "" : codigo.strip().toUpperCase(Locale.ROOT);
    }

    static String reais(BigDecimal valor) {
        return "R$ " + String.format(Locale.forLanguageTag("pt-BR"), "%,.2f", valor);
    }
}
