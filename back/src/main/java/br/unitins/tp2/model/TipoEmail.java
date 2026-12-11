package br.unitins.tp2.model;

/** Tipos de e-mail do outbox. Mantenha igual ao CHECK ck_email_outbox_tipo (V8) e ao servico notificacoes. */
public enum TipoEmail {
    BOAS_VINDAS,
    PEDIDO_CONFIRMADO,
    PEDIDO_ENVIADO,
    RECUPERAR_SENHA,
    SENHA_ALTERADA,
    // Pagamento: templates prontos na Fase 2.5, disparados a partir da Fase 2.6.
    PEDIDO_AGUARDANDO_PAGAMENTO,
    PAGAMENTO_APROVADO,
    PAGAMENTO_RECUSADO,
    PEDIDO_CANCELADO,
    // Formulario de contato da loja (V13): vai para o e-mail do admin.
    CONTATO
}
