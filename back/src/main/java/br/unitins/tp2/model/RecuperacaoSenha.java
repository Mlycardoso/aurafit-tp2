package br.unitins.tp2.model;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Pedido de recuperacao de senha (V9). Guarda so o hash do token; o token vai apenas no e-mail. */
@Entity
@Table(name = "recuperacao_senha")
public class RecuperacaoSenha {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    public Usuario usuario;
    /** SHA-256 do token, em hexadecimal minusculo. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    public String tokenHash;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "expira_em", nullable = false)
    public OffsetDateTime expiraEm;
    /** Usado, substituido por um pedido mais novo ou invalidado pela troca de senha. */
    @Column(name = "encerrado_em")
    public OffsetDateTime encerradoEm;
}
