package br.unitins.tp2.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDTOs {
    private AuthDTOs() {}

    public record LoginRequest(
            @NotBlank(message = "Informe o e-mail.") @Email(message = "Informe um e-mail válido.") String email,
            @NotBlank(message = "Informe a senha.") String senha) {}
    public record RefreshRequest(@NotBlank(message = "Sessão inválida. Entre novamente.") String refreshToken) {}
    public record LogoutRequest(@NotBlank(message = "Sessão inválida. Entre novamente.") String refreshToken) {}
    public record RegistroRequest(
            @NotBlank(message = "Informe a senha.")
            @Size(min = 10, max = 128, message = "A senha deve ter entre 10 e 128 caracteres.") String senha,
            @NotNull(message = "Informe os dados do cliente.") @Valid ClienteRequestDTO cliente) {}
    /** Dados que o proprio cliente pode alterar. E-mail, CPF, nascimento e situacao ficam com o cadastro. */
    public record ContaClienteRequest(
            @NotBlank(message = "Informe seu nome completo.") @Size(min = 2, max = 120, message = "O nome deve ter de 2 a 120 caracteres.") String nome,
            @NotBlank(message = "Informe o telefone.") @Pattern(regexp = "[0-9]{10,11}", message = "Informe um telefone com DDD.") String telefone,
            @NotBlank(message = "Informe o CEP.") @Pattern(regexp = "[0-9]{8}", message = "Informe um CEP com 8 dígitos.") String cep,
            @NotBlank(message = "Informe o logradouro.") @Size(max = 160, message = "O logradouro aceita até 160 caracteres.") String logradouro,
            @NotBlank(message = "Informe o bairro.") @Size(max = 100, message = "O bairro aceita até 100 caracteres.") String bairro,
            @NotBlank(message = "Informe o número.") @Size(max = 20, message = "O número aceita até 20 caracteres.") String numero,
            @Size(max = 100, message = "O complemento aceita até 100 caracteres.") String complemento) {}
    public record TrocaSenhaRequest(
            @NotBlank(message = "Informe a senha atual.") String senhaAtual,
            @NotBlank(message = "Informe a nova senha.")
            @Size(min = 10, max = 128, message = "A senha deve ter entre 10 e 128 caracteres.") String novaSenha) {}
    public record ExclusaoContaRequest(@NotBlank(message = "Informe a senha atual.") String senhaAtual) {}
    /** Pedido de link de redefinicao: a resposta e sempre 202, exista a conta ou nao. */
    public record RecuperarSenhaRequest(
            @NotBlank(message = "Informe o e-mail.") @Email(message = "Informe um e-mail válido.")
            @Size(max = 160, message = "Informe um e-mail válido.") String email) {}
    /** Token do link (43 caracteres Base64 URL) e a nova senha, com o mesmo limite do cadastro. */
    public record RedefinirSenhaRequest(
            @NotBlank(message = "Link de redefinição inválido.")
            @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "Link de redefinição inválido.") String token,
            @NotBlank(message = "Informe a nova senha.")
            @Size(min = 10, max = 128, message = "A senha deve ter entre 10 e 128 caracteres.") String senha) {}
    public record UsuarioAuth(Long id, String nome, String email, List<String> roles, ClienteResponseDTO cliente) {}
    public record TokenResponse(String accessToken, String refreshToken, long expiresIn, UsuarioAuth usuario) {}
}
