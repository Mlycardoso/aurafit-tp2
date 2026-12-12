package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import br.unitins.tp2.model.*;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class AvaliacaoResourceTest {
    private static final String PRINCIPAL="review-client";
    @Inject EntityManager em;
    @Inject UsuarioRepository usuarios;
    @Inject KeycloakClientFake fake;
    private String email;
    private Long usuarioId,produtoId,pedidoId,categoriaId;

    private void fixture(StatusPedido status) {
        email=UUID.randomUUID()+"@example.com"; KeycloakClientFake.proximoId=PRINCIPAL;
        given().contentType("application/json").body(Map.of("senha","Senha de teste 2026","cliente",Map.of(
                "nome","Maria Compradora","email",email,"telefone","63999999999","cep","01001000",
                "logradouro","Rua teste","bairro","Centro","numero","10","telefones",List.of("63999999999"))))
                .post("/auth/registro").then().statusCode(201);
        QuarkusTransaction.requiringNew().run(()->{
            Usuario u=usuarios.find("email",email).firstResult(); usuarioId=u.getId();
            Categoria cat=new Categoria();cat.setNome("Categoria teste "+UUID.randomUUID());cat.setAtivo(true);em.persist(cat);categoriaId=cat.getId();
            Produto product=new Produto();product.setNome("Whey teste "+UUID.randomUUID());product.setPreco(BigDecimal.TEN);product.setEstoque(5);product.setAtivo(true);product.setCategoria(cat);product.setPesoGramas(900);em.persist(product);produtoId=product.getId();
            Pedido p=new Pedido();p.cliente=u.cliente;p.status=status;p.tipoEntrega=TipoEntrega.NORMAL;p.dataHora=OffsetDateTime.now();p.frete=BigDecimal.ZERO;p.prazoEntrega=LocalDate.now();p.nomeCliente=u.nome;p.cep=u.cliente.cep;p.logradouro=u.cliente.logradouro;p.numero=u.cliente.numero;p.bairro=u.cliente.bairro;p.municipio=u.cliente.municipio.nome;p.estado=u.cliente.municipio.estado.nome;p.subtotal=BigDecimal.TEN;p.total=BigDecimal.TEN;p.tentativasPagamento=0;em.persist(p);
            ItemPedido item=new ItemPedido();item.pedido=p;item.produto=product;item.nomeProduto=product.getNome();item.quantidade=1;item.precoUnitario=BigDecimal.TEN;em.persist(item);p.itens.add(item);em.flush();pedidoId=p.getId();
        });
    }
    @AfterEach void limpar(){if(usuarioId==null)return;QuarkusTransaction.requiringNew().run(()->{
        if(produtoId!=null)em.createQuery("delete from Avaliacao a where a.produto.id=:p").setParameter("p",produtoId).executeUpdate();
        if(pedidoId!=null){em.createQuery("delete from ItemPedido i where i.pedido.id=:p").setParameter("p",pedidoId).executeUpdate();em.createQuery("delete from Pedido p where p.id=:p").setParameter("p",pedidoId).executeUpdate();}
        Usuario u=usuarios.findById(usuarioId);if(u!=null){Cliente c=u.cliente;usuarios.delete(u);if(c!=null)em.remove(c);}
        if(produtoId!=null){Produto p=em.find(Produto.class,produtoId);if(p!=null)em.remove(p);}if(categoriaId!=null){Categoria c=em.find(Categoria.class,categoriaId);if(c!=null)em.remove(c);}
    });}

    @Test @TestSecurity(user=PRINCIPAL,roles={"CLIENTE"})
    void somentePedidoEnviadoPermiteAvaliarERepeticaoFicaPendenteDeModeracao(){
        fixture(StatusPedido.PAGO);
        given().get("/vitrine/produtos/"+produtoId+"/avaliacoes/elegibilidade").then().statusCode(200).body("podeAvaliar",is(false));
        QuarkusTransaction.requiringNew().run(()->{Pedido p=em.find(Pedido.class,pedidoId);p.status=StatusPedido.ENVIADO;});
        given().get("/vitrine/produtos/"+produtoId+"/avaliacoes/elegibilidade").then().statusCode(200).body("podeAvaliar",is(true)).body("pedidoId",is(pedidoId.intValue()));
        given().contentType("application/json").body(Map.of("pedidoId",pedidoId+999,"nota",5,"comentario","IDOR"))
                .post("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(403).contentType("application/problem+json");
        given().contentType("application/json").body(Map.of("pedidoId",pedidoId,"nota",6,"comentario","ruim"))
                .post("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(400).contentType("application/problem+json");
        given().contentType("application/json").body(Map.of("pedidoId",pedidoId,"nota",5,"comentario","Mistura boa"))
                .post("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(200).body("autor",is("Maria"));
        given().contentType("application/json").body(Map.of("pedidoId",pedidoId,"nota",4,"comentario","segunda"))
                .post("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(409).contentType("application/problem+json");
        given().get("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(200).body("totalItems",is(0));
        given().contentType("application/json").body(Map.of("pedidoId",pedidoId,"nota",5,"comentario","IDOR"))
                .post("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(409);
    }

    @Test @TestSecurity(user="admin-review",roles={"ADMIN"})
    void moderacaoPublicaApenasAprovadasEResumoUsaSomenteAprovadas(){
        fixture(StatusPedido.ENVIADO);
        QuarkusTransaction.requiringNew().run(()->{
            Avaliacao a=new Avaliacao();a.produto=em.find(Produto.class,produtoId);a.usuario=usuarios.findById(usuarioId);a.pedido=em.find(Pedido.class,pedidoId);a.nota=4;a.comentario="Comentário real";em.persist(a);em.flush();
        });
        given().get("/admin/avaliacoes?status=PENDENTE").then().statusCode(200).body("items[0].autor",is("Maria"));
        Long reviewId=QuarkusTransaction.requiringNew().call(()->em.createQuery("select a.id from Avaliacao a where a.produto.id=:id",Long.class).setParameter("id",produtoId).getSingleResult());
        given().patch("/admin/avaliacoes/"+reviewId+"/ocultar").then().statusCode(200).body("status",is("OCULTA"));
        given().get("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(200).body("totalItems",is(0));
        given().patch("/admin/avaliacoes/"+reviewId+"/aprovar").then().statusCode(200).body("status",is("APROVADA"));
        given().get("/vitrine/produtos/"+produtoId+"/avaliacoes").then().statusCode(200).body("totalItems",is(1));
        given().get("/vitrine/produtos/"+produtoId).then().statusCode(200).body("mediaAvaliacoes",is(4.0f)).body("quantidadeAvaliacoes",is(1));
    }
}
