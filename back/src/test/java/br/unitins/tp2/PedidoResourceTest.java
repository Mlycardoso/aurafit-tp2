package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class PedidoResourceTest {
    @Test void listaPedidosExigeAutenticacao() { given().get("/pedidos").then().statusCode(401).contentType("application/problem+json"); }
    @Test @io.quarkus.test.security.TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoPodeListarPedidosDeTodos() { given().get("/pedidos").then().statusCode(403).contentType("application/problem+json"); }
    @Test @io.quarkus.test.security.TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminPodeListarPedidos() { given().get("/pedidos").then().statusCode(200); }

    @Test
    void opcoesDeEntregaSaoPublicasEVemDeUmaFonteUnica() {
        given().get("/pedidos/opcoes-entrega").then().statusCode(200)
                .body("tipo", contains("NORMAL", "RAPIDA"))
                .body("nome", contains("Normal", "Rápida"))
                .body("frete", contains(14.90f, 29.90f))
                .body("diasUteis", contains(7, 2))
                .body("prazoEstimado", everyItem(matchesPattern("[0-9]{4}-[0-9]{2}-[0-9]{2}")));
    }

    @Test
    void mensagensDeValidacaoEmPortugues() {
        given().contentType("application/json").body(Map.of("email", "", "senha", ""))
                .post("/auth/login").then().statusCode(400).contentType("application/problem+json")
                .body("errors.message", hasItems("Informe o e-mail.", "Informe a senha."));
        given().contentType("application/json").body(Map.of("email", "invalido", "senha", "x"))
                .post("/auth/login").then().statusCode(400)
                .body("errors.message", hasItem("Informe um e-mail válido."));
    }

    @Test @io.quarkus.test.security.TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void pedidoInvalidoRecebeMensagensEmPortugues() {
        given().contentType("application/json").body(Map.of("itens", java.util.List.of()))
                .post("/pedidos").then().statusCode(400)
                .body("errors.message", hasItems("Escolha o tipo de entrega.", "O pedido precisa de pelo menos um item."));
    }
}
