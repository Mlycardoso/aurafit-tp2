package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.ClienteRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;

/** "Minha conta": o cliente so ve e altera o proprio cadastro, identificado pelo token. */
@QuarkusTest
class ContaClienteResourceTest {
    private static final String PRINCIPAL = "conta-cliente-teste";
    private static final String SENHA = "Senha inicial 2026";

    @Inject UsuarioRepository usuarios;
    @Inject ClienteRepository clientes;
    private String email;

    /** Cadastra pela API com a conta do Keycloak (fake) no id do principal do @TestSecurity. */
    private void criarConta() {
        email = UUID.randomUUID() + "@example.com";
        KeycloakClientFake.proximoId = PRINCIPAL;
        given().contentType("application/json").body(Map.of("senha", SENHA, "cliente", Map.of(
                "nome", "Cliente Conta", "email", email, "telefone", "63999999999", "cep", "01001000",
                "logradouro", "Praça da Sé", "bairro", "Sé", "numero", "10", "telefones", List.of("63999999999"))))
                .post("/auth/registro").then().statusCode(201);
    }

    @AfterEach
    void limpar() {
        if (email == null) return;
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarios.find("email", email).firstResult();
            if (u == null) return;
            var cliente = u.cliente;
            usuarios.delete(u);
            if (cliente != null) clientes.delete(cliente);
        });
        email = null;
    }

    private Map<String, Object> dados() {
        return new HashMap<>(Map.of("nome", "Cliente Conta Editado", "telefone", "11988887777", "cep", "01001000",
                "logradouro", "Praça da Sé", "bairro", "Sé", "numero", "200", "complemento", "Apto 3"));
    }

    @Test
    void exigeLoginDeCliente() {
        given().get("/auth/me/cliente").then().statusCode(401);
        given().contentType("application/json").body(dados()).put("/auth/me/cliente").then().statusCode(401);
        given().contentType("application/json").body(Map.of("senhaAtual", "x", "novaSenha", "y"))
                .post("/auth/me/senha").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminNaoUsaMinhaContaDeCliente() {
        given().get("/auth/me/cliente").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "sem-cliente", roles = {"CLIENTE"})
    void contaSemClienteRecebe404() {
        given().get("/auth/me/cliente").then().statusCode(404);
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void veEEditaOsPropriosDadosSemMudarEmailNemCpf() {
        criarConta();
        given().get("/auth/me/cliente").then().statusCode(200)
                .body("email", is(email)).body("nome", is("Cliente Conta"));
        var dto = dados();
        dto.put("email", "outro@example.com");
        dto.put("cpf", "52998224725");
        dto.put("ativo", false);
        given().contentType("application/json").body(dto).put("/auth/me/cliente").then().statusCode(200)
                .body("nome", is("Cliente Conta Editado")).body("numero", is("200"))
                .body("complemento", is("Apto 3")).body("telefone", is("11988887777"))
                .body("email", is(email)).body("cpf", nullValue()).body("ativo", is(true));
        given().get("/auth/me").then().statusCode(200).body("nome", is("Cliente Conta Editado"));
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void validaOsCamposEmPortugues() {
        criarConta();
        var dto = dados();
        dto.put("cep", "123");
        dto.put("nome", "");
        given().contentType("application/json").body(dto).put("/auth/me/cliente").then().statusCode(400)
                .body("errors.field", hasItems("cep", "nome"))
                .body("errors.message", hasItem("Informe um CEP com 8 dígitos."));
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void trocaSenhaConferindoASenhaAtual() {
        criarConta();
        given().contentType("application/json").body(Map.of("senhaAtual", "errada-123456", "novaSenha", "Nova senha 2026!"))
                .post("/auth/me/senha").then().statusCode(400)
                .body("errors.field", hasItem("senhaAtual")).body("errors.message", hasItem("Senha atual incorreta."));
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", SENHA))
                .post("/auth/me/senha").then().statusCode(400).body("errors.field", hasItem("novaSenha"));
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", "curta"))
                .post("/auth/me/senha").then().statusCode(400).body("errors.field", hasItem("novaSenha"));
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", "Nova senha 2026!"))
                .post("/auth/me/senha").then().statusCode(204).body(emptyString());
        given().contentType("application/json").body(Map.of("email", email, "senha", SENHA))
                .post("/auth/login").then().statusCode(401);
        given().contentType("application/json").body(Map.of("email", email, "senha", "Nova senha 2026!"))
                .post("/auth/login").then().statusCode(200);
    }
}
