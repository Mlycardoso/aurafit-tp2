package br.unitins.aurafit.notificacoes;

/** Tipos de e-mail do contrato versao 1 (mesmos nomes do enum TipoEmail da API e do CHECK da V8). */
public enum TipoEmail {
    BOAS_VINDAS,
    PEDIDO_CONFIRMADO,
    PEDIDO_ENVIADO,
    RECUPERAR_SENHA,
    SENHA_ALTERADA,
    PEDIDO_AGUARDANDO_PAGAMENTO,
    PAGAMENTO_APROVADO,
    PAGAMENTO_RECUSADO,
    PEDIDO_CANCELADO,
    // Formulario de contato da loja (V13): vai para o e-mail do admin.
    CONTATO
}
