package br.unitins.tp2.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jboss.logging.Logger;

import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.dto.PagamentoDTOs;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.ItemPedido;
import br.unitins.tp2.model.Pagamento;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusCupomUso;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.model.TipoGateway;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.CupomUsoRepository;
import br.unitins.tp2.repository.PagamentoRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.SecurityContext;

/**
 * Pagamento dos pedidos (Fase 2.6). Regras:
 * <ul>
 * <li>O valor cobrado e o total gravado no pedido; nada de valor vindo do navegador.</li>
 * <li>A tentativa e gravada (PROCESSANDO, com a chave de idempotencia) antes de chamar o gateway, e o gateway e
 * chamado fora da transacao: nenhum lock do banco fica preso esperando a rede.</li>
 * <li>Todo status vem do gateway configurado. Excecao do gateway = resposta desconhecida: a tentativa fica
 * PROCESSANDO e o job repete a criacao com a mesma chave (nao duplica a cobranca).</li>
 * <li>Quem altera pedido e pagamento trava primeiro o pedido (PESSIMISTIC_WRITE), depois o resto.</li>
 * <li>Logs so com ids e status: nunca CPF, e-mail, nome, token ou Pix.</li>
 * </ul>
 */
@ApplicationScoped
public class PagamentoService {
    private static final Logger LOG = Logger.getLogger(PagamentoService.class);
    static final String MOTIVO_PADRAO = "O pagamento não foi aprovado.";
    static final String NAO_ENCONTRADO = "Pedido não encontrado.";
    /** Intervalo minimo entre consultas ao gateway pelo botao "ja paguei" / polling da tela. */
    static final Duration CONSULTA_MINIMA = Duration.ofSeconds(5);
    /** O job so mexe em tentativas paradas ha mais tempo que isso (evita correr com a requisicao em andamento). */
    static final Duration PROCESSANDO_PARADO = Duration.ofSeconds(30);
    static final Duration PENDENTE_CONSULTA = Duration.ofMinutes(1);
    static final int LOTE = 50;

    @Inject GatewayPagamento gateway;
    @Inject GatewaySimulado simulado;
    @Inject PagamentoConfig config;
    @Inject PagamentoRepository pagamentos;
    @Inject CupomUsoRepository usosCupom;
    @Inject UsuarioRepository usuarios;
    @Inject EntityManager entityManager;
    @Inject EmailOutboxService emails;

    /** Substituivel nos testes. */
    Clock relogio = Clock.systemUTC();

    private OffsetDateTime agora() { return OffsetDateTime.now(relogio); }

    // ---------------------------------------------------------------- cliente

    /** Dados preparados na transacao 1 para a chamada ao gateway. */
    private record Preparo(long pagamentoId, GatewayPagamento.NovaCobranca cobranca) {}

    public PagamentoDTOs.Situacao pagar(long pedidoId, PagamentoDTOs.PagarRequest request, SecurityContext context) {
        String subject = subject(context);
        Preparo preparo = QuarkusTransaction.requiringNew().call(() -> preparar(pedidoId, request, subject));
        GatewayPagamento.Resultado resultado;
        try {
            resultado = gateway.criar(preparo.cobranca());
        } catch (RuntimeException e) {
            LOG.warnf("Gateway sem resposta ao criar o pagamento %d do pedido %d (%s); o job tenta de novo.",
                    preparo.pagamentoId(), pedidoId, e.getClass().getSimpleName());
            return QuarkusTransaction.requiringNew().call(() -> situacao(pedidoDoCliente(pedidoId, subject, false), null));
        }
        QuarkusTransaction.requiringNew().run(() -> aplicar(preparo.pagamentoId(), resultado));
        return QuarkusTransaction.requiringNew().call(
                () -> situacao(pedidoDoCliente(pedidoId, subject, false), resultado.pixQrBase64()));
    }

    private Preparo preparar(long pedidoId, PagamentoDTOs.PagarRequest request, String subject) {
        Pedido pedido = pedidoDoCliente(pedidoId, subject, true);
        OffsetDateTime agora = agora();
        if (pedido.status != StatusPedido.AGUARDANDO_PAGAMENTO)
            throw new ConflitoException("Este pedido não está aguardando pagamento.");
        if (!agora.isBefore(pedido.reservaExpiraEm))
            throw new ConflitoException("O prazo para pagar este pedido terminou.");
        if (pagamentos.ativo(pedidoId).isPresent())
            throw new ConflitoException("Já existe um pagamento em andamento para este pedido. Aguarde a confirmação.");
        if (pedido.tentativasPagamento >= config.maxTentativas())
            throw new ConflitoException("Este pedido atingiu o limite de tentativas de pagamento.");

        FormaPagamento forma = request.forma();
        PagamentoDTOs.CartaoRequest cartao = request.cartao();
        String cpf = null;
        if (forma == FormaPagamento.CARTAO) {
            if (cartao == null) throw ValidationException.of("cartao", "Informe os dados do cartão.");
            if (cartao.parcelas() > config.maxParcelas())
                throw ValidationException.of("parcelas", "Escolha de 1 a " + config.maxParcelas() + " parcelas.");
        } else if (cartao != null) {
            throw ValidationException.of("cartao", "Dados de cartão só no pagamento com cartão.");
        }
        if (forma == FormaPagamento.BOLETO) {
            cpf = request.cpf() != null ? request.cpf() : pedido.cliente.cpf;
            if (!Cpf.valido(cpf)) throw ValidationException.of("cpf", "Informe um CPF válido para o boleto.");
        }

        Pagamento pagamento = new Pagamento();
        pagamento.pedido = pedido;
        pagamento.gateway = gateway.tipo();
        pagamento.forma = forma;
        pagamento.status = StatusPagamento.PROCESSANDO;
        pagamento.idempotencyKey = UUID.randomUUID();
        pagamento.valor = pedido.total;
        if (forma == FormaPagamento.CARTAO) {
            pagamento.parcelas = cartao.parcelas();
            pagamento.bandeira = cartao.bandeira();
            pagamento.ultimos4 = cartao.ultimos4();
        }
        pagamento.criadoEm = agora;
        pagamento.atualizadoEm = agora;
        pagamentos.persist(pagamento);
        pedido.tentativasPagamento++;

        // Pix e boleto: a reserva do estoque acompanha a validade da cobranca (boleto + compensacao bancaria).
        Duration validade = validade(forma);
        if (validade != null) {
            OffsetDateTime fim = agora.plus(validade);
            if (forma == FormaPagamento.BOLETO) fim = fim.plus(config.compensacaoBoleto());
            if (fim.isAfter(pedido.reservaExpiraEm)) pedido.reservaExpiraEm = fim;
        }
        entityManager.flush();
        GatewayPagamento.Cartao dadosCartao = cartao == null ? null : new GatewayPagamento.Cartao(cartao.token(),
                cartao.bandeira(), cartao.ultimos4(), cartao.parcelas(), cartao.titular());
        return new Preparo(pagamento.id, cobranca(pagamento, pedido, cpf, dadosCartao));
    }

    private Duration validade(FormaPagamento forma) {
        return switch (forma) {
            case PIX -> config.validadePix();
            case BOLETO -> config.validadeBoleto();
            case CARTAO -> null;
        };
    }

    private GatewayPagamento.NovaCobranca cobranca(Pagamento pagamento, Pedido pedido, String cpf, GatewayPagamento.Cartao cartao) {
        Cliente cliente = pedido.cliente;
        String nome = pedido.nomeCliente == null ? "" : pedido.nomeCliente.strip();
        int espaco = nome.indexOf(' ');
        String primeiro = espaco < 0 ? nome : nome.substring(0, espaco);
        String sobrenome = espaco < 0 ? "" : nome.substring(espaco + 1).strip();
        GatewayPagamento.Endereco endereco = pagamento.forma == FormaPagamento.BOLETO
                ? new GatewayPagamento.Endereco(pedido.cep, pedido.logradouro, pedido.numero, pedido.bairro, pedido.municipio, pedido.estado)
                : null;
        var pagador = new GatewayPagamento.Pagador(cliente.email, primeiro, sobrenome,
                pagamento.forma == FormaPagamento.BOLETO ? cpf : null, endereco);
        return new GatewayPagamento.NovaCobranca(pagamento.idempotencyKey, "aurafit-" + pedido.getId() + "-" + pagamento.id,
                pagamento.valor, pagamento.forma, validade(pagamento.forma), pagador, cartao);
    }

    /** GET /pedidos/{id}/pagamento: CLIENTE so o proprio pedido; ADMIN qualquer um. */
    public PagamentoDTOs.Situacao situacao(long pedidoId, SecurityContext context) {
        String subject = subject(context);
        boolean admin = context.isUserInRole("ADMIN");
        return QuarkusTransaction.requiringNew().call(() -> situacao(
                admin ? pedidoQualquer(pedidoId, false) : pedidoDoCliente(pedidoId, subject, false), null));
    }

    /**
     * POST /pedidos/{id}/pagamento/verificar: consulta o gateway pela ultima tentativa em aberto (no maximo uma
     * vez a cada {@link #CONSULTA_MINIMA}) e devolve a situacao atualizada.
     */
    public PagamentoDTOs.Situacao verificar(long pedidoId, SecurityContext context) {
        String subject = subject(context);
        Pagamento aberto = QuarkusTransaction.requiringNew().call(() -> {
            pedidoDoCliente(pedidoId, subject, false);
            return pagamentos.ultimo(pedidoId)
                    .filter(p -> p.status.emAberto() && p.atualizadoEm.isBefore(agora().minus(CONSULTA_MINIMA)))
                    .orElse(null);
        });
        if (aberto != null) atualizar(aberto.id, aberto.status, aberto.gatewayOrderId);
        return QuarkusTransaction.requiringNew().call(() -> situacao(pedidoDoCliente(pedidoId, subject, false), null));
    }

    /** POST /pedidos/{id}/cancelar (CLIENTE): so pedidos aguardando pagamento. */
    public PagamentoDTOs.Situacao cancelar(long pedidoId, SecurityContext context) {
        String subject = subject(context);
        long clienteId = QuarkusTransaction.requiringNew().call(() -> pedidoDoCliente(pedidoId, subject, false).cliente.getId());
        encerrar(pedidoId, StatusPedido.CANCELADO, clienteId);
        return QuarkusTransaction.requiringNew().call(() -> situacao(pedidoDoCliente(pedidoId, subject, false), null));
    }

    private record Reembolso(long pagamentoId, String orderId, UUID chave) {}

    /** Reembolso total solicitado pelo ADMIN. A chamada externa ocorre sem manter a transacao/lock do pedido. */
    public PagamentoDTOs.Situacao reembolsar(long pedidoId, SecurityContext context) {
        String subject = subject(context);
        Reembolso preparo = QuarkusTransaction.requiringNew().call(() -> {
            Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
            if (pedido == null) throw new NotFoundException(NAO_ENCONTRADO);
            if (pedido.status == StatusPedido.ENVIADO)
                throw new ConflitoException("Pedidos enviados não podem ser reembolsados por esta tela.");
            if (pedido.status != StatusPedido.PAGO)
                throw new ConflitoException("Somente pedidos pagos podem ser reembolsados.");
            Pagamento pagamento = pagamentos.ultimo(pedidoId)
                    .orElseThrow(() -> new ConflitoException("O pedido não possui pagamento para reembolsar."));
            entityManager.lock(pagamento, LockModeType.PESSIMISTIC_WRITE);
            entityManager.refresh(pagamento);
            if (pagamento.status == StatusPagamento.REEMBOLSADO)
                throw new ConflitoException("Este pedido já foi reembolsado.");
            if (pagamento.status != StatusPagamento.APROVADO || pagamento.gatewayOrderId == null)
                throw new ConflitoException("O pagamento não está aprovado para reembolso.");
            if (pagamento.reembolsoIdempotencyKey == null)
                pagamento.reembolsoIdempotencyKey = UUID.randomUUID();
            pagamento.reembolsoProcessando = true;
            entityManager.flush();
            return new Reembolso(pagamento.id, pagamento.gatewayOrderId, pagamento.reembolsoIdempotencyKey);
        });

        GatewayPagamento.Resultado resultado;
        try {
            resultado = gateway.reembolsar(preparo.orderId(), preparo.chave());
        } catch (ConflitoException e) {
            throw e;
        } catch (RuntimeException e) {
            LOG.warnf("Gateway sem resposta ao reembolsar o pagamento %d (%s).", preparo.pagamentoId(), e.getClass().getSimpleName());
            throw ServicoExternoException.indisponivel("Não foi possível confirmar o reembolso agora. Tente novamente.");
        }
        if (resultado == null || resultado.status() != StatusPagamento.REEMBOLSADO)
            throw ServicoExternoException.indisponivel("O gateway ainda não confirmou o reembolso. Tente novamente.");

        QuarkusTransaction.requiringNew().run(() -> {
            Long idPedido = entityManager.createQuery("select p.pedido.id from Pagamento p where p.id = :id", Long.class)
                    .setParameter("id", preparo.pagamentoId()).getSingleResult();
            Pedido pedido = entityManager.find(Pedido.class, idPedido, LockModeType.PESSIMISTIC_WRITE);
            Pagamento pagamento = entityManager.find(Pagamento.class, preparo.pagamentoId(), LockModeType.PESSIMISTIC_WRITE);
            entityManager.refresh(pagamento);
            if (pagamento.status == StatusPagamento.REEMBOLSADO) return;
            if (pedido.status != StatusPedido.PAGO || !pagamento.reembolsoProcessando)
                throw new ConflitoException("O pedido mudou durante o reembolso. Atualize a página.");
            Usuario admin = usuarios.find("keycloakId", subject).firstResultOptional()
                    .orElseThrow(() -> new NotFoundException("Usuário AuraFit não encontrado."));
            pagamento.status = StatusPagamento.REEMBOLSADO;
            pagamento.reembolsadoEm = agora();
            pagamento.reembolsadoPor = admin;
            pagamento.reembolsoProcessando = false;
            pedido.status = StatusPedido.CANCELADO;
            for (ItemPedido item : pedido.itens) {
                if (item.produto == null) continue;
                Produto produto = entityManager.find(Produto.class, item.produto.getId(), LockModeType.PESSIMISTIC_WRITE);
                if (produto != null) produto.setEstoque(produto.getEstoque() + item.quantidade);
            }
            usosCupom.doPedido(pedidoId).ifPresent(u -> u.status = StatusCupomUso.LIBERADO);
            emails.registrar(TipoEmail.PEDIDO_CANCELADO, pedido.cliente.email, pedido.nomeCliente,
                    new EmailEventos.PedidoCancelado(emails.resumo(pedido), "REEMBOLSADO"));
        });
        return QuarkusTransaction.requiringNew().call(() -> situacaoAdmin(pedidoId));
    }

    private PagamentoDTOs.Situacao situacaoAdmin(long pedidoId) {
        Pedido pedido = entityManager.find(Pedido.class, pedidoId);
        return situacao(pedido, null);
    }

    // ---------------------------------------------------------------- administracao

    /** So no modo demonstracao: o ADMIN marca como pago o boleto pendente do pedido (no sandbox, quem paga e o cliente). */
    public PagamentoDTOs.Situacao aprovarBoletoSimulado(long pedidoId) {
        if (gateway.tipo() != TipoGateway.SIMULADO)
            throw new ConflitoException("A aprovação manual de boleto só existe no modo demonstração.");
        Pagamento boleto = QuarkusTransaction.requiringNew().call(() -> {
            Pedido pedido = pedidoQualquer(pedidoId, false);
            if (pedido.status != StatusPedido.AGUARDANDO_PAGAMENTO)
                throw new ConflitoException("Este pedido não está aguardando pagamento.");
            return pagamentos.ultimo(pedidoId)
                    .filter(p -> p.forma == FormaPagamento.BOLETO && p.status == StatusPagamento.PENDENTE && p.gatewayOrderId != null)
                    .orElseThrow(() -> new ConflitoException("Este pedido não tem boleto aguardando pagamento."));
        });
        GatewayPagamento.Resultado resultado = simulado.aprovarBoleto(boleto.gatewayOrderId);
        QuarkusTransaction.requiringNew().run(() -> aplicar(boleto.id, resultado));
        return QuarkusTransaction.requiringNew().call(() -> situacao(pedidoQualquer(pedidoId, false), null));
    }

    // ---------------------------------------------------------------- jobs

    /** Job: repete a criacao das tentativas sem resposta e consulta as pendentes. Devolve quantas consultou. */
    public int verificarEmAberto() {
        OffsetDateTime agora = agora();
        List<Pagamento> abertos = QuarkusTransaction.requiringNew().call(() -> pagamentos.emAberto(LOTE));
        int consultados = 0;
        for (Pagamento p : abertos) {
            Duration espera = p.status == StatusPagamento.PROCESSANDO ? PROCESSANDO_PARADO : PENDENTE_CONSULTA;
            if (p.atualizadoEm.isAfter(agora.minus(espera))) continue;
            if (atualizar(p.id, p.status, p.gatewayOrderId)) consultados++;
        }
        List<Long> reembolsosPendentes = QuarkusTransaction.requiringNew().call(() -> entityManager.createQuery(
                "select p.id from Pagamento p where p.reembolsoProcessando = true and p.status = :status order by p.atualizadoEm",
                Long.class).setParameter("status", StatusPagamento.APROVADO).setMaxResults(LOTE).getResultList());
        for (Long id : reembolsosPendentes) {
            try { reembolsarAprovacaoTardia(id); }
            catch (RuntimeException e) { LOG.warnf("Reembolso automatico do pagamento %d sera repetido (%s).", id, e.getClass().getSimpleName()); }
        }
        return consultados;
    }

    /** Job: expira os pedidos com a reserva vencida (cancela a cobranca, devolve estoque e cupom). Devolve quantos expirou. */
    public int expirarVencidos() {
        List<Long> vencidos = QuarkusTransaction.requiringNew().call(() -> entityManager.createQuery(
                "select p.id from Pedido p where p.status = :status and p.reservaExpiraEm < :agora order by p.reservaExpiraEm",
                Long.class).setParameter("status", StatusPedido.AGUARDANDO_PAGAMENTO).setParameter("agora", agora())
                .setMaxResults(LOTE).getResultList());
        int expirados = 0;
        for (Long id : vencidos) {
            try {
                if (encerrar(id, StatusPedido.EXPIRADO, null)) expirados++;
            } catch (RuntimeException e) {
                LOG.warnf("Pedido %d não foi expirado agora (%s); nova tentativa no próximo ciclo.", id, e.getClass().getSimpleName());
            }
        }
        return expirados;
    }

    // ---------------------------------------------------------------- nucleo

    /**
     * Consulta o gateway por uma tentativa em aberto e aplica o resultado. PROCESSANDO sem resposta: repete a
     * criacao com a mesma chave. Falha do gateway: so registra (a tentativa fica como esta).
     */
    private boolean atualizar(long pagamentoId, StatusPagamento status, String gatewayOrderId) {
        GatewayPagamento.Resultado resultado;
        try {
            if (status == StatusPagamento.PROCESSANDO || gatewayOrderId == null) {
                GatewayPagamento.NovaCobranca cobranca = QuarkusTransaction.requiringNew().call(() -> cobrancaRepetida(pagamentoId));
                resultado = gateway.criar(cobranca);
            } else {
                resultado = gateway.consultar(gatewayOrderId);
            }
        } catch (RuntimeException e) {
            LOG.warnf("Gateway sem resposta ao consultar o pagamento %d (%s).", pagamentoId, e.getClass().getSimpleName());
            return false;
        }
        QuarkusTransaction.requiringNew().run(() -> aplicar(pagamentoId, resultado));
        reembolsarAprovacaoTardia(pagamentoId);
        return true;
    }

    /** Reconsulta a order no gateway para eventos autenticados; o corpo recebido nunca decide o estado. */
    public void processarWebhook(String orderId) {
        if (orderId == null || orderId.isBlank()) return;
        Pagamento p = QuarkusTransaction.requiringNew().call(() -> pagamentos.find("gatewayOrderId", orderId).firstResult());
        if (p == null || p.gateway != TipoGateway.MERCADO_PAGO) return;
        atualizar(p.id, p.status, p.gatewayOrderId);
    }

    /**
     * Mesma cobranca, com a mesma chave de idempotencia: o gateway devolve a order ja criada. O CPF do boleto
     * nao e gravado: vai o do cadastro (se houver). O token do cartao tambem nao: com a mesma chave, o gateway
     * responde pela cobranca original.
     */
    private GatewayPagamento.NovaCobranca cobrancaRepetida(long pagamentoId) {
        Pagamento p = pagamentos.findById(pagamentoId);
        GatewayPagamento.Cartao cartao = p.forma == FormaPagamento.CARTAO
                ? new GatewayPagamento.Cartao(null, p.bandeira, p.ultimos4, p.parcelas, null) : null;
        return cobranca(p, p.pedido, p.pedido.cliente.cpf, cartao);
    }

    /** Aplica a resposta do gateway (transacao propria; trava o pedido antes do pagamento). Usado tambem pelo webhook. */
    void aplicar(long pagamentoId, GatewayPagamento.Resultado r) {
        Long pedidoId = entityManager.createQuery("select p.pedido.id from Pagamento p where p.id = :id", Long.class)
                .setParameter("id", pagamentoId).getSingleResult();
        Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
        Pagamento pagamento = entityManager.find(Pagamento.class, pagamentoId);
        entityManager.refresh(pagamento);
        aplicar(pedido, pagamento, r);
    }

    private void aplicar(Pedido pedido, Pagamento pagamento, GatewayPagamento.Resultado r) {
        if (r == null || r.status() == null) return;
        OffsetDateTime agora = agora();
        pagamento.atualizadoEm = agora;
        StatusPagamento anterior = pagamento.status;
        if (!anterior.emAberto()) {
            if (r.status() == StatusPagamento.APROVADO
                    && (anterior == StatusPagamento.CANCELADO || anterior == StatusPagamento.EXPIRADO)
                    && (pedido.status == StatusPedido.EXPIRADO || pedido.status == StatusPedido.CANCELADO)) {
                pagamento.status = StatusPagamento.APROVADO;
                pagamento.aprovadoEm = agora;
                LOG.warnf("Pagamento %d aprovado depois do encerramento do pedido %d; iniciando reembolso automatico.",
                        pagamento.id, pedido.getId());
                return;
            }
            if (r.status() != anterior)
                LOG.warnf("Status %s do gateway ignorado: o pagamento %d já está %s.", r.status(), pagamento.id, anterior);
            return;
        }
        if (r.gatewayOrderId() != null) pagamento.gatewayOrderId = cortar(r.gatewayOrderId(), 64);
        if (r.gatewayPaymentId() != null) pagamento.gatewayPaymentId = cortar(r.gatewayPaymentId(), 64);
        if (r.detalhe() != null) pagamento.statusDetalhe = cortar(r.detalhe(), 60);
        if (r.pixCopiaECola() != null && r.pixCopiaECola().length() <= 1000) pagamento.pixCopiaCola = r.pixCopiaECola();
        if (r.boletoUrl() != null && r.boletoUrl().startsWith("https://") && r.boletoUrl().length() <= 500) pagamento.boletoUrl = r.boletoUrl();
        if (r.boletoLinha() != null) pagamento.boletoLinha = cortar(r.boletoLinha(), 80);
        if (r.expiraEm() != null) pagamento.expiraEm = r.expiraEm();
        StatusPagamento novo = r.status();
        if (novo == anterior || novo == StatusPagamento.PROCESSANDO || novo == StatusPagamento.REEMBOLSADO) return;
        pagamento.status = novo;
        boolean aguardando = pedido.status == StatusPedido.AGUARDANDO_PAGAMENTO;
        LOG.infof("Pagamento %d do pedido %d: %s -> %s.", pagamento.id, pedido.getId(), anterior, novo);
        switch (novo) {
            case PENDENTE -> {
                if (aguardando && pagamento.forma != FormaPagamento.CARTAO && pagamento.expiraEm != null)
                    emails.registrar(TipoEmail.PEDIDO_AGUARDANDO_PAGAMENTO, pedido.cliente.email, pedido.nomeCliente,
                            new EmailEventos.AguardandoPagamento(emails.resumo(pedido), pagamento.forma.name(),
                                    pagamento.pixCopiaCola, pagamento.boletoUrl, pagamento.expiraEm));
            }
            case APROVADO -> {
                pagamento.aprovadoEm = agora;
                if (aguardando) {
                    pedido.status = StatusPedido.PAGO;
                    usosCupom.doPedido(pedido.getId()).ifPresent(u -> u.status = StatusCupomUso.CONFIRMADO);
                    emails.registrar(TipoEmail.PAGAMENTO_APROVADO, pedido.cliente.email, pedido.nomeCliente,
                            new EmailEventos.PagamentoAprovado(emails.resumo(pedido), pagamento.forma.name()));
                } else {
                    // O estoque ja voltou: o valor precisa ser devolvido pelo admin (reembolso).
                    LOG.warnf("Pagamento %d aprovado com o pedido %d em %s: precisa de reembolso.",
                            pagamento.id, pedido.getId(), pedido.status);
                }
            }
            case RECUSADO -> {
                pagamento.motivo = cortar(r.motivo() == null || r.motivo().isBlank() ? MOTIVO_PADRAO : r.motivo(), 160);
                if (aguardando) {
                    emails.registrar(TipoEmail.PAGAMENTO_RECUSADO, pedido.cliente.email, pedido.nomeCliente,
                            new EmailEventos.PagamentoRecusado(emails.resumo(pedido), pagamento.forma.name(), pagamento.motivo));
                    if (pedido.tentativasPagamento >= config.maxTentativas()) fecharPedido(pedido, StatusPedido.RECUSADO);
                }
            }
            default -> { /* EXPIRADO ou CANCELADO no gateway: o pedido expira pelo job ou ja foi encerrado. */ }
        }
    }

    /**
     * Cancela (cliente) ou expira (job, clienteId null) um pedido aguardando pagamento: cancela no gateway as
     * cobrancas em aberto e so entao devolve estoque e cupom. Se o gateway disser que ja foi aprovado, aplica a
     * aprovacao no lugar. Devolve false quando o job deve tentar de novo depois.
     */
    private boolean encerrar(long pedidoId, StatusPedido destino, Long clienteId) {
        boolean cliente = clienteId != null;
        List<Pagamento> abertos = QuarkusTransaction.requiringNew().call(() -> {
            Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
            if (pedido == null) throw new NotFoundException(NAO_ENCONTRADO);
            if (pedido.status != StatusPedido.AGUARDANDO_PAGAMENTO) {
                if (cliente) throw new ConflitoException("Só pedidos aguardando pagamento podem ser cancelados.");
                return null;
            }
            if (!cliente && pedido.reservaExpiraEm.isAfter(agora())) return null;
            List<Pagamento> lista = new ArrayList<>(pagamentos.doPedido(pedidoId).stream().filter(p -> p.status.emAberto()).toList());
            if (cliente && lista.stream().anyMatch(p -> p.status == StatusPagamento.PROCESSANDO))
                throw new ConflitoException("Há um pagamento sendo processado. Aguarde alguns segundos e tente de novo.");
            return lista;
        });
        if (abertos == null) return false;
        for (Pagamento p : abertos) {
            String orderId = p.gatewayOrderId;
            if (orderId == null) {
                // Sem resposta do gateway ate agora: descobre a order pela mesma chave antes de cancelar.
                if (!atualizar(p.id, p.status, null)) return false;
                orderId = QuarkusTransaction.requiringNew().call(() -> pagamentos.findById(p.id).gatewayOrderId);
                if (orderId == null) return false;
            }
            GatewayPagamento.Resultado resultado;
            try {
                resultado = gateway.cancelar(orderId, UUID.nameUUIDFromBytes(("cancelar-" + p.idempotencyKey).getBytes(StandardCharsets.UTF_8)));
            } catch (ConflitoException jaAprovado) {
                String id = orderId;
                atualizarComConsulta(p.id, id);
                if (cliente) throw new ConflitoException("O pagamento deste pedido já foi aprovado.");
                return false;
            } catch (RuntimeException e) {
                LOG.warnf("Gateway sem resposta ao cancelar o pagamento %d (%s).", p.id, e.getClass().getSimpleName());
                if (cliente) throw ServicoExternoException.indisponivel("Não foi possível cancelar agora. Tente de novo em alguns minutos.");
                return false;
            }
            QuarkusTransaction.requiringNew().run(() -> aplicar(p.id, resultado));
            reembolsarAprovacaoTardia(p.id);
        }
        return QuarkusTransaction.requiringNew().call(() -> {
            Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
            if (pedido.status != StatusPedido.AGUARDANDO_PAGAMENTO || pagamentos.ativo(pedidoId).isPresent()) {
                if (cliente) throw new ConflitoException("O pagamento deste pedido mudou. Atualize a página.");
                return false;
            }
            fecharPedido(pedido, destino);
            return true;
        });
    }

    private void atualizarComConsulta(long pagamentoId, String orderId) {
        try {
            GatewayPagamento.Resultado r = gateway.consultar(orderId);
            QuarkusTransaction.requiringNew().run(() -> aplicar(pagamentoId, r));
            reembolsarAprovacaoTardia(pagamentoId);
        } catch (RuntimeException e) {
            LOG.warnf("Gateway sem resposta ao consultar o pagamento %d (%s).", pagamentoId, e.getClass().getSimpleName());
        }
    }

    /** Reembolsa aprovacoes tardias depois de EXPIRADO/CANCELADO; chave persistida antes da chamada externa. */
    private void reembolsarAprovacaoTardia(long pagamentoId) {
        Reembolso preparo = QuarkusTransaction.requiringNew().call(() -> {
            Long pedidoId = entityManager.createQuery("select p.pedido.id from Pagamento p where p.id = :id", Long.class)
                    .setParameter("id", pagamentoId).getResultStream().findFirst().orElse(null);
            if (pedidoId == null) return null;
            Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
            Pagamento pagamento = entityManager.find(Pagamento.class, pagamentoId, LockModeType.PESSIMISTIC_WRITE);
            if (pagamento.status != StatusPagamento.APROVADO) return null;
            if (pedido.status != StatusPedido.EXPIRADO && pedido.status != StatusPedido.CANCELADO) return null;
            if (pagamento.gatewayOrderId == null) return null;
            if (pagamento.reembolsoIdempotencyKey == null) pagamento.reembolsoIdempotencyKey = UUID.randomUUID();
            pagamento.reembolsoProcessando = true;
            entityManager.flush();
            return new Reembolso(pagamento.id, pagamento.gatewayOrderId, pagamento.reembolsoIdempotencyKey);
        });
        if (preparo == null) return;
        GatewayPagamento.Resultado resultado;
        try {
            resultado = gateway.reembolsar(preparo.orderId(), preparo.chave());
        } catch (RuntimeException e) {
            LOG.warnf("Gateway sem resposta ao reembolsar aprovacao tardia do pagamento %d (%s).", pagamentoId, e.getClass().getSimpleName());
            return;
        }
        if (resultado == null || resultado.status() != StatusPagamento.REEMBOLSADO) return;
        QuarkusTransaction.requiringNew().run(() -> {
            Long pedidoId = entityManager.createQuery("select p.pedido.id from Pagamento p where p.id = :id", Long.class)
                    .setParameter("id", pagamentoId).getSingleResult();
            Pedido pedido = entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE);
            Pagamento pagamento = entityManager.find(Pagamento.class, pagamentoId, LockModeType.PESSIMISTIC_WRITE);
            if (pagamento.status != StatusPagamento.APROVADO
                    || (pedido.status != StatusPedido.EXPIRADO && pedido.status != StatusPedido.CANCELADO)) return;
            pagamento.status = StatusPagamento.REEMBOLSADO;
            pagamento.reembolsadoEm = agora();
            pagamento.reembolsoProcessando = false;
            emails.registrar(TipoEmail.PEDIDO_CANCELADO, pedido.cliente.email, pedido.nomeCliente,
                    new EmailEventos.PedidoCancelado(emails.resumo(pedido), "REEMBOLSO_AUTOMATICO"));
        });
    }

    /** Pedido travado: novo status final, estoque de volta, cupom liberado e e-mail (expirado/cancelado). */
    private void fecharPedido(Pedido pedido, StatusPedido destino) {
        pedido.status = destino;
        for (ItemPedido item : pedido.itens) {
            if (item.produto == null) continue;
            Produto produto = entityManager.find(Produto.class, item.produto.getId(), LockModeType.PESSIMISTIC_WRITE);
            if (produto != null) produto.setEstoque(produto.getEstoque() + item.quantidade);
        }
        usosCupom.doPedido(pedido.getId()).filter(u -> u.status == StatusCupomUso.RESERVADO)
                .ifPresent(u -> u.status = StatusCupomUso.LIBERADO);
        LOG.infof("Pedido %d %s: estoque devolvido.", pedido.getId(), destino);
        if (destino == StatusPedido.EXPIRADO || destino == StatusPedido.CANCELADO)
            emails.registrar(TipoEmail.PEDIDO_CANCELADO, pedido.cliente.email, pedido.nomeCliente,
                    new EmailEventos.PedidoCancelado(emails.resumo(pedido), destino.name()));
    }

    // ---------------------------------------------------------------- apoio

    private PagamentoDTOs.Situacao situacao(Pedido pedido, String pixQrBase64) {
        Pagamento ultimo = pagamentos.ultimo(pedido.getId()).orElse(null);
        PagamentoDTOs.Pagamento dto = ultimo == null ? null : new PagamentoDTOs.Pagamento(ultimo.id, ultimo.gateway,
                ultimo.forma, ultimo.status, ultimo.valor, ultimo.parcelas, ultimo.bandeira, ultimo.ultimos4,
                ultimo.status.emAberto() ? ultimo.pixCopiaCola : null,
                ultimo.status.emAberto() ? pixQrBase64 : null,
                ultimo.status.emAberto() ? ultimo.boletoUrl : null,
                ultimo.status.emAberto() ? ultimo.boletoLinha : null,
                ultimo.expiraEm, ultimo.motivo, ultimo.criadoEm, ultimo.aprovadoEm,
                ultimo.reembolsadoEm, ultimo.reembolsadoPor == null ? null : ultimo.reembolsadoPor.nome);
        int restantes = pedido.status == StatusPedido.AGUARDANDO_PAGAMENTO
                ? Math.max(0, config.maxTentativas() - pedido.tentativasPagamento) : 0;
        return new PagamentoDTOs.Situacao(pedido.getId(), pedido.status, pedido.total, pedido.reservaExpiraEm,
                restantes, gateway.tipo() == TipoGateway.SIMULADO, dto);
    }

    private Pedido pedidoDoCliente(long pedidoId, String subject, boolean travar) {
        Usuario usuario = usuarios.find("keycloakId", subject).firstResultOptional()
                .orElseThrow(() -> new NotFoundException("Usuário AuraFit não encontrado."));
        Pedido pedido = pedidoQualquer(pedidoId, travar);
        if (usuario.cliente == null || !usuario.cliente.getId().equals(pedido.cliente.getId()))
            throw new NotFoundException(NAO_ENCONTRADO);
        return pedido;
    }

    private Pedido pedidoQualquer(long pedidoId, boolean travar) {
        Pedido pedido = travar ? entityManager.find(Pedido.class, pedidoId, LockModeType.PESSIMISTIC_WRITE)
                : entityManager.find(Pedido.class, pedidoId);
        if (pedido == null) throw new NotFoundException(NAO_ENCONTRADO);
        return pedido;
    }

    private static String subject(SecurityContext context) {
        return context.getUserPrincipal() == null ? null : context.getUserPrincipal().getName();
    }

    private static String cortar(String valor, int max) {
        return valor.length() <= max ? valor : valor.substring(0, max);
    }
}
