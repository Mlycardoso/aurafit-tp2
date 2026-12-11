-- Eventos de e-mail ja enviados (idempotencia do consumidor). Sem dados pessoais.
CREATE TABLE email_enviado (
    evento_id  UUID PRIMARY KEY,
    tipo       VARCHAR(40) NOT NULL,
    enviado_em TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_email_enviado_em ON email_enviado (enviado_em);
