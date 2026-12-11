package br.unitins.tp2.model;

import java.util.Set;

public enum StatusCupomUso {
    /** Pedido criado, aguardando pagamento: ja ocupa uma vaga dos limites. */
    RESERVADO,
    /** Pagamento aprovado: o uso conta de vez. */
    CONFIRMADO,
    /** Pedido expirado, recusado ou cancelado: a vaga volta. */
    LIBERADO;

    /** Usos que ocupam vaga nos limites total e por cliente. */
    public static final Set<StatusCupomUso> OCUPAM_VAGA = Set.of(RESERVADO, CONFIRMADO);
}
