package br.unitins.aurafit.notificacoes;

import java.util.regex.Pattern;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.aurafit.notificacoes.Eventos.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Converte o JSON da fila no evento e valida o que o e-mail precisa. Qualquer problema vira
 * {@link EventoInvalido} (vai para a DLQ). Os links internos precisam comecar pela URL publica da loja:
 * uma mensagem adulterada na fila nao consegue mandar o cliente para outro site.
 */
@ApplicationScoped
public class LeitorEventos {

    /** Sem espaco, sem CR/LF e sem os separadores de cabecalho de e-mail. */
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@<>,;:\"()\\[\\]\\\\]+@[^\\s@<>,;:\"()\\[\\]\\\\]+\\.[^\\s@<>,;:\"()\\[\\]\\\\]+$");

    @Inject
    ObjectMapper mapper;

    @ConfigProperty(name = "aurafit.public-url")
    String urlPublica;

    public EventoLido ler(String json) {
        Envelope envelope;
        try {
            envelope = mapper.readValue(json, Envelope.class);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new EventoInvalido("JSON do envelope invalido");
        }
        if (envelope == null) throw new EventoInvalido("Envelope vazio");
        if (envelope.versao() != Eventos.VERSAO) throw new EventoInvalido("Versao nao suportada: " + envelope.versao());
        if (envelope.eventoId() == null) throw new EventoInvalido("eventoId ausente");
        if (envelope.tipo() == null) throw new EventoInvalido("tipo ausente");
        Destinatario dest = envelope.destinatario();
        if (dest == null || dest.email() == null || dest.email().length() > 254 || !EMAIL.matcher(dest.email()).matches()) {
            throw new EventoInvalido("Destinatario invalido");
        }
        if (envelope.dados() == null || !envelope.dados().isObject()) throw new EventoInvalido("dados ausentes");

        Object dados;
        try {
            dados = mapper.treeToValue(envelope.dados(), Eventos.classeDos(envelope.tipo()));
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new EventoInvalido("dados invalidos para " + envelope.tipo());
        }
        validar(dados);
        return new EventoLido(envelope.eventoId(), envelope.tipo(), dest, dados);
    }

    private void validar(Object dados) {
        switch (dados) {
            case BoasVindas d -> linkDaLoja(d.urlLoja(), "urlLoja");
            case RecuperarSenha d -> {
                linkDaLoja(d.link(), "link");
                obrigatorio(d.expiraEm(), "expiraEm");
            }
            case Contato d -> {
                texto(d.nome(), "nome", 80);
                texto(d.email(), "email", 120);
                texto(d.assunto(), "assunto", 120);
                texto(d.mensagem(), "mensagem", 2000);
                obrigatorio(d.enviadoEm(), "enviadoEm");
                if (!d.email().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new EventoInvalido("email invalido");
                if (d.assunto().matches(".*[\\r\\n].*")) throw new EventoInvalido("assunto com quebra de linha");
            }
            case SenhaAlterada d -> {
                linkDaLoja(d.urlRecuperar(), "urlRecuperar");
                obrigatorio(d.alteradaEm(), "alteradaEm");
            }
            case AguardandoPagamento d -> {
                pedido(d.pedido());
                obrigatorio(d.forma(), "forma");
                obrigatorio(d.expiraEm(), "expiraEm");
                if (d.boletoUrl() != null && !d.boletoUrl().startsWith("https://")) {
                    throw new EventoInvalido("boletoUrl precisa ser https");
                }
                if (d.pixCopiaECola() != null && d.pixCopiaECola().length() > 1000) {
                    throw new EventoInvalido("pixCopiaECola grande demais");
                }
            }
            case PagamentoAprovado d -> {
                pedido(d.pedido());
                obrigatorio(d.forma(), "forma");
            }
            case PagamentoRecusado d -> {
                pedido(d.pedido());
                obrigatorio(d.forma(), "forma");
            }
            case PedidoCancelado d -> {
                pedido(d.pedido());
                if (!"EXPIRADO".equals(d.motivo()) && !"CANCELADO".equals(d.motivo())) {
                    throw new EventoInvalido("motivo deve ser EXPIRADO ou CANCELADO");
                }
            }
            case ComPedido d -> pedido(d.pedido());
            default -> throw new EventoInvalido("tipo sem validacao");
        }
    }

    private void pedido(Pedido p) {
        obrigatorio(p, "pedido");
        if (p.numero() <= 0) throw new EventoInvalido("numero do pedido invalido");
        obrigatorio(p.dataHora(), "pedido.dataHora");
        obrigatorio(p.tipoEntrega(), "pedido.tipoEntrega");
        obrigatorio(p.subtotal(), "pedido.subtotal");
        obrigatorio(p.frete(), "pedido.frete");
        obrigatorio(p.total(), "pedido.total");
        if (p.itens() == null || p.itens().isEmpty()) throw new EventoInvalido("pedido sem itens");
        for (Item item : p.itens()) {
            if (item == null || item.nome() == null || item.precoUnitario() == null || item.subtotal() == null
                    || item.quantidade() <= 0) {
                throw new EventoInvalido("item do pedido invalido");
            }
        }
        if (p.desconto() != null && p.desconto().signum() <= 0) throw new EventoInvalido("pedido.desconto invalido");
        if (p.cupom() != null && !p.cupom().matches("[A-Z0-9_-]{3,40}")) throw new EventoInvalido("pedido.cupom invalido");
        linkDaLoja(p.urlPedido(), "pedido.urlPedido");
    }

    private void linkDaLoja(String link, String campo) {
        obrigatorio(link, campo);
        String base = urlPublica.endsWith("/") ? urlPublica.substring(0, urlPublica.length() - 1) : urlPublica;
        if (!link.equals(base) && !link.startsWith(base + "/") && !link.startsWith(base + "#")) {
            throw new EventoInvalido(campo + " fora da URL publica da loja");
        }
    }

    private static void texto(String valor, String campo, int max) {
        if (valor == null || valor.isBlank()) throw new EventoInvalido(campo + " ausente");
        if (valor.length() > max) throw new EventoInvalido(campo + " grande demais");
    }

    private static void obrigatorio(Object valor, String campo) {
        if (valor == null || (valor instanceof String s && s.isBlank())) {
            throw new EventoInvalido(campo + " ausente");
        }
    }
}
