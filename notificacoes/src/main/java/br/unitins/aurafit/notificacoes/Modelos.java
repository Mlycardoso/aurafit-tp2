package br.unitins.aurafit.notificacoes;

import java.util.Locale;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import br.unitins.aurafit.notificacoes.Eventos.*;
import io.quarkus.qute.Engine;
import io.quarkus.qute.Template;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Monta assunto, HTML e texto de cada tipo a partir dos templates Qute em
 * src/main/resources/templates/emails/ (um .html e um .txt por tipo, com o nome do tipo em minusculas).
 * No .html o Qute escapa os valores, entao nome de cliente ou de produto nao injeta HTML.
 */
@ApplicationScoped
public class Modelos {

    @Inject
    Engine engine;

    @ConfigProperty(name = "aurafit.public-url")
    String urlPublica;

    public EmailPronto montar(EventoLido evento) {
        String nome = evento.tipo().name().toLowerCase(Locale.ROOT);
        String assunto = assunto(evento);
        String html = renderizar("emails/" + nome + ".html", evento, assunto);
        String texto = renderizar("emails/" + nome + ".txt", evento, assunto);
        return new EmailPronto(evento.destinatario().email(), assunto, html, texto);
    }

    private String renderizar(String caminho, EventoLido evento, String assunto) {
        Template template = engine.getTemplate(caminho);
        if (template == null) throw new IllegalStateException("Template ausente: " + caminho);
        return template
                .data("d", evento.dados())
                .data("nome", Formatos.primeiroNome(evento.destinatario().nome()))
                .data("assunto", assunto)
                .data("urlLoja", urlPublica)
                .render();
    }

    static String assunto(EventoLido evento) {
        return switch (evento.dados()) {
            case BoasVindas d -> "Boas-vindas à AuraFit";
            case PedidoConfirmado d -> "Recebemos seu pedido #" + d.pedido().numero();
            case PedidoEnviado d -> "Seu pedido #" + d.pedido().numero() + " está a caminho";
            case RecuperarSenha d -> "Redefinição de senha da AuraFit";
            case SenhaAlterada d -> "Sua senha da AuraFit foi alterada";
            case Contato d -> "Contato pelo site: " + d.assunto();
            case AguardandoPagamento d -> "Pedido #" + d.pedido().numero() + " aguardando pagamento";
            case PagamentoAprovado d -> "Pagamento aprovado: pedido #" + d.pedido().numero();
            case PagamentoRecusado d -> "Pagamento não aprovado: pedido #" + d.pedido().numero();
            case PedidoCancelado d -> ("EXPIRADO".equals(d.motivo()) ? "Pedido #" + d.pedido().numero() + " expirado"
                    : "Pedido #" + d.pedido().numero() + " cancelado");
            default -> throw new IllegalStateException("Tipo sem assunto: " + evento.tipo());
        };
    }
}
