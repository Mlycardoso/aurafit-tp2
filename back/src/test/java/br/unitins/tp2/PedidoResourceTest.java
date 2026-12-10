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

    @Test @io.quarkus.test.security.TestSecurity(user = "admin", roles = {"ADMIN"})
    void filtrosDaListaDoAdminSaoValidados() {
        given().queryParam("de", "2026-01-01").queryParam("ate", "2026-01-31").queryParam("tipoEntrega", "RAPIDA")
                .queryParam("atrasados", true).queryParam("sort", "prazoEntrega").queryParam("dir", "asc")
                .get("/pedidos").then().statusCode(200).body("page", is(0));
        given().queryParam("sort", "cliente.email").get("/pedidos").then().statusCode(400)
                .contentType("application/problem+json").body("errors.message", hasItem(startsWith("Ordenação inválida")));
        given().queryParam("dir", "baixo").get("/pedidos").then().statusCode(400);
        given().queryParam("de", "10/01/2026").get("/pedidos").then().statusCode(400)
                .body("errors.field", hasItem("de")).body("errors.message", hasItem("Data inválida. Use o formato AAAA-MM-DD."));
        given().queryParam("de", "2026-02-31").get("/pedidos").then().statusCode(400);
        given().queryParam("de", "2026-01-11").queryParam("ate", "2026-01-10").get("/pedidos").then().statusCode(400)
                .body("errors.field", hasItem("ate"));
    }

    @Test @io.quarkus.test.security.TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminVeOResumo() {
        given().get("/pedidos/resumo").then().statusCode(200)
                .body("pendentes", greaterThanOrEqualTo(0)).body("atrasados", greaterThanOrEqualTo(0))
                .body("enviadosHoje", greaterThanOrEqualTo(0));
    }

    @Test @io.quarkus.test.security.TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoVeOResumoNemMarcaEnvio() {
        given().get("/pedidos/resumo").then().statusCode(403);
        given().contentType("application/json").body("{}").patch("/pedidos/1/enviar").then().statusCode(403);
    }

    @Test void resumoExigeAutenticacao() { given().get("/pedidos/resumo").then().statusCode(401); }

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
