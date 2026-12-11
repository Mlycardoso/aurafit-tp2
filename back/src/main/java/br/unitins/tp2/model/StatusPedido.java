package br.unitins.tp2.model;

import java.util.Set;

/**
 * Status do pedido (V10). Fluxo da Fase 2.6: AGUARDANDO_PAGAMENTO -> PAGO -> ENVIADO; AGUARDANDO_PAGAMENTO ->
 * RECUSADO, EXPIRADO ou CANCELADO; PAGO -> CANCELADO (com reembolso). PENDENTE: pedidos anteriores a Fase 2.6,
 * sem pagamento registrado; continuam podendo ser enviados.
 */
public enum StatusPedido {
    PENDENTE, AGUARDANDO_PAGAMENTO, PAGO, RECUSADO, EXPIRADO, CANCELADO, ENVIADO;

    /** Status que o admin ainda precisa enviar (contam em "pendentes" e "atrasados"). */
    public static final Set<StatusPedido> A_ENVIAR = Set.of(PENDENTE, PAGO);

    public boolean podeSerEnviado() { return A_ENVIAR.contains(this); }
}
