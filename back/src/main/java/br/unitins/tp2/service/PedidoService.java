package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.dto.PedidoDTOs;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.Cupom;
import br.unitins.tp2.model.CupomUso;
import br.unitins.tp2.model.StatusCupomUso;
import br.unitins.tp2.model.ItemPedido;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.UnprocessableException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.repository.PedidoRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.SecurityContext;

@ApplicationScoped
public class PedidoService {
    @Inject PedidoRepository pedidos;
    @Inject ProdutoRepository produtos;
    @Inject UsuarioRepository usuarios;
    @Inject EntityManager entityManager;
    @Inject EmailOutboxService emails;
    @Inject FreteService fretes;
    @Inject CupomService cupons;
    @Inject PagamentoConfig pagamentoConfig;

    /** Mesmo limite da vitrine e do carrinho (`aurafit.loja.limite-por-item`), somando linhas repetidas do mesmo produto. */
    @ConfigProperty(name = "aurafit.loja.limite-por-item", defaultValue = "10")
    int limitePorItem;

    @Transactional
    public PedidoDTOs.Response create(PedidoDTOs.CreateRequest request, SecurityContext context) {
        Map<Long, Integer> porProduto = new HashMap<>();
        for (PedidoDTOs.ItemRequest item : request.itens())
            if (porProduto.merge(item.produtoId(), item.quantidade(), Integer::sum) > limitePorItem)
                throw new UnprocessableException("Limite de " + limitePorItem + " unidades por produto em cada pedido. Diminua a quantidade e tente novamente.");
        Usuario usuario = usuarioAutenticado(context);
        Cliente cliente = usuario.cliente;
        if (cliente == null || !cliente.ativo) throw new NotFoundException("Cadastro de cliente não encontrado.");
        Pedido pedido = new Pedido();
        pedido.cliente = cliente;
        pedido.dataHora = OffsetDateTime.now();
        // Fase 2.6: o pedido nasce aguardando pagamento, com o estoque reservado ate reservaExpiraEm.
        pedido.status = StatusPedido.AGUARDANDO_PAGAMENTO;
        pedido.reservaExpiraEm = pedido.dataHora.plus(pagamentoConfig.reserva());
        pedido.tipoEntrega = request.tipoEntrega();
        pedido.nomeCliente = cliente.nome;
        pedido.cep = cliente.cep;
        pedido.logradouro = cliente.logradouro;
        pedido.numero = cliente.numero;
        pedido.complemento = cliente.complemento;
        pedido.bairro = cliente.bairro;
        pedido.municipio = cliente.municipio.nome;
        pedido.estado = cliente.municipio.estado.sigla;
        BigDecimal subtotal = BigDecimal.ZERO;
        long peso = 0;
        for (PedidoDTOs.ItemRequest requestItem : request.itens()) {
            Produto produto = entityManager.find(Produto.class, requestItem.produtoId(), LockModeType.PESSIMISTIC_WRITE);
            if (produto == null || !produto.estaAVenda())
                throw new UnprocessableException("Um ou mais produtos não estão disponíveis para compra.");
            if (!produto.temPeso())
                throw new UnprocessableException(FreteService.SEM_PESO + " (" + produto.getNome() + ")");
            peso += (long) produto.getPesoGramas() * requestItem.quantidade();
            if (requestItem.quantidade() > produto.getEstoque())
                throw new UnprocessableException("Estoque insuficiente para " + produto.getNome() + ". Diminua a quantidade e tente novamente.");
            produto.setEstoque(produto.getEstoque() - requestItem.quantidade());
            ItemPedido item = new ItemPedido();
            item.pedido = pedido;
            item.produto = produto;
            item.nomeProduto = produto.getNome();
            item.sku = produto.getSku();
            item.quantidade = requestItem.quantidade();
            item.precoUnitario = produto.getPreco();
            pedido.itens.add(item);
            subtotal = subtotal.add(item.precoUnitario.multiply(BigDecimal.valueOf(item.quantidade)));
        }
        pedido.subtotal = subtotal;
        pedido.desconto = BigDecimal.ZERO;
        Cupom cupom = null;
        if (request.cupom() != null && !request.cupom().isBlank()) {
            // Lock no cupom: dois pedidos com o mesmo cupom contam as vagas um depois do outro.
            cupom = cupons.travarPorCodigo(request.cupom());
            pedido.desconto = cupons.desconto(cupom, subtotal, cliente.getId());
            if (pedido.desconto.signum() <= 0) throw new UnprocessableException("Este cupom não dá desconto neste pedido.");
            pedido.cupomCodigo = cupom.codigo;
        }
        pedido.pesoTotalGramas = FreteService.pesoTotal(peso);
        // Frete e prazo da tabela (V11) pela UF do endereco do cliente; gravados no pedido como snapshot.
        var opcao = fretes.opcao(pedido.estado, pedido.pesoTotalGramas, subtotal.subtract(pedido.desconto), request.tipoEntrega());
        pedido.frete = opcao.frete();
        pedido.prazoEntrega = opcao.prazoEstimado();
        pedido.total = subtotal.subtract(pedido.desconto).add(pedido.frete);
        pedidos.persistAndFlush(pedido);
        if (cupom != null) {
            CupomUso uso = new CupomUso();
            uso.cupom = cupom;
            uso.pedido = pedido;
            uso.cliente = cliente;
            uso.status = StatusCupomUso.RESERVADO;
            uso.desconto = pedido.desconto;
            entityManager.persist(uso);
        }
        // Sem e-mail aqui: o cliente recebe "aguardando pagamento" (Pix/boleto) ou "pagamento aprovado".
        return response(pedido);
    }

    @Transactional
    public PageResponse<PedidoDTOs.Response> mine(SecurityContext context, int page, int size) {
        Usuario usuario = usuarioAutenticado(context);
        if (usuario.cliente == null) return PageResponse.of(List.<Pedido>of(), page, size, 0, PedidoService::response);
        long clienteId = usuario.cliente.getId();
        var result = pedidos.find("cliente.id = ?1 order by dataHora desc, id desc", clienteId);
        return PageResponse.of(result.page(page, size).list(), page, size, pedidos.count("cliente.id", clienteId), PedidoService::response);
    }

    /** Fuso das regras de data do admin (periodo, atrasados, enviados hoje). */
    static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final Map<String, String> ORDENACAO = Map.of(
            "dataHora", "p.dataHora", "prazoEntrega", "p.prazoEntrega", "total", "p.total", "nomeCliente", "lower(p.nomeCliente)");

    @Transactional
    public PageResponse<PedidoDTOs.Response> list(PedidoDTOs.Filtro filtro, int page, int size) {
        if (filtro.de() != null && filtro.ate() != null && filtro.de().isAfter(filtro.ate()))
            throw ValidationException.of("ate", "A data final deve ser igual ou posterior à data inicial.");
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (filtro.status() != null) { where.append(" and p.status = :status"); params.put("status", filtro.status()); }
        String nome = filtro.nome() == null ? "" : filtro.nome().strip();
        if (nome.matches("#?[0-9]{1,18}")) {
            // So numeros (ou #123): numero do pedido.
            where.append(" and p.id = :numero");
            params.put("numero", Long.parseLong(nome.replace("#", "")));
        } else if (!nome.isEmpty()) {
            where.append(" and lower(p.nomeCliente) like :nome");
            params.put("nome", "%" + nome.toLowerCase(Locale.ROOT) + "%");
        }
        if (filtro.de() != null) { where.append(" and p.dataHora >= :de"); params.put("de", inicioDoDia(filtro.de())); }
        if (filtro.ate() != null) { where.append(" and p.dataHora < :ate"); params.put("ate", inicioDoDia(filtro.ate().plusDays(1))); }
        if (filtro.tipoEntrega() != null) { where.append(" and p.tipoEntrega = :tipo"); params.put("tipo", filtro.tipoEntrega()); }
        if (filtro.atrasados()) {
            where.append(" and p.status in :aEnviar and p.prazoEntrega < :hoje");
            params.put("aEnviar", StatusPedido.A_ENVIAR);
            params.put("hoje", hoje());
        }
        String coluna = ORDENACAO.getOrDefault(filtro.sort() == null ? "dataHora" : filtro.sort(), "p.dataHora");
        String direcao = "asc".equals(filtro.dir()) ? "asc" : "desc";
        var result = pedidos.find("select p from Pedido p" + where + " order by " + coluna + " " + direcao + ", p.id " + direcao, params);
        var contagem = entityManager.createQuery("select count(p) from Pedido p" + where, Long.class);
        params.forEach(contagem::setParameter);
        return PageResponse.of(result.page(page, size).list(), page, size, contagem.getSingleResult(), PedidoService::response);
    }

    /** Contadores do painel: a enviar (pagos e pendentes antigos), a enviar com prazo vencido e enviados hoje (fuso de Sao Paulo). */
    @Transactional
    public PedidoDTOs.Resumo resumo() {
        LocalDate hoje = hoje();
        long pendentes = pedidos.count("status in ?1", StatusPedido.A_ENVIAR);
        long atrasados = pedidos.count("status in ?1 and prazoEntrega < ?2", StatusPedido.A_ENVIAR, hoje);
        long enviadosHoje = pedidos.count("dataEnvio >= ?1 and dataEnvio < ?2", inicioDoDia(hoje), inicioDoDia(hoje.plusDays(1)));
        return new PedidoDTOs.Resumo(pendentes, atrasados, enviadosHoje);
    }

    static LocalDate hoje() { return LocalDate.now(ZONA); }

    private static OffsetDateTime inicioDoDia(LocalDate dia) { return dia.atStartOfDay(ZONA).toOffsetDateTime(); }

    @Transactional
    public PedidoDTOs.Response find(long id, SecurityContext context) {
        Pedido pedido = pedidos.findByIdOptional(id).orElseThrow(() -> new NotFoundException("Pedido não encontrado."));
        if (!context.isUserInRole("ADMIN")) {
            Usuario usuario = usuarioAutenticado(context);
            if (usuario.cliente == null || !usuario.cliente.getId().equals(pedido.cliente.getId()))
                throw new NotFoundException("Pedido não encontrado.");
        }
        return response(pedido);
    }

    @Transactional
    public PedidoDTOs.Response markSent(long id) {
        // Lock: dois admins marcando o mesmo pedido ao mesmo tempo -> o segundo recebe 409.
        Pedido pedido = entityManager.find(Pedido.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (pedido == null) throw new NotFoundException("Pedido não encontrado.");
        if (pedido.status == StatusPedido.ENVIADO) throw new ConflitoException("Este pedido já foi marcado como enviado.");
        if (!pedido.status.podeSerEnviado()) throw new ConflitoException("Só pedidos pagos podem ser enviados.");
        pedido.status = StatusPedido.ENVIADO;
        pedido.dataEnvio = OffsetDateTime.now(ZONA);
        emails.registrar(TipoEmail.PEDIDO_ENVIADO, pedido.cliente.email, pedido.nomeCliente,
                new EmailEventos.PedidoEnviado(emails.resumo(pedido)));
        return response(pedido);
    }

    private Usuario usuarioAutenticado(SecurityContext context) {
        String subject = context.getUserPrincipal() == null ? null : context.getUserPrincipal().getName();
        return usuarios.find("keycloakId", subject).firstResultOptional().orElseThrow(() -> new NotFoundException("Usuário AuraFit não encontrado."));
    }

    /**
     * Opcoes de entrega sem CEP (faixas nacionais, 1 unidade minima de peso), com o prazo a partir de hoje. O valor
     * cobrado vem da UF do endereco e do peso do pedido; a cotacao por CEP e o POST /vitrine/frete.
     */
    public List<PedidoDTOs.OpcaoEntrega> opcoesEntrega() {
        return fretes.opcoes(null, 1, null).stream()
                .map(o -> new PedidoDTOs.OpcaoEntrega(o.tipo(), o.nome(), o.frete(), o.diasUteis(), o.prazoEstimado()))
                .toList();
    }

    private static PedidoDTOs.Response response(Pedido pedido) {
        List<PedidoDTOs.ItemResponse> items = pedido.itens.stream().map(item -> new PedidoDTOs.ItemResponse(
                item.produto == null ? null : item.produto.getId(), item.nomeProduto, item.sku,
                item.quantidade, item.precoUnitario)).toList();
        return new PedidoDTOs.Response(pedido.getId(), pedido.dataHora, pedido.status, pedido.dataEnvio, pedido.tipoEntrega,
                pedido.frete, pedido.prazoEntrega, pedido.nomeCliente, pedido.cep, pedido.logradouro,
                pedido.numero, pedido.complemento, pedido.bairro, pedido.municipio, pedido.estado, pedido.total, items,
                pedido.subtotal, pedido.desconto, pedido.cupomCodigo, pedido.reservaExpiraEm);
    }
}
