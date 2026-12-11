package br.unitins.tp2.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.notNullValue;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class DashboardResourceTest {
    @Test
    void exigeAdmin() {
        given().get("/admin/dashboard").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin-dashboard", roles = "ADMIN")
    void adminRecebeIndicadores() {
        given().get("/admin/dashboard").then().statusCode(200)
                .body("pedidosHoje", notNullValue())
                .body("vendasMes", notNullValue())
                .body("estoqueBaixo", notNullValue())
                .body("ultimosPedidos", notNullValue());
    }

    @Test
    @TestSecurity(user = "cliente-dashboard", roles = "CLIENTE")
    void clienteNaoPodeConsultar() {
        given().get("/admin/dashboard").then().statusCode(403);
    }
}
