package br.unitins.tp2.dto;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Formulario de contato da loja (POST /contato, publico). */
public record ContatoDTO(
        @NotBlank(message = "Informe seu nome.") @Length(min = 2, max = 80, message = "O nome deve ter entre 2 e 80 caracteres.") String nome,
        @NotBlank(message = "Informe seu e-mail.") @Email(message = "Informe um e-mail válido.") @Length(max = 120, message = "O e-mail deve ter no máximo 120 caracteres.") String email,
        @NotBlank(message = "Informe o assunto.") @Length(min = 3, max = 120, message = "O assunto deve ter entre 3 e 120 caracteres.") String assunto,
        @NotBlank(message = "Escreva sua mensagem.") @Length(min = 10, max = 2000, message = "A mensagem deve ter entre 10 e 2000 caracteres.") String mensagem) {
}
