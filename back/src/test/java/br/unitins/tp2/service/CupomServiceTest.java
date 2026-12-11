package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import br.unitins.tp2.dto.ClienteRequestDTO;
import br.unitins.tp2.dto.CupomDTOs;
import br.unitins.tp2.dto.VitrineDTOs;
import br.unitins.tp2.exception.UnprocessableException;
import br.unitins.tp2.model.Cliente;
import br.unitins.tp2.model.Cupom;
import br.unitins.tp2.model.CupomUso;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusCupomUso;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoCupom;
import br.unitins.tp2.model.TipoEntrega;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.CategoriaRepository;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.core.SecurityContext;

@QuarkusTest
class CupomServiceTest {
    @Inject CupomService service;
    @Inject ClienteService clienteService;
    @Inject CategoriaRepository categorias;
    @Inject EntityManager em;

    @Test @TestTransaction
    void percentualSobreOsProdutosComArredondamento() {
        Fixture f = fixture("33.33");
        Cupom c = cupom(TipoCupom.PERCENTUAL, "15", null);
        var v = service.validar(request(c.codigo.toLowerCase(), f, 3), context(f.subject)); // 99,99 * 15% = 14,9985
        assertEquals(new BigDecimal("99.99"), v.subtotal());
        assertEquals(new BigDecimal("15.00"), v.desconto());
        assertEquals(new BigDecimal("84.99"), v.subtotalComDesconto());
    }

    @Test @TestTransaction
    void valorFixoRespeitaOMinimoDaCompra() {
        Fixture f = fixture("50.00");
        Cupom c = cupom(TipoCupom.VALOR_FIXO, "20", "100");
        assertEquals("Este cupom vale para compras a partir de R$ 100,00 em produtos.",
                erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
        assertEquals(new BigDecimal("20.00"), service.validar(request(c.codigo, f, 2), context(f.subject)).desconto());
    }

    @Test @TestTransaction
    void recusaInexistenteInativoForaDoPeriodo() {
        Fixture f = fixture("50.00");
        assertEquals(CupomService.INVALIDO, erro(() -> service.validar(request("NAOEXISTE", f, 1), context(f.subject))));
        Cupom c = cupom(TipoCupom.PERCENTUAL, "10", null);
        c.ativo = false;
        assertEquals(CupomService.INVALIDO, erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
        c.ativo = true;
        c.inicio = OffsetDateTime.now().plusDays(1);
        assertEquals("Este cupom ainda não está valendo.", erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
        c.inicio = OffsetDateTime.now().minusDays(2);
        c.fim = OffsetDateTime.now().minusDays(1);
        assertEquals("Este cupom expirou.", erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
    }

    @Test @TestTransaction
    void limitesContamReservadosEConfirmadosMasNaoLiberados() {
        Fixture f = fixture("50.00");
        Fixture outro = fixture("50.00");
        Cupom c = cupom(TipoCupom.PERCENTUAL, "10", null);
        c.limitePorCliente = 1;
        c.limiteTotal = 2;
        uso(c, f, StatusCupomUso.LIBERADO);
        assertNotNull(service.validar(request(c.codigo, f, 1), context(f.subject))); // liberado nao conta
        uso(c, f, StatusCupomUso.RESERVADO);
        assertEquals("Você já usou este cupom o máximo de vezes permitido.",
                erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
        assertNotNull(service.validar(request(c.codigo, outro, 1), context(outro.subject)));
        uso(c, outro, StatusCupomUso.CONFIRMADO);
        Fixture terceiro = fixture("50.00");
        assertEquals("Este cupom esgotou.", erro(() -> service.validar(request(c.codigo, terceiro, 1), context(terceiro.subject))));
    }

    @Test @TestTransaction
    void produtoForaDeVendaNaoEValidado() {
        Fixture f = fixture("50.00");
        Cupom c = cupom(TipoCupom.PERCENTUAL, "10", null);
        f.produto.setPesoGramas(null);
        em.flush();
        assertEquals("Um ou mais produtos não estão disponíveis para compra.",
                erro(() -> service.validar(request(c.codigo, f, 1), context(f.subject))));
    }

    // ---------------------------------------------------------------- apoio

    private static String erro(org.junit.jupiter.api.function.Executable acao) {
        var e = assertThrows(UnprocessableException.class, acao);
        return (String) e.getResponse().getEntity();
    }

    private Cupom cupom(TipoCupom tipo, String valor, String minimo) {
        Cupom c = new Cupom();
        c.codigo = "C" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        c.tipo = tipo;
        c.valor = new BigDecimal(valor);
        c.valorMinimo = minimo == null ? null : new BigDecimal(minimo);
        em.persist(c);
        em.flush();
        return c;
    }

    private void uso(Cupom c, Fixture f, StatusCupomUso status) {
        Pedido p = new Pedido();
        p.cliente = f.cliente; p.dataHora = OffsetDateTime.now(); p.status = StatusPedido.PENDENTE; p.tipoEntrega = TipoEntrega.NORMAL;
        p.frete = new BigDecimal("14.90"); p.prazoEntrega = java.time.LocalDate.now().plusDays(7); p.nomeCliente = f.cliente.nome;
        p.cep = "01001000"; p.logradouro = "Rua"; p.numero = "1"; p.bairro = "Centro"; p.municipio = "Sao Paulo"; p.estado = "SP";
        p.subtotal = new BigDecimal("50.00"); p.desconto = new BigDecimal("5.00"); p.total = new BigDecimal("59.90");
        em.persist(p);
        CupomUso u = new CupomUso();
        u.cupom = c; u.pedido = p; u.cliente = f.cliente; u.status = status; u.desconto = new BigDecimal("5.00");
        em.persist(u);
        em.flush();
    }

    private static CupomDTOs.ValidarRequest request(String codigo, Fixture f, int quantidade) {
        return new CupomDTOs.ValidarRequest(codigo, List.of(new VitrineDTOs.ItemCarrinho(f.produto.getId(), quantidade)));
    }

    private Fixture fixture(String preco) {
        String subject = UUID.randomUUID().toString();
        Cliente client = clienteService.create(new ClienteRequestDTO("Cliente Cupom", subject + "@test.local",
                "63999999999", "01001000", "Rua original", "Centro", "10", null, null, null, true, List.of("63999999999")));
        Usuario user = new Usuario(); user.nome = client.nome; user.email = client.email; user.ativo = true;
        user.keycloakId = subject; user.cliente = client; user.perfis.add(Perfil.CLIENTE); em.persist(user);
        Produto product = new Produto(); product.setNome("Whey cupom " + subject.substring(0, 8)); product.setSku("C-" + subject.substring(0, 8));
        product.setPreco(new BigDecimal(preco)); product.setEstoque(10); product.setAtivo(true); product.setPesoGramas(900);
        product.setCategoria(categorias.findAll().firstResult()); em.persist(product);
        em.flush();
        return new Fixture(subject, client, product);
    }

    private static SecurityContext context(String subject) {
        return new SecurityContext() {
            private final Principal principal = () -> subject;
            @Override public Principal getUserPrincipal() { return principal; }
            @Override public boolean isUserInRole(String role) { return "CLIENTE".equals(role); }
            @Override public boolean isSecure() { return true; }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        };
    }

    private record Fixture(String subject, Cliente cliente, Produto produto) {}
}
