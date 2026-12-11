package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import br.unitins.tp2.dto.PedidoDTOs;
import br.unitins.tp2.dto.ClienteRequestDTO;
import br.unitins.tp2.model.Categoria;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.Marca;
import br.unitins.tp2.model.ItemPedido;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.TipoEntrega;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.CategoriaRepository;
import br.unitins.tp2.repository.MunicipioRepository;
import br.unitins.tp2.repository.PedidoRepository;
import br.unitins.tp2.repository.ProdutoRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import br.unitins.tp2.service.ClienteService;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.TestTransaction;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.core.SecurityContext;

@QuarkusTest
class PedidoServiceTest {
    @Inject PedidoService service;
    @Inject UsuarioRepository usuarios;
    @Inject ProdutoRepository produtos;
    @Inject PedidoRepository pedidos;
    @Inject CategoriaRepository categorias;
    @Inject MunicipioRepository municipios;
    @Inject EntityManager em;
    @Inject ClienteService clienteService;

    @Test @TestTransaction
    void criaPedidoComSnapshotsBaixaEstoqueEAtualizaStatusSemDuplicar() {
        Fixture fixture = fixture(10);
        var created = service.create(new PedidoDTOs.CreateRequest(TipoEntrega.RAPIDA,
                List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), 2)), null), context(fixture.subject));
        assertEquals(new BigDecimal("29.90"), created.frete());
        assertEquals(new BigDecimal("229.90"), created.total());
        assertEquals(fixture.cliente.nome, created.nomeCliente());
        assertTrue(created.itens().getFirst().nomeProduto().startsWith("Chocolate snapshot"));
        assertEquals(8, fixture.produto.getEstoque());
        assertNull(created.dataEnvio());
        // Fase 2.6: nasce aguardando pagamento, com a reserva do estoque; so pedido pago pode ser enviado.
        assertEquals("AGUARDANDO_PAGAMENTO", created.status().name());
        assertNotNull(created.reservaExpiraEm());
        assertEquals(new BigDecimal("200.00"), created.subtotal());
        assertEquals(0, BigDecimal.ZERO.compareTo(created.desconto()));
        var naoPago = assertThrows(br.unitins.tp2.exception.ConflitoException.class, () -> service.markSent(created.id()));
        assertEquals("Só pedidos pagos podem ser enviados.", naoPago.getMessage());
        pago(created.id());
        var sent = service.markSent(created.id());
        assertEquals("ENVIADO", sent.status().name());
        assertNotNull(sent.dataEnvio());
        var erro = assertThrows(br.unitins.tp2.exception.ConflitoException.class, () -> service.markSent(created.id()));
        assertEquals("Este pedido já foi marcado como enviado.", erro.getMessage());
    }

    @Test @TestTransaction
    void listaDoAdminFiltraPorPeriodoNoFusoDeSaoPauloTipoAtrasadosEOrdena() {
        Fixture fixture = fixture(10);
        String nome = "Filtro " + fixture.subject.substring(0, 8);
        java.time.ZoneId sp = java.time.ZoneId.of("America/Sao_Paulo");
        LocalDate hoje = LocalDate.now(sp);
        // 23h de 09/01 em Sao Paulo = 02h de 10/01 em UTC: deve contar como dia 09.
        Pedido noite = ajustar(comprar(fixture, 1), nome, java.time.OffsetDateTime.parse("2026-01-10T02:00:00Z"), hoje.minusDays(1));
        Pedido dia10 = ajustar(comprar(fixture, 2), nome, java.time.LocalDateTime.parse("2026-01-10T12:00").atZone(sp).toOffsetDateTime(), hoje.plusDays(3));
        dia10.tipoEntrega = TipoEntrega.RAPIDA;
        Pedido enviado = ajustar(comprar(fixture, 3), nome, java.time.LocalDateTime.parse("2026-01-12T09:00").atZone(sp).toOffsetDateTime(), hoje.minusDays(5));
        em.flush();
        service.markSent(enviado.getId());

        assertEquals(List.of(dia10.getId()), ids(filtro(nome, LocalDate.parse("2026-01-10"), LocalDate.parse("2026-01-10"), null, false, "dataHora", "desc")));
        assertEquals(List.of(noite.getId()), ids(filtro(nome, null, LocalDate.parse("2026-01-09"), null, false, "dataHora", "desc")));
        assertEquals(List.of(dia10.getId()), ids(filtro(nome, null, null, TipoEntrega.RAPIDA, false, "dataHora", "desc")));
        // Atrasado = pendente com prazo vencido; o enviado com prazo vencido nao entra.
        assertEquals(List.of(noite.getId()), ids(filtro(nome, null, null, null, true, "dataHora", "desc")));
        assertEquals(List.of(enviado.getId(), dia10.getId(), noite.getId()), ids(filtro(nome, null, null, null, false, "dataHora", "desc")));
        assertEquals(List.of(noite.getId(), dia10.getId(), enviado.getId()), ids(filtro(nome, null, null, null, false, "total", "asc")));
        assertEquals(List.of(enviado.getId(), noite.getId(), dia10.getId()), ids(filtro(nome, null, null, null, false, "prazoEntrega", "asc")));
        // Busca pelo numero do pedido.
        assertEquals(List.of(dia10.getId()), ids(service.list(new PedidoDTOs.Filtro(null, String.valueOf(dia10.getId()), null, null, null, false, null, null), 0, 10)));
        assertEquals(List.of(dia10.getId()), ids(service.list(new PedidoDTOs.Filtro(null, "#" + dia10.getId(), null, null, null, false, null, null), 0, 10)));

        var erro = assertThrows(br.unitins.tp2.exception.ValidationException.class,
                () -> filtro(nome, LocalDate.parse("2026-01-11"), LocalDate.parse("2026-01-10"), null, false, "dataHora", "desc"));
        assertEquals("ate", erro.getFieldErrors().getFirst().field);
    }

    @Test @TestTransaction
    void resumoContaPendentesAtrasadosEEnviadosHoje() {
        var antes = service.resumo();
        Fixture fixture = fixture(10);
        LocalDate hoje = LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        Pedido atrasado = ajustar(comprar(fixture, 1), "Resumo " + fixture.subject.substring(0, 8), java.time.OffsetDateTime.now(), hoje.minusDays(1));
        ajustar(comprar(fixture, 1), "Resumo " + fixture.subject.substring(0, 8), java.time.OffsetDateTime.now(), hoje);
        em.flush();
        var depois = service.resumo();
        assertEquals(antes.pendentes() + 2, depois.pendentes());
        assertEquals(antes.atrasados() + 1, depois.atrasados());
        assertEquals(antes.enviadosHoje(), depois.enviadosHoje());
        service.markSent(atrasado.getId());
        em.flush();
        var enviado = service.resumo();
        assertEquals(antes.pendentes() + 1, enviado.pendentes());
        assertEquals(antes.atrasados(), enviado.atrasados());
        assertEquals(antes.enviadosHoje() + 1, enviado.enviadosHoje());
    }

    @Test @io.quarkus.test.security.TestSecurity(user = "admin", roles = {"ADMIN"})
    void reenvioPelaApiResponde409EmProblemJson() {
        long id = io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> pago(comprar(fixture(2), 1).id()));
        io.restassured.RestAssured.given().contentType("application/json").body("{}").patch("/pedidos/" + id + "/enviar")
                .then().statusCode(200).body("status", org.hamcrest.Matchers.is("ENVIADO"))
                .body("dataEnvio", org.hamcrest.Matchers.notNullValue());
        io.restassured.RestAssured.given().contentType("application/json").body("{}").patch("/pedidos/" + id + "/enviar")
                .then().statusCode(409).contentType("application/problem+json")
                .body("detail", org.hamcrest.Matchers.is("Este pedido já foi marcado como enviado."));
        io.restassured.RestAssured.given().get("/pedidos/" + id).then().statusCode(200)
                .body("status", org.hamcrest.Matchers.is("ENVIADO"));
    }

    /** Simula a aprovacao do pagamento (o fluxo real esta em PagamentoServiceTest). */
    private long pago(long id) {
        em.find(Pedido.class, id).status = br.unitins.tp2.model.StatusPedido.PAGO;
        em.flush();
        return id;
    }

    private Pedido ajustar(PedidoDTOs.Response criado, String nome, java.time.OffsetDateTime dataHora, LocalDate prazo) {
        Pedido pedido = em.find(Pedido.class, criado.id());
        pedido.nomeCliente = nome;
        pedido.dataHora = dataHora;
        pedido.prazoEntrega = prazo;
        pedido.status = br.unitins.tp2.model.StatusPedido.PAGO;
        return pedido;
    }

    private br.unitins.tp2.dto.PageResponse<PedidoDTOs.Response> filtro(String nome, LocalDate de, LocalDate ate, TipoEntrega tipo, boolean atrasados, String sort, String dir) {
        return service.list(new PedidoDTOs.Filtro(null, nome, de, ate, tipo, atrasados, sort, dir), 0, 10);
    }

    private static List<Long> ids(br.unitins.tp2.dto.PageResponse<PedidoDTOs.Response> pagina) {
        return pagina.items().stream().map(PedidoDTOs.Response::id).toList();
    }

    @Test @TestTransaction
    void estoqueInsuficienteRejeitaPedido() {
        Fixture fixture = fixture(1);
        assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> service.create(
                new PedidoDTOs.CreateRequest(TipoEntrega.NORMAL,
                        List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), 2)), null), context(fixture.subject)));
    }

    @Test @TestTransaction
    void mensagemDeEstoqueInsuficienteNaoRevelaQuantidade() {
        Fixture fixture = fixture(3);
        var erro = assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 5));
        String detalhe = String.valueOf(erro.getResponse().getEntity());
        assertTrue(detalhe.startsWith("Estoque insuficiente"), detalhe);
        assertFalse(detalhe.replace(fixture.produto.getNome(), "").matches("(?s).*\\d.*"), detalhe);
        assertEquals(3, fixture.produto.getEstoque());
    }

    @Test @TestTransaction
    void envioGravaEmailNoOutboxNaMesmaTransacaoECriacaoNaoGrava() {
        Fixture fixture = fixture(5);
        String destinatario = fixture.cliente.email.toLowerCase();
        var pedido = comprar(fixture, 2);
        // Fase 2.6: a criacao nao manda e-mail; vem "aguardando pagamento" ou "pagamento aprovado".
        assertEquals(0, emailsPara(destinatario).size());
        pago(pedido.id());
        service.markSent(pedido.id());
        var emails = emailsPara(destinatario);
        assertEquals(1, emails.size());
        var enviado = emails.get(0);
        assertEquals(br.unitins.tp2.model.TipoEmail.PEDIDO_ENVIADO, enviado.tipo);
        assertNull(enviado.enviadoEm);
        assertTrue(enviado.payload.contains("\"numero\": " + pedido.id()) || enviado.payload.contains("\"numero\":" + pedido.id()), enviado.payload);
        assertTrue(enviado.payload.contains("/loja/meus-pedidos/" + pedido.id()), enviado.payload);
        assertFalse(enviado.payload.contains(fixture.cliente.telefone), "telefone fica fora do e-mail");
        assertFalse(enviado.payload.matches("(?s).*\"desconto\"\\s*:\\s*[0-9].*"), "sem cupom, sem desconto no resumo");
        assertThrows(br.unitins.tp2.exception.ConflitoException.class, () -> service.markSent(pedido.id()));
        assertEquals(1, emailsPara(destinatario).size(), "reenvio recusado nao gera outro e-mail");
    }

    @Test @TestTransaction
    void pedidoRecusadoNaoGravaEmail() {
        Fixture fixture = fixture(1);
        assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 2));
        assertEquals(0, emailsPara(fixture.cliente.email.toLowerCase()).size());
    }

    private List<br.unitins.tp2.model.EmailOutbox> emailsPara(String destinatario) {
        return em.createQuery("from EmailOutbox where destinatario = :d order by id", br.unitins.tp2.model.EmailOutbox.class)
                .setParameter("d", destinatario).getResultList();
    }

    @Test @TestTransaction
    void limiteDeDezUnidadesPorProdutoSomaLinhasRepetidasENaoBaixaEstoque() {
        Fixture fixture = fixture(30);
        var acima = assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 11));
        assertTrue(String.valueOf(acima.getResponse().getEntity()).startsWith("Limite de 10 unidades por produto"));
        long id = fixture.produto.getId();
        assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> service.create(
                new PedidoDTOs.CreateRequest(TipoEntrega.NORMAL,
                        List.of(new PedidoDTOs.ItemRequest(id, 6), new PedidoDTOs.ItemRequest(id, 5)), null), context(fixture.subject)));
        assertEquals(30, fixture.produto.getEstoque());
        comprar(fixture, 10);
        assertEquals(20, fixture.produto.getEstoque());
    }

    @Test @TestTransaction
    void produtoDeCategoriaInativaNaoPodeSerComprado() {
        Fixture fixture = fixture(10);
        Categoria categoria = new Categoria();
        categoria.setNome("Categoria inativa " + fixture.subject.substring(0, 8));
        categoria.setAtivo(false);
        em.persist(categoria);
        fixture.produto.setCategoria(categoria);
        em.flush();
        assertFalse(fixture.produto.estaAVenda());
        assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 1));
        assertEquals(10, fixture.produto.getEstoque());
    }

    @Test @TestTransaction
    void produtoDeMarcaInativaNaoPodeSerCompradoEMarcaAtivaPode() {
        Fixture fixture = fixture(10);
        Marca marca = new Marca();
        marca.setNome("Marca teste " + fixture.subject.substring(0, 8));
        marca.setAtivo(false);
        em.persist(marca);
        fixture.produto.setMarca(marca);
        em.flush();
        assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 1));
        marca.setAtivo(true);
        em.flush();
        assertTrue(fixture.produto.estaAVenda());
        assertEquals(1, comprar(fixture, 1).itens().size());
    }

    @Test @TestTransaction
    void consultaAVendaSegueAMesmaRegraDaEntidade() {
        Fixture fixture = fixture(10);
        Marca marca = new Marca();
        marca.setNome("Marca consulta " + fixture.subject.substring(0, 8));
        marca.setAtivo(false);
        em.persist(marca);
        em.flush();
        String jpql = "select p.id " + ProdutoRepository.ORIGEM_A_VENDA + " where p.id = :id and "
                + ProdutoRepository.CONDICAO_A_VENDA;
        assertEquals(1, em.createQuery(jpql, Long.class).setParameter("id", fixture.produto.getId()).getResultList().size(),
                "produto sem marca continua a venda");
        fixture.produto.setMarca(marca);
        em.flush();
        assertTrue(em.createQuery(jpql, Long.class).setParameter("id", fixture.produto.getId()).getResultList().isEmpty());
    }

    @Test @TestTransaction
    void clienteComPedidosNaoPodeSerExcluido() {
        Fixture fixture = fixture(5);
        comprar(fixture, 1);
        var erro = assertThrows(br.unitins.tp2.exception.ValidationException.class,
                () -> clienteService.delete(fixture.cliente.getId()));
        assertEquals("cliente", erro.getFieldErrors().getFirst().field);
        assertTrue(erro.getFieldErrors().getFirst().message.contains("tem pedidos"));
        assertNotNull(em.find(Cliente.class, fixture.cliente.getId()));
    }

    @Test @TestTransaction
    void produtoSemPesoNaoEVendido() {
        Fixture fixture = fixture(10);
        fixture.produto.setPesoGramas(null);
        em.flush();
        var erro = assertThrows(br.unitins.tp2.exception.UnprocessableException.class, () -> comprar(fixture, 1));
        assertTrue(((String) erro.getResponse().getEntity()).startsWith(FreteService.SEM_PESO));
        assertEquals(10, fixture.produto.getEstoque());
    }

    @Test @TestTransaction
    void freteVemDaFaixaDaUfDoEnderecoEFicaGratisAcimaDoLimite() {
        Fixture fixture = fixture(10); // CEP 01001000 = SP, produto de 900 g a R$ 100,00
        faixa("SP", 0, 1000, TipoEntrega.NORMAL, "9.90", 3);
        faixa("SP", 1001, 5000, TipoEntrega.NORMAL, "19.90", 4);
        var umaUnidade = comprar(fixture, 1); // 900 g: primeira faixa de SP
        assertEquals(new BigDecimal("9.90"), umaUnidade.frete());
        assertEquals(new BigDecimal("109.90"), umaUnidade.total());
        assertEquals(FreteService.prazo(LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")), 3), umaUnidade.prazoEntrega());
        var duasUnidades = pedidos.findById(comprar(fixture, 2).id()); // 1800 g: segunda faixa
        assertEquals(1800, duasUnidades.pesoTotalGramas);
        assertEquals(new BigDecimal("19.90"), duasUnidades.frete);
        // RAPIDA nao tem faixa em SP: vale a nacional.
        var rapida = service.create(new PedidoDTOs.CreateRequest(TipoEntrega.RAPIDA,
                List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), 1)), null), context(fixture.subject));
        assertEquals(new BigDecimal("29.90"), rapida.frete());
        // Frete gratis so para NORMAL, a partir de R$ 300,00 de produtos.
        var config = em.find(br.unitins.tp2.model.FreteConfig.class, br.unitins.tp2.model.FreteConfig.ID);
        if (config == null) { config = new br.unitins.tp2.model.FreteConfig(); em.persist(config); }
        config.gratisAPartirDe = new BigDecimal("300.00");
        config.gratisTipoEntrega = TipoEntrega.NORMAL;
        em.flush();
        assertEquals(new BigDecimal("19.90"), comprar(fixture, 2).frete()); // R$ 200,00: abaixo do limite
        var gratis = comprar(fixture, 3); // R$ 300,00
        assertEquals(0, BigDecimal.ZERO.compareTo(gratis.frete()));
        assertEquals(0, new BigDecimal("300.00").compareTo(gratis.total()));
    }

    @Test @TestTransaction
    void ufSemFaixaQueAtendaOPesoRecusaOPedido() {
        Fixture fixture = fixture(10);
        em.createQuery("update FaixaFrete f set f.ativo = false where f.uf is null and f.tipoEntrega = :t")
                .setParameter("t", TipoEntrega.RAPIDA).executeUpdate();
        var erro = assertThrows(br.unitins.tp2.exception.UnprocessableException.class,
                () -> service.create(new PedidoDTOs.CreateRequest(TipoEntrega.RAPIDA,
                        List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), 1)), null), context(fixture.subject)));
        assertTrue(((String) erro.getResponse().getEntity()).contains("não está disponível para o seu endereço"));
    }

    private void faixa(String uf, int min, int max, TipoEntrega tipo, String valor, int dias) {
        var f = new br.unitins.tp2.model.FaixaFrete();
        f.uf = uf; f.pesoMinG = min; f.pesoMaxG = max; f.tipoEntrega = tipo; f.valor = new BigDecimal(valor); f.diasUteis = dias;
        em.persist(f);
        em.flush();
    }

    @Test @TestTransaction
    void meusPedidosSaoPaginadosDoMaisRecente() {
        Fixture fixture = fixture(10);
        var primeiro = comprar(fixture, 1);
        var segundo = comprar(fixture, 1);
        var terceiro = comprar(fixture, 1);
        var pagina0 = service.mine(context(fixture.subject), 0, 2);
        assertEquals(3, pagina0.totalItems());
        assertEquals(2, pagina0.totalPages());
        assertEquals(List.of(terceiro.id(), segundo.id()), pagina0.items().stream().map(PedidoDTOs.Response::id).toList());
        var pagina1 = service.mine(context(fixture.subject), 1, 2);
        assertEquals(List.of(primeiro.id()), pagina1.items().stream().map(PedidoDTOs.Response::id).toList());
        // Outro cliente nao ve estes pedidos.
        Fixture outro = fixture(1);
        assertEquals(0, service.mine(context(outro.subject), 0, 10).totalItems());
    }

    private PedidoDTOs.Response comprar(Fixture fixture, int quantidade) {
        return service.create(new PedidoDTOs.CreateRequest(TipoEntrega.NORMAL,
                List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), quantidade)), null), context(fixture.subject));
    }

    @Test
    void pedidosConcorrentesNaoVendEmEstoqueEmDuplicidade() throws Exception {
        Fixture fixture = io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> fixture(1));
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> placeOne(fixture, start));
            var second = executor.submit(() -> placeOne(fixture, start));
            start.countDown();
            int successful = (first.get(30, TimeUnit.SECONDS) ? 1 : 0) + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successful);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean placeOne(Fixture fixture, CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            service.create(new PedidoDTOs.CreateRequest(TipoEntrega.NORMAL,
                    List.of(new PedidoDTOs.ItemRequest(fixture.produto.getId(), 1)), null), context(fixture.subject));
            return true;
        } catch (br.unitins.tp2.exception.UnprocessableException exhausted) {
            return false;
        }
    }

    private Fixture fixture(int stock) {
        String subject = UUID.randomUUID().toString();
        Cliente client = clienteService.create(new ClienteRequestDTO("Cliente Snapshot", subject + "@test.local",
                "63999999999", "01001000", "Rua original", "Centro", "10", "Apto", null, null,
                true, List.of("63999999999")));
        Usuario user = new Usuario(); user.nome = client.nome; user.email = client.email; user.ativo = true;
        user.keycloakId = subject; user.cliente = client; user.perfis.add(Perfil.CLIENTE); em.persist(user);
        Produto product = new Produto(); product.setNome("Chocolate snapshot " + subject.substring(0, 8)); product.setSku("T-" + subject.substring(0, 8));
        product.setPreco(new BigDecimal("100.00")); product.setEstoque(stock); product.setAtivo(true); product.setPesoGramas(900);
        product.setCategoria(categorias.findAll().firstResult()); em.persist(product);
        em.flush();
        return new Fixture(subject, client, product);
    }

    private SecurityContext context(String subject) {
        return new SecurityContext() {
            private final Principal principal = () -> subject;
            @Override public Principal getUserPrincipal() { return principal; }
            @Override public boolean isUserInRole(String role) { return false; }
            @Override public boolean isSecure() { return true; }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        };
    }
    private record Fixture(String subject, Cliente cliente, Produto produto) {}
}
