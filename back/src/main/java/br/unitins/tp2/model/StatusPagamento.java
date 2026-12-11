package br.unitins.tp2.model;

import java.util.Set;

/** Status de uma tentativa de pagamento (V10), sempre vindo do gateway configurado. */
public enum StatusPagamento {
    /** Gravado antes da chamada ao gateway; sem resposta ainda (o job consulta de novo). */
    PROCESSANDO,
    /** Pix ou boleto gerado (ou cartao em analise), aguardando o pagador. */
    PENDENTE,
    APROVADO, RECUSADO, EXPIRADO, CANCELADO, REEMBOLSADO;

    public static final Set<StatusPagamento> EM_ABERTO = Set.of(PROCESSANDO, PENDENTE);

    public boolean emAberto() { return EM_ABERTO.contains(this); }
}
