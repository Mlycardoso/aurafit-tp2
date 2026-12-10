package br.unitins.aurafit.notificacoes;

/**
 * Mensagem que nunca vai poder ser enviada (JSON quebrado, versao desconhecida, campo obrigatorio ausente,
 * link fora da loja). Vai direto para a DLQ, sem novas tentativas. A mensagem de erro nunca traz o
 * conteudo do evento (que tem dados pessoais e, na recuperacao de senha, o link secreto).
 */
public class EventoInvalido extends RuntimeException {
    public EventoInvalido(String motivo) {
        super(motivo, null, false, false);
    }
}
