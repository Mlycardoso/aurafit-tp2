package br.unitins.aurafit.notificacoes;

import java.util.UUID;

/** Evento ja validado: envelope e dados convertidos para o record do tipo. */
public record EventoLido(UUID eventoId, TipoEmail tipo, Eventos.Destinatario destinatario, Object dados) {}
