package br.unitins.tp2.service;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.dto.ClienteRequestDTO;
import br.unitins.tp2.dto.PagamentoDTOs;
import br.unitins.tp2.dto.PedidoDTOs;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.UnprocessableException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.Cupom;
import br.unitins.tp2.model.CupomUso;
import br.unitins.tp2.model.EmailOutbox;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.Pagamento;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusCupomUso;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoCupom;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.model.TipoEntrega;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.CategoriaRepository;
import io.quarkus.arc.ClientProxy;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.SecurityContext;

/**
 * Fluxo de pagamento com o gateway simulado (Fase 2.6): Pix, cartao de teste, boleto, tentativas, expiracao,
 * cancelamento, cupom e concorrencia. Sem @TestTransaction: o servico usa transacoes proprias.
 */
@QuarkusTest
class PagamentoServiceTest {
    @Inject PagamentoService service;
    @Inject DashboardService dashboard;
    @Inject PedidoService pedidos;
    @Inject GatewaySimulado simulado;
    @Inject ClienteService clienteService;
    @Inject CategoriaRepository categorias;
    @Inject EntityManager em;
    @Inject ObjectMapper json;

    @AfterEach
    void relogioReal() {
        servico().relogio = Clock.systemUTC();
        gateway().relogio = Clock.systemUTC();
    }

    // ---------------------------------------------------------------- Pix

    @Test
    void pixComCupomFicaPendenteMandaEmailEAprovaPeloJob() {
        Fixture f = fixture(5);
        String codigo = cupom(TipoCupom.PERCENTUAL, "10", null, null);
        var pedido = comprar(f, 2, codigo);
        assertEquals(new BigDecimal("200.00"), pedido.subtotal());
        assertEquals(new BigDecimal("20.00"), pedido.desconto());
        assertEquals(codigo, pedido.cupomCodigo());
        assertEquals(0, pedido.total().compareTo(new BigDecimal("180.00").add(pedido.frete())));
        assertEquals(StatusCupomUso.RESERVADO, uso(pedido.id()).status);

        var sit = service.pagar(pedido.id(), pix(), ctx(f));
        assertEquals(StatusPagamento.PENDENTE, sit.pagamento().status());
        assertEquals(FormaPagamento.PIX, sit.pagamento().forma());
        assertNotNull(sit.pagamento().pixCopiaECola());
        assertEquals(0, sit.pagamento().valor().compareTo(pedido.total()), "valor cobrado = total do pedido");
        assertTrue(sit.demonstracao());
        assertEquals(2, sit.tentativasRestantes());
        assertFalse(sit.reservaExpiraEm().isBefore(pedido.reservaExpiraEm()));
        var aguardando = emails(f, TipoEmail.PEDIDO_AGUARDANDO_PAGAMENTO);
        assertEquals(1, aguardando.size());
        assertTrue(aguardando.get(0).payload.contains(codigo), "cupom no resumo do e-mail");
        assertTrue(aguardando.get(0).payload.contains("20.00") || aguardando.get(0).payload.contains("20.0"));

        var duplicado = assertThrows(ConflitoException.class, () -> service.pagar(pedido.id(), pix(), ctx(f)));
        assertTrue(duplicado.getMessage().startsWith("Já existe um pagamento em andamento"));

        avancar(Duration.ofMinutes(2)); // o simulado aprova o Pix depois de alguns segundos
        assertTrue(service.verificarEmAberto() >= 1);
        var pago = situacao(f, pedido.id());
        assertEquals(StatusPedido.PAGO, pago.statusPedido());
        assertEquals(StatusPagamento.APROVADO, pago.pagamento().status());
        assertNotNull(pago.pagamento().aprovadoEm());
        assertNull(pago.pagamento().pixCopiaECola(), "Pix some depois de pago");
        assertEquals(StatusCupomUso.CONFIRMADO, uso(pedido.id()).status);
        assertEquals(1, emails(f, TipoEmail.PAGAMENTO_APROVADO).size());
        assertEquals("Este pedido não está aguardando pagamento.",
                assertThrows(ConflitoException.class, () -> service.pagar(pedido.id(), pix(), ctx(f))).getMessage());
    }

    // ---------------------------------------------------------------- cartao

    @Test
    void cartaoRecusadoGastaTentativasEAUltimaDevolveEstoqueECupom() {
        Fixture f = fixture(3);
        String codigo = cupom(TipoCupom.VALOR_FIXO, "10", "50", null);
        var pedido = comprar(f, 1, codigo);
        assertEquals(2, estoque(f));

        var r1 = service.pagar(pedido.id(), cartao("master", "3311", 1, "OTHE"), ctx(f));
        assertEquals(StatusPagamento.RECUSADO, r1.pagamento().status());
        assertEquals("O pagamento foi recusado pelo emissor do cartão.", r1.pagamento().motivo());
        assertEquals(StatusPedido.AGUARDANDO_PAGAMENTO, r1.statusPedido());
        assertEquals(2, r1.tentativasRestantes());
        assertEquals(1, emails(f, TipoEmail.PAGAMENTO_RECUSADO).size());

        // Cartao fora da lista de teste: recusado no modo demonstracao.
        var r2 = service.pagar(pedido.id(), cartao("visa", "1111", 1, "APRO"), ctx(f));
        assertEquals(GatewaySimulado.CARTAO_FORA_DO_TESTE, r2.pagamento().motivo());

        // Parcelas acima do limite: 400 sem gastar tentativa.
        var parcelas = assertThrows(ValidationException.class,
                () -> service.pagar(pedido.id(), cartao("master", "3311", 7, "APRO"), ctx(f)));
        assertEquals("parcelas", parcelas.getFieldErrors().getFirst().field);
        assertEquals(1, situacao(f, pedido.id()).tentativasRestantes());

        var r3 = service.pagar(pedido.id(), cartao("master", "3311", 1, "FUND"), ctx(f));
        assertEquals(StatusPedido.RECUSADO, r3.statusPedido());
        assertEquals(0, r3.tentativasRestantes());
        assertEquals(3, estoque(f), "estoque devolvido");
        assertEquals(StatusCupomUso.LIBERADO, uso(pedido.id()).status);
        assertEquals("Este pedido não está aguardando pagamento.",
                assertThrows(ConflitoException.class, () -> service.pagar(pedido.id(), pix(), ctx(f))).getMessage());
    }

    @Test
    void cartaoDeTesteAprovaNaHoraEGuardaSoBandeiraEFinal() {
        Fixture f = fixture(3);
        var pedido = comprar(f, 1, null);
        var sit = service.pagar(pedido.id(), cartao("master", "3311", 2, "APRO"), ctx(f));
        assertEquals(StatusPedido.PAGO, sit.statusPedido());
        assertEquals(StatusPagamento.APROVADO, sit.pagamento().status());
        assertEquals("master", sit.pagamento().bandeira());
        assertEquals("3311", sit.pagamento().ultimos4());
        assertEquals(2, sit.pagamento().parcelas());
        assertEquals(0, emails(f, TipoEmail.PEDIDO_AGUARDANDO_PAGAMENTO).size());
        assertEquals(1, emails(f, TipoEmail.PAGAMENTO_APROVADO).size());
        String linha = QuarkusTransaction.requiringNew().call(() -> (String) em.createNativeQuery(
                "select row_to_json(p)::text from pagamento p where pedido_id = :id").setParameter("id", pedido.id()).getSingleResult());
        assertFalse(linha.contains("token-de-teste"), "token do cartao nunca e gravado");
        emails(f, null).forEach(e -> assertFalse(e.payload.contains("token-de-teste")));
    }

    // ---------------------------------------------------------------- boleto e CPF

    @Test
    void boletoPedeCpfValidoQueNaoApareceEmLogOutboxOuBancoEAdminAprovaNaDemonstracao() throws Exception {
        Fixture f = fixture(3);
        var pedido = comprar(f, 1, null);
        String cpf = cpfFicticio();
        Captura captura = new Captura();
        java.util.logging.Logger raiz = java.util.logging.Logger.getLogger("");
        raiz.addHandler(captura);
        PagamentoDTOs.Situacao sit;
        try {
            assertEquals("cpf", assertThrows(ValidationException.class,
                    () -> service.pagar(pedido.id(), boleto(null), ctx(f))).getFieldErrors().getFirst().field);
            assertEquals("cpf", assertThrows(ValidationException.class,
                    () -> service.pagar(pedido.id(), boleto("12345678900"), ctx(f))).getFieldErrors().getFirst().field);
            sit = service.pagar(pedido.id(), boleto(cpf), ctx(f));
            service.aprovarBoletoSimulado(pedido.id());
        } finally {
            raiz.removeHandler(captura);
        }
        assertEquals(StatusPagamento.PENDENTE, sit.pagamento().status());
        assertNotNull(sit.pagamento().boletoLinha());
        // Reserva = vencimento do boleto (3 dias) + compensacao (3 dias).
        assertTrue(sit.reservaExpiraEm().isAfter(OffsetDateTime.now().plusDays(5)));
        assertFalse(captura.linhas.isEmpty(), "o fluxo registra logs (com ids)");
        captura.linhas.forEach(l -> assertFalse(l.contains(cpf), "CPF no log: " + l));
        assertFalse(json.writeValueAsString(sit).contains(cpf));
        emails(f, null).forEach(e -> assertFalse(e.payload.contains(cpf), "CPF no outbox"));
        String banco = QuarkusTransaction.requiringNew().call(() -> (String) em.createNativeQuery(
                "select (select string_agg(row_to_json(p)::text, '') from pagamento p where pedido_id = :id)"
                        + " || (select row_to_json(o)::text from pedido o where id = :id)")
                .setParameter("id", pedido.id()).getSingleResult());
        assertFalse(banco.contains(cpf), "CPF nao e gravado");

        var pago = situacao(f, pedido.id());
        assertEquals(StatusPedido.PAGO, pago.statusPedido());
        assertEquals(StatusPagamento.APROVADO, pago.pagamento().status());
        assertEquals("Este pedido não está aguardando pagamento.",
                assertThrows(ConflitoException.class, () -> service.aprovarBoletoSimulado(pedido.id())).getMessage());
    }

    // ---------------------------------------------------------------- expiracao e cancelamento

    @Test
    void expiracaoCancelaOBoletoDevolveEstoqueELiberaAVagaDoCupom() {
        Fixture f1 = fixture(5);
        Fixture f2 = fixture(5);
        String codigo = cupom(TipoCupom.PERCENTUAL, "5", null, 1);
        var comBoleto = comprar(f1, 1, codigo);
        assertEquals("Este cupom esgotou.", assertThrows(UnprocessableException.class,
                () -> comprar(f2, 1, codigo)).getResponse().getEntity());
        service.pagar(comBoleto.id(), boleto(cpfFicticio()), ctx(f1));
        var semPagamento = comprar(f1, 1, null);
        assertEquals(3, estoque(f1));

        service.expirarVencidos();
        assertEquals(StatusPedido.AGUARDANDO_PAGAMENTO, situacao(f1, semPagamento.id()).statusPedido(), "nada vence antes da reserva");
        avancar(Duration.ofDays(7));
        service.expirarVencidos();

        var expirado = situacao(f1, comBoleto.id());
        assertEquals(StatusPedido.EXPIRADO, expirado.statusPedido());
        assertEquals(StatusPagamento.CANCELADO, expirado.pagamento().status(), "boleto cancelado no gateway");
        assertEquals(StatusPedido.EXPIRADO, situacao(f1, semPagamento.id()).statusPedido());
        assertEquals(5, estoque(f1), "estoque das duas reservas devolvido");
        assertEquals(StatusCupomUso.LIBERADO, uso(comBoleto.id()).status);
        var cancelados = emails(f1, TipoEmail.PEDIDO_CANCELADO);
        assertEquals(2, cancelados.size());
        assertTrue(cancelados.get(0).payload.contains("EXPIRADO"));
        relogioReal();
        assertEquals(new BigDecimal("5.00"), comprar(f2, 1, codigo).desconto(), "a vaga do cupom voltou");
    }

    @Test
    void pixAprovadoNoGatewayVenceAExpiracao() {
        Fixture f = fixture(2);
        var pedido = comprar(f, 1, null);
        service.pagar(pedido.id(), pix(), ctx(f));
        avancar(Duration.ofMinutes(40)); // reserva vencida, mas o simulado ja aprovou o Pix
        service.expirarVencidos();
        assertEquals(StatusPedido.PAGO, situacao(f, pedido.id()).statusPedido());
        assertEquals(1, estoque(f), "pedido pago nao devolve estoque");
        assertEquals(0, emails(f, TipoEmail.PEDIDO_CANCELADO).size());
    }

    @Test
    void clienteCancelaPedidoAguardandoPagamento() {
        Fixture f = fixture(4);
        Fixture outro = fixture(1);
        var pedido = comprar(f, 2, null);
        service.pagar(pedido.id(), boleto(cpfFicticio()), ctx(f));
        assertThrows(NotFoundException.class, () -> service.cancelar(pedido.id(), ctx(outro)));
        var sit = service.cancelar(pedido.id(), ctx(f));
        assertEquals(StatusPedido.CANCELADO, sit.statusPedido());
        assertEquals(StatusPagamento.CANCELADO, sit.pagamento().status());
        assertEquals(4, estoque(f));
        var cancelado = emails(f, TipoEmail.PEDIDO_CANCELADO);
        assertEquals(1, cancelado.size());
        assertTrue(cancelado.get(0).payload.contains("\"CANCELADO\""));
        assertEquals("Só pedidos aguardando pagamento podem ser cancelados.",
                assertThrows(ConflitoException.class, () -> service.cancelar(pedido.id(), ctx(f))).getMessage());
    }

    @Test
    void adminReembolsaUmaVezDevolveEstoqueELiberaCupom() {
        Fixture f = fixture(4);
        String codigo = cupom(TipoCupom.PERCENTUAL, "5", null, null);
        var pedido = comprar(f, 2, codigo);
        service.pagar(pedido.id(), cartao("master", "3311", 1, "APRO Maria Teste"), ctx(f));
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario admin = em.createQuery("from Usuario where keycloakId = :s", Usuario.class)
                    .setParameter("s", f.subject).getSingleResult();
            admin.perfis.add(Perfil.ADMIN);
        });

        var reembolsado = service.reembolsar(pedido.id(), adminCtx(f));
        assertEquals(StatusPedido.CANCELADO, reembolsado.statusPedido());
        assertEquals(StatusPagamento.REEMBOLSADO, reembolsado.pagamento().status());
        assertNotNull(reembolsado.pagamento().reembolsadoEm());
        assertEquals("Cliente Pagamento Teste", reembolsado.pagamento().reembolsadoPor());
        assertEquals(4, estoque(f));
        assertEquals(StatusCupomUso.LIBERADO, uso(pedido.id()).status);
        assertEquals(1, emails(f, TipoEmail.PEDIDO_CANCELADO).size());
        assertTrue(emails(f, TipoEmail.PEDIDO_CANCELADO).get(0).payload.contains("REEMBOLSADO"));
        assertThrows(ConflitoException.class, () -> service.reembolsar(pedido.id(), adminCtx(f)));
        assertEquals(4, estoque(f), "repetir não devolve o estoque novamente");
        assertEquals(1, emails(f, TipoEmail.PEDIDO_CANCELADO).size(), "repetir não duplica o e-mail");
    }

    @Test
    void dashboardContaVendaAprovadaEListaPedidoMaisRecente() {
        var antes = dashboard.obter();
        Fixture f = fixture(3);
        var pedido = comprar(f, 1, null);
        service.pagar(pedido.id(), cartao("master", "3311", 1, "APRO Maria Teste"), ctx(f));
        var depois = dashboard.obter();
        assertEquals(antes.pedidosHoje() + 1, depois.pedidosHoje());
        assertEquals(antes.pedidosMes() + 1, depois.pedidosMes());
        assertTrue(depois.vendasHoje().compareTo(antes.vendasHoje()) > 0);
        assertTrue(depois.ultimosPedidos().stream().anyMatch(p -> p.id() == pedido.id()));
    }

    // ---------------------------------------------------------------- concorrencia

    @Test
    void cupomComUmaVagaEmPedidosSimultaneosSoUmLeva() throws Exception {
        Fixture f1 = fixture(5);
        Fixture f2 = fixture(5);
        String codigo = cupom(TipoCupom.PERCENTUAL, "10", null, 1);
        List<Boolean> resultados = emParalelo(
                () -> tenta(() -> comprar(f1, 1, codigo)),
                () -> tenta(() -> comprar(f2, 1, codigo)));
        assertEquals(1, resultados.stream().filter(b -> b).count());
        long usos = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "select count(u) from CupomUso u where u.cupom.codigo = :c", Long.class).setParameter("c", codigo).getSingleResult());
        assertEquals(1, usos);
    }

    @Test
    void duasAbasPagandoOMesmoPedidoSoUmaCobranca() throws Exception {
        Fixture f = fixture(2);
        var pedido = comprar(f, 1, null);
        List<Boolean> resultados = emParalelo(
                () -> tenta(() -> service.pagar(pedido.id(), pix(), ctx(f))),
                () -> tenta(() -> service.pagar(pedido.id(), pix(), ctx(f))));
        assertEquals(1, resultados.stream().filter(b -> b).count());
        long tentativas = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "select count(p) from Pagamento p where p.pedido.id = :id", Long.class).setParameter("id", pedido.id()).getSingleResult());
        assertEquals(1, tentativas);
    }

    // ---------------------------------------------------------------- API

    static final String SUBJECT_REST = "cliente-pagamento-rest";

    @Test
    @TestSecurity(user = SUBJECT_REST, roles = "CLIENTE")
    void apiDePagamentoValidaEntradaERespondeEmProblemJson() {
        Fixture usado = QuarkusTransaction.requiringNew().call(() -> criarFixture(SUBJECT_REST, 5));
        long id = comprar(usado, 1, null).id();
        given().contentType("application/json").body("{\"forma\":\"BOLETO\",\"cpf\":\"123\"}")
                .post("/pedidos/" + id + "/pagamentos").then().statusCode(400).contentType("application/problem+json")
                .body("errors[0].field", is("cpf"));
        given().contentType("application/json").body("{}")
                .post("/pedidos/" + id + "/pagamentos").then().statusCode(400);
        given().contentType("application/json").body("{\"forma\":\"PIX\"}")
                .post("/pedidos/" + id + "/pagamentos").then().statusCode(200)
                .body("pagamento.status", is("PENDENTE")).body("pagamento.pixCopiaECola", notNullValue())
                .body("demonstracao", is(true));
        given().contentType("application/json").body("{\"forma\":\"PIX\"}")
                .post("/pedidos/" + id + "/pagamentos").then().statusCode(409).contentType("application/problem+json");
        given().get("/pedidos/" + id + "/pagamento").then().statusCode(200).body("statusPedido", is("AGUARDANDO_PAGAMENTO"));
        given().contentType("application/json").post("/pedidos/" + id + "/pagamento/aprovar-boleto").then().statusCode(403);
        given().get("/pedidos/999999999/pagamento").then().statusCode(404);
    }

    @Test
    void pagamentoExigeAutenticacao() {
        given().contentType("application/json").body("{\"forma\":\"PIX\"}").post("/pedidos/1/pagamentos").then().statusCode(401);
        given().get("/pedidos/1/pagamento").then().statusCode(401);
    }

    // ---------------------------------------------------------------- apoio

    private static PagamentoDTOs.PagarRequest pix() { return new PagamentoDTOs.PagarRequest(FormaPagamento.PIX, null, null); }

    private static PagamentoDTOs.PagarRequest boleto(String cpf) { return new PagamentoDTOs.PagarRequest(FormaPagamento.BOLETO, cpf, null); }

    private static PagamentoDTOs.PagarRequest cartao(String bandeira, String ultimos4, int parcelas, String titular) {
        return new PagamentoDTOs.PagarRequest(FormaPagamento.CARTAO, null,
                new PagamentoDTOs.CartaoRequest("token-de-teste", bandeira, ultimos4, parcelas, titular));
    }

    private PedidoDTOs.Response comprar(Fixture f, int quantidade, String cupom) {
        return pedidos.create(new PedidoDTOs.CreateRequest(TipoEntrega.NORMAL,
                List.of(new PedidoDTOs.ItemRequest(f.produtoId, quantidade)), cupom), ctx(f));
    }

    private PagamentoDTOs.Situacao situacao(Fixture f, long pedidoId) {
        return QuarkusTransaction.requiringNew().call(() -> service.situacao(pedidoId, ctx(f)));
    }

    private int estoque(Fixture f) {
        return QuarkusTransaction.requiringNew().call(() -> em.find(Produto.class, f.produtoId).getEstoque());
    }

    private CupomUso uso(long pedidoId) {
        return QuarkusTransaction.requiringNew().call(() -> em.createQuery("from CupomUso where pedido.id = :id", CupomUso.class)
                .setParameter("id", pedidoId).getSingleResult());
    }

    private List<EmailOutbox> emails(Fixture f, TipoEmail tipo) {
        return QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "from EmailOutbox where destinatario = :d order by id", EmailOutbox.class)
                .setParameter("d", f.email.toLowerCase()).getResultList().stream()
                .filter(e -> tipo == null || e.tipo == tipo).toList());
    }

    private String cupom(TipoCupom tipo, String valor, String minimo, Integer limiteTotal) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Cupom c = new Cupom();
            c.codigo = "PAG" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            c.tipo = tipo;
            c.valor = new BigDecimal(valor);
            c.valorMinimo = minimo == null ? null : new BigDecimal(minimo);
            c.limiteTotal = limiteTotal;
            em.persist(c);
            return c.codigo;
        });
    }

    private Fixture fixture(int estoque) {
        return QuarkusTransaction.requiringNew().call(() -> criarFixture(UUID.randomUUID().toString(), estoque));
    }

    private Fixture criarFixture(String subject, int estoque) {
        String email = "pagamento." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Cliente cliente = clienteService.create(new ClienteRequestDTO("Cliente Pagamento Teste", email, "63999999999",
                "01001000", "Rua de Teste", "Centro", "10", null, null, null, true, List.of("63999999999")));
        Usuario usuario = new Usuario();
        usuario.nome = cliente.nome; usuario.email = cliente.email; usuario.ativo = true;
        usuario.keycloakId = subject; usuario.cliente = cliente; usuario.perfis.add(Perfil.CLIENTE);
        em.persist(usuario);
        return novoProduto(subject, estoque);
    }

    private Fixture novoProduto(String subject, int estoque) {
        Usuario usuario = em.createQuery("from Usuario where keycloakId = :s", Usuario.class).setParameter("s", subject).getSingleResult();
        Produto produto = new Produto();
        produto.setNome("Whey Teste Pagamento " + UUID.randomUUID().toString().substring(0, 8));
        produto.setSku("PAG-" + UUID.randomUUID().toString().substring(0, 8));
        produto.setPreco(new BigDecimal("100.00"));
        produto.setEstoque(estoque);
        produto.setAtivo(true);
        produto.setPesoGramas(900);
        produto.setCategoria(categorias.findAll().firstResult());
        em.persist(produto);
        em.flush();
        return new Fixture(subject, usuario.cliente.email, produto.getId());
    }

    private record Fixture(String subject, String email, long produtoId) {}

    private static SecurityContext ctx(Fixture f) {
        return new SecurityContext() {
            private final Principal principal = () -> f.subject;
            @Override public Principal getUserPrincipal() { return principal; }
            @Override public boolean isUserInRole(String role) { return "CLIENTE".equals(role); }
            @Override public boolean isSecure() { return true; }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        };
    }

    private static SecurityContext adminCtx(Fixture f) {
        return new SecurityContext() {
            private final Principal principal = () -> f.subject;
            @Override public Principal getUserPrincipal() { return principal; }
            @Override public boolean isUserInRole(String role) { return "ADMIN".equals(role); }
            @Override public boolean isSecure() { return true; }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        };
    }

    private PagamentoService servico() { return ClientProxy.unwrap(service); }

    private GatewaySimulado gateway() { return ClientProxy.unwrap(simulado); }

    private void avancar(Duration quanto) {
        Clock relogio = Clock.offset(Clock.systemUTC(), quanto);
        servico().relogio = relogio;
        gateway().relogio = relogio;
    }

    private static boolean tenta(Runnable acao) {
        try {
            acao.run();
            return true;
        } catch (ConflitoException | UnprocessableException esperado) {
            return false;
        }
    }

    @SafeVarargs
    private static List<Boolean> emParalelo(Callable<Boolean>... tarefas) throws Exception {
        var executor = Executors.newFixedThreadPool(tarefas.length);
        var largada = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futuros = new ArrayList<>();
            for (Callable<Boolean> t : tarefas) futuros.add(executor.submit(() -> { largada.await(); return t.call(); }));
            largada.countDown();
            List<Boolean> resultados = new ArrayList<>();
            for (Future<Boolean> futuro : futuros) resultados.add(futuro.get(30, TimeUnit.SECONDS));
            return resultados;
        } finally {
            executor.shutdownNow();
        }
    }

    /** CPF ficticio com digitos verificadores validos (gerado a cada teste; nunca gravado). */
    static String cpfFicticio() {
        int[] d = new int[11];
        do {
            for (int i = 0; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        } while (Arrays.stream(d, 0, 9).distinct().count() == 1);
        for (int pos = 9; pos <= 10; pos++) {
            int soma = 0;
            for (int i = 0; i < pos; i++) soma += d[i] * (pos + 1 - i);
            int resto = (soma * 10) % 11;
            d[pos] = resto == 10 ? 0 : resto;
        }
        StringBuilder sb = new StringBuilder();
        for (int x : d) sb.append(x);
        assertTrue(Cpf.valido(sb.toString()));
        return sb.toString();
    }

    /** Guarda todas as mensagens de log (ja formatadas) enquanto estiver instalada. */
    static final class Captura extends Handler {
        final List<String> linhas = new CopyOnWriteArrayList<>();

        @Override public void publish(LogRecord r) {
            String texto = r instanceof ExtLogRecord e ? e.getFormattedMessage() : r.getMessage();
            linhas.add(texto + " " + Arrays.toString(r.getParameters()) + (r.getThrown() == null ? "" : " " + r.getThrown()));
        }
        @Override public void flush() {}
        @Override public void close() {}
    }
}
