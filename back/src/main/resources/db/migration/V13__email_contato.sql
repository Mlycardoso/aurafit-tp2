-- Formulario de contato da loja: novo tipo de e-mail no outbox (enviado ao admin pelo notificacoes).
ALTER TABLE email_outbox DROP CONSTRAINT ck_email_outbox_tipo;
ALTER TABLE email_outbox ADD CONSTRAINT ck_email_outbox_tipo CHECK (tipo IN (
    'BOAS_VINDAS', 'PEDIDO_CONFIRMADO', 'PEDIDO_ENVIADO', 'RECUPERAR_SENHA', 'SENHA_ALTERADA',
    'PEDIDO_AGUARDANDO_PAGAMENTO', 'PAGAMENTO_APROVADO', 'PAGAMENTO_RECUSADO', 'PEDIDO_CANCELADO', 'CONTATO'));
