package br.unitins.aurafit.notificacoes;

/** E-mail montado, pronto para o SMTP: versao HTML e versao texto. */
public record EmailPronto(String para, String assunto, String html, String texto) {}
