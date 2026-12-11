package br.unitins.tp2.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.TipoGateway;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

/**
 * Mercado Pago em modo teste (sandbox), pela API Orders (PAGAMENTO_GATEWAY=mercadopago). Toda chamada leva
 * {@code X-Idempotency-Key}. Recusa definitiva (4xx na criacao, order "failed") volta como RECUSADO; falha de rede
 * ou 5xx vira excecao (resposta desconhecida: o job consulta de novo com a mesma chave). Sem webhook: o job de
 * consulta e a via principal. Nunca registra token, CPF, e-mail ou a resposta bruta: so status e ids.
 */
@ApplicationScoped
@Typed(MercadoPagoGateway.class)
public class MercadoPagoGateway implements GatewayPagamento {
    private static final Logger LOG = Logger.getLogger(MercadoPagoGateway.class);
    static final String RECUSA_PADRAO = "O pagamento não foi aprovado. Confira os dados ou use outra forma de pagamento.";

    @ConfigProperty(name = "MP_ACCESS_TOKEN") java.util.Optional<String> tokenConfigurado;
    String accessToken;

    @jakarta.annotation.PostConstruct
    void lerToken() { if (accessToken == null) accessToken = tokenConfigurado.map(String::strip).orElse(""); }
    @ConfigProperty(name = "aurafit.mercadopago.url", defaultValue = "https://api.mercadopago.com") String url;
    @ConfigProperty(name = "aurafit.mercadopago.timeout-segundos", defaultValue = "15") int timeoutSegundos;
    @Inject ObjectMapper mapper;

    private volatile HttpClient client;

    @Override public TipoGateway tipo() { return TipoGateway.MERCADO_PAGO; }

    public boolean configurado() { return accessToken != null && !accessToken.isBlank(); }

    @Override
    public Resultado criar(NovaCobranca c) {
        ObjectNode corpo = mapper.createObjectNode();
        corpo.put("type", "online");
        corpo.put("processing_mode", "automatic");
        corpo.put("external_reference", c.referencia());
        corpo.put("total_amount", valor(c.valor()));
        ObjectNode payer = corpo.putObject("payer");
        Pagador p = c.pagador();
        if (p != null) {
            payer.put("email", p.email());
            // Nome em todas as formas: no sandbox, o primeiro nome (APRO, OTHE...) define o resultado.
            payer.put("first_name", p.primeiroNome());
            payer.put("last_name", p.sobrenome() == null || p.sobrenome().isBlank() ? p.primeiroNome() : p.sobrenome());
            if (c.forma() == FormaPagamento.BOLETO) {
                payer.putObject("identification").put("type", "CPF").put("number", p.cpf());
                Endereco e = p.endereco();
                if (e != null) {
                    ObjectNode a = payer.putObject("address");
                    a.put("zip_code", e.cep()); a.put("street_name", e.logradouro()); a.put("street_number", e.numero());
                    a.put("neighborhood", e.bairro()); a.put("city", e.cidade()); a.put("state", e.uf());
                }
            }
        }
        ObjectNode pagamento = corpo.putObject("transactions").putArray("payments").addObject();
        pagamento.put("amount", valor(c.valor()));
        ObjectNode metodo = pagamento.putObject("payment_method");
        switch (c.forma()) {
            case PIX -> { metodo.put("id", "pix"); metodo.put("type", "bank_transfer"); pagamento.put("expiration_time", iso(c.validade())); }
            case BOLETO -> { metodo.put("id", "boleto"); metodo.put("type", "ticket"); pagamento.put("expiration_time", iso(c.validade())); }
            case CARTAO -> {
                Cartao cartao = c.cartao();
                if (cartao == null || cartao.token() == null) {
                    // Repeticao sem token (job): a mesma chave devolve a order original.
                    metodo.put("id", cartao == null ? "master" : cartao.bandeira());
                    metodo.put("type", "credit_card");
                    metodo.put("token", "repeticao");
                } else {
                    metodo.put("id", cartao.bandeira());
                    metodo.put("type", "credit_card");
                    metodo.put("token", cartao.token());
                }
                metodo.put("installments", cartao == null ? 1 : cartao.parcelas());
            }
        }
        HttpResponse<String> r = enviar(HttpRequest.newBuilder(URI.create(url + "/v1/orders"))
                .header("X-Idempotency-Key", c.chave().toString())
                .POST(HttpRequest.BodyPublishers.ofString(corpo.toString())));
        if (r.statusCode() >= 400 && r.statusCode() < 500 && r.statusCode() != 409 && r.statusCode() != 429) {
            JsonNode erro = ler(r);
            LOG.warnf("Mercado Pago recusou a criacao (%d, %s).", r.statusCode(), texto(erro.path("errors").path(0), "code"));
            // Order criada com pagamento recusado vem com o corpo da order: aproveita o id.
            if (erro.hasNonNull("id")) return resultado(erro);
            return new Resultado(null, null, StatusPagamento.RECUSADO, cortar(texto(erro.path("errors").path(0), "code"), 60),
                    RECUSA_PADRAO, null, null, null, null, null);
        }
        return resultado(exigirOk(r));
    }

    @Override
    public Resultado consultar(String id) {
        return resultado(exigirOk(enviar(HttpRequest.newBuilder(URI.create(url + "/v1/orders/" + seguro(id))).GET())));
    }

    @Override
    public Resultado cancelar(String id, UUID chave) {
        HttpResponse<String> r = enviar(HttpRequest.newBuilder(URI.create(url + "/v1/orders/" + seguro(id) + "/cancel"))
                .header("X-Idempotency-Key", chave.toString()).POST(HttpRequest.BodyPublishers.noBody()));
        if (r.statusCode() == 409 || r.statusCode() == 400) {
            Resultado atual = consultar(id);
            if (atual.status() == StatusPagamento.APROVADO) throw new ConflitoException("Pagamento aprovado não pode ser cancelado.");
            return atual;
        }
        return resultado(exigirOk(r));
    }

    @Override
    public Resultado reembolsar(String id, UUID chave) {
        HttpResponse<String> r = enviar(HttpRequest.newBuilder(URI.create(url + "/v1/orders/" + seguro(id) + "/refund"))
                .header("X-Idempotency-Key", chave.toString()).POST(HttpRequest.BodyPublishers.noBody()));
        if (r.statusCode() == 409) {
            Resultado atual = consultar(id);
            if (atual.status() == StatusPagamento.REEMBOLSADO) return atual;
            throw new ConflitoException("O Mercado Pago não confirmou o reembolso.");
        }
        return resultado(exigirOk(r));
    }

    // ---------------------------------------------------------------- resposta

    Resultado resultado(JsonNode o) {
        JsonNode pag = o.path("transactions").path("payments").path(0);
        JsonNode metodo = pag.path("payment_method");
        String statusOrder = texto(o, "status");
        String detalhe = texto(o, "status_detail");
        if (detalhe == null) detalhe = texto(pag, "status_detail");
        StatusPagamento status = status(statusOrder, texto(pag, "status"));
        String motivo = status == StatusPagamento.RECUSADO ? motivo(detalhe) : null;
        OffsetDateTime expira = null;
        String exp = texto(pag, "date_of_expiration");
        if (exp != null) try { expira = OffsetDateTime.parse(exp); } catch (RuntimeException ignorado) { /* formato inesperado */ }
        String ticket = texto(metodo, "ticket_url");
        boolean boleto = "ticket".equals(texto(metodo, "type"));
        return new Resultado(texto(o, "id"), texto(pag, "id"), status, cortar(detalhe, 60), motivo,
                texto(metodo, "qr_code"), texto(metodo, "qr_code_base64"),
                boleto ? ticket : null, boleto ? cortar(primeiro(texto(metodo, "digitable_line"), texto(metodo, "barcode_content")), 80) : null,
                expira);
    }

    static StatusPagamento status(String order, String pagamento) {
        String s = order == null ? "" : order.toLowerCase(Locale.ROOT);
        String p = pagamento == null ? "" : pagamento.toLowerCase(Locale.ROOT);
        if (s.equals("processed") || p.equals("processed") || p.equals("approved")) return StatusPagamento.APROVADO;
        if (s.equals("failed") || p.equals("failed") || p.equals("rejected")) return StatusPagamento.RECUSADO;
        if (s.equals("canceled") || s.equals("cancelled")) return StatusPagamento.CANCELADO;
        if (s.equals("expired")) return StatusPagamento.EXPIRADO;
        if (s.equals("refunded")) return StatusPagamento.REEMBOLSADO;
        if (s.isEmpty()) return StatusPagamento.PROCESSANDO;
        return StatusPagamento.PENDENTE; // created, processing, action_required
    }

    static String motivo(String detalhe) {
        if (detalhe == null) return RECUSA_PADRAO;
        return switch (detalhe) {
            case "insufficient_amount", "cc_rejected_insufficient_amount" -> "Saldo insuficiente no cartão.";
            case "bad_filled_security_code", "cc_rejected_bad_filled_security_code" -> "Código de segurança inválido.";
            case "bad_filled_date", "cc_rejected_bad_filled_date" -> "Data de validade inválida.";
            case "bad_filled_other", "cc_rejected_bad_filled_other" -> "Confira os dados do cartão.";
            case "call_for_authorize", "cc_rejected_call_for_authorize" -> "O emissor pediu autorização. Fale com o banco do cartão.";
            case "card_disabled", "cc_rejected_card_disabled" -> "Cartão desativado. Fale com o banco do cartão.";
            case "duplicated_payment", "cc_rejected_duplicated_payment" -> "Pagamento duplicado.";
            case "high_risk", "cc_rejected_high_risk" -> "Pagamento recusado pela análise de segurança.";
            default -> "O pagamento foi recusado pelo emissor do cartão.";
        };
    }

    // ---------------------------------------------------------------- http

    private HttpResponse<String> enviar(HttpRequest.Builder b) {
        if (!configurado()) throw new IllegalStateException("MP_ACCESS_TOKEN vazio");
        try {
            return client().send(b.timeout(Duration.ofSeconds(timeoutSegundos))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Mercado Pago indisponivel", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Mercado Pago interrompido", e);
        }
    }

    private JsonNode exigirOk(HttpResponse<String> r) {
        if (r.statusCode() / 100 != 2) {
            LOG.warnf("Mercado Pago respondeu %d.", r.statusCode());
            throw new IllegalStateException("Mercado Pago respondeu " + r.statusCode());
        }
        return ler(r);
    }

    private JsonNode ler(HttpResponse<String> r) {
        try { return mapper.readTree(r.body() == null ? "{}" : r.body()); }
        catch (IOException e) { return mapper.createObjectNode(); }
    }

    private HttpClient client() {
        if (client == null) client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return client;
    }

    private static String seguro(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) throw new IllegalArgumentException("Order inválida.");
        return id;
    }

    private static String valor(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP).toPlainString(); }

    private static String iso(Duration d) {
        Duration v = d == null ? Duration.ofMinutes(30) : d;
        return v.toDays() >= 1 && v.toHoursPart() == 0 && v.toMinutesPart() == 0 ? "P" + v.toDays() + "D" : "PT" + v.toMinutes() + "M";
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n == null ? null : n.get(campo);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static String primeiro(String a, String b) { return a != null ? a : b; }

    private static String cortar(String s, int max) { return s == null || s.length() <= max ? s : s.substring(0, max); }
}
