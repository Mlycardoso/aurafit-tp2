package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.model.EmailOutbox;
import br.unitins.tp2.model.Pedido;
import br.unitins.tp2.model.TipoEmail;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

/**
 * Grava eventos de e-mail no outbox (V8) dentro da transacao de quem chama: se a operacao for desfeita,
 * o e-mail tambem e. A publicacao no RabbitMQ acontece depois, fora da requisicao.
 */
@ApplicationScoped
public class EmailOutboxService {
    @Inject EntityManager entityManager;
    @Inject ObjectMapper json;

    @ConfigProperty(name = "aurafit.public-url")
    String publicUrl;

    @Transactional(Transactional.TxType.MANDATORY)
    public UUID registrar(TipoEmail tipo, String email, String nome, Object dados) {
        OffsetDateTime agora = OffsetDateTime.now();
        EmailOutbox evento = new EmailOutbox();
        evento.eventoId = UUID.randomUUID();
        evento.tipo = tipo;
        evento.destinatario = email.strip().toLowerCase(Locale.ROOT);
        evento.criadoEm = agora;
        evento.proximaTentativa = agora;
        var envelope = new EmailEventos.Envelope(EmailEventos.VERSAO, evento.eventoId, tipo, agora,
                new EmailEventos.Destinatario(evento.destinatario, nome), dados);
        try {
            evento.payload = json.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Evento de e-mail invalido: " + tipo, e);
        }
        entityManager.persist(evento);
        return evento.eventoId;
    }

    /** URL publica da loja (sem barra no fim), para os links dos e-mails. */
    public String url(String caminho) {
        String base = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
        return base + caminho;
    }

    public EmailEventos.Pedido resumo(Pedido pedido) {
        var itens = pedido.itens.stream().map(i -> new EmailEventos.Item(i.nomeProduto, i.sku, i.quantidade, i.precoUnitario,
                i.precoUnitario.multiply(BigDecimal.valueOf(i.quantidade)))).toList();
        BigDecimal subtotal = itens.stream().map(EmailEventos.Item::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new EmailEventos.Pedido(pedido.getId(), pedido.dataHora, pedido.tipoEntrega.name(), subtotal, pedido.frete,
                pedido.total, pedido.prazoEntrega, pedido.municipio, pedido.estado, pedido.dataEnvio, itens,
                url("/loja/meus-pedidos/" + pedido.getId()),
                pedido.desconto != null && pedido.desconto.signum() > 0 ? pedido.desconto : null,
                pedido.desconto != null && pedido.desconto.signum() > 0 ? pedido.cupomCodigo : null);
    }
}
