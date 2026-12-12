package br.unitins.tp2.resource;

import br.unitins.tp2.dto.AuthDTOs;
import br.unitins.tp2.service.AuthService;
import br.unitins.tp2.service.RecuperacaoSenhaService;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {
    @Inject AuthService service;
    @Inject RecuperacaoSenhaService recuperacao;
    @Inject br.unitins.tp2.service.DadosPessoaisService dadosPessoais;

    @POST @Path("/login") @PermitAll
    public AuthDTOs.TokenResponse login(@NotNull @Valid AuthDTOs.LoginRequest request) {
        return service.login(request.email(), request.senha());
    }

    @POST @Path("/registro") @PermitAll
    public Response register(@NotNull @Valid AuthDTOs.RegistroRequest request) {
        return Response.status(Response.Status.CREATED).entity(service.register(request)).build();
    }

    /** Sempre 202, com ou sem conta para o e-mail (nao revela quem e cliente). Limite por IP no Nginx. */
    @POST @Path("/recuperar-senha") @PermitAll
    public Response recuperarSenha(@NotNull(message = "Informe o e-mail.") @Valid AuthDTOs.RecuperarSenhaRequest request) {
        recuperacao.solicitar(request.email());
        return Response.accepted().build();
    }

    @POST @Path("/redefinir-senha") @PermitAll
    public Response redefinirSenha(@NotNull(message = "Informe a nova senha.") @Valid AuthDTOs.RedefinirSenhaRequest request) {
        recuperacao.redefinir(request.token(), request.senha());
        return Response.noContent().build();
    }

    @POST @Path("/refresh") @PermitAll
    public AuthDTOs.TokenResponse refresh(@NotNull @Valid AuthDTOs.RefreshRequest request) {
        return service.refresh(request.refreshToken());
    }

    @POST @Path("/logout") @RolesAllowed({"ADMIN", "CLIENTE"})
    public Response logout(@NotNull @Valid AuthDTOs.LogoutRequest request) {
        service.logout(request.refreshToken());
        return Response.noContent().build();
    }

    @GET @Path("/me") @RolesAllowed({"ADMIN", "CLIENTE"})
    public AuthDTOs.UsuarioAuth me(@Context SecurityContext context) { return service.me(context); }

    // "Minha conta": sempre o cliente do token; nao existe id na URL.
    @GET @Path("/me/cliente") @RolesAllowed("CLIENTE")
    public br.unitins.tp2.dto.ClienteResponseDTO meuCliente(@Context SecurityContext context) {
        return service.meuCliente(context);
    }

    @jakarta.ws.rs.PUT @Path("/me/cliente") @RolesAllowed("CLIENTE")
    public br.unitins.tp2.dto.ClienteResponseDTO atualizarMeuCliente(@Context SecurityContext context,
            @NotNull(message = "Informe os dados.") @Valid AuthDTOs.ContaClienteRequest request) {
        return service.atualizarMeuCliente(context, request);
    }

    @POST @Path("/me/senha") @RolesAllowed("CLIENTE")
    public Response trocarSenha(@Context SecurityContext context,
            @NotNull(message = "Informe as senhas.") @Valid AuthDTOs.TrocaSenhaRequest request) {
        service.trocarSenha(context, request);
        return Response.noContent().build();
    }

    @GET @Path("/me/dados") @RolesAllowed("CLIENTE") @Produces("application/json")
    public Response exportarDados(@Context SecurityContext context) {
        String nome = "aurafit-dados-pessoais.json";
        return Response.ok(dadosPessoais.exportar(context)).header("Content-Disposition", "attachment; filename=\"" + nome + "\"").build();
    }

    @jakarta.ws.rs.DELETE @Path("/me/cliente") @RolesAllowed("CLIENTE")
    public Response excluirConta(@Context SecurityContext context,
            @NotNull(message = "Informe a senha atual.") @Valid AuthDTOs.ExclusaoContaRequest request) {
        dadosPessoais.excluir(context, request.senhaAtual());
        return Response.noContent().build();
    }
}
