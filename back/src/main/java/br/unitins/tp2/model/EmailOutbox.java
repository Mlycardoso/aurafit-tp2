package br.unitins.tp2.model;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Evento de e-mail aguardando publicacao no RabbitMQ (V8). Gravado na transacao da operacao de origem. */
@Entity
@Table(name = "email_outbox")
public class EmailOutbox {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "evento_id", nullable = false, unique = true)
    public UUID eventoId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 40)
    public TipoEmail tipo;
    @Column(nullable = false, length = 254)
    public String destinatario;
    /** Mensagem completa (envelope versionado) em JSON, exatamente como sera publicada. */
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb")
    public String payload;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "enviado_em")
    public OffsetDateTime enviadoEm;
    @Column(name = "descartado_em")
    public OffsetDateTime descartadoEm;
    @Column(nullable = false)
    public int tentativas;
    @Column(name = "proxima_tentativa", nullable = false)
    public OffsetDateTime proximaTentativa;
    @Column(name = "ultimo_erro", length = 200)
    public String ultimoErro;
}
