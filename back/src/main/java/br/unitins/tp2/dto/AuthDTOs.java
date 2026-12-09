package br.unitins.tp2.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
    public record UsuarioAuth(Long id, String nome, String email, List<String> roles, ClienteResponseDTO cliente) {}
    public record TokenResponse(String accessToken, String refreshToken, long expiresIn, UsuarioAuth usuario) {}
}
