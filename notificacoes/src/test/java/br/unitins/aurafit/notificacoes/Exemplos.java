package br.unitins.aurafit.notificacoes;

import java.util.UUID;

/** Eventos ficticios no formato que a API publica (contrato versao 1). */
final class Exemplos {
    private Exemplos() {}

    static final String LOJA = "http://localhost:4200";

    static String envelope(UUID id, String tipo, String email, String nome, String dados) {
        return """
                {"versao":1,"eventoId":"%s","tipo":"%s","criadoEm":"2026-12-10T13:00:00Z",
                 "destinatario":{"email":"%s","nome":%s},"dados":%s}
                """.formatted(id, tipo, email, nome == null ? "null" : "\"" + nome + "\"", dados);
    }

    static String pedido(String extras) {
        return """
                {"pedido":{"numero":1042,"dataHora":"2026-12-10T13:00:00Z","tipoEntrega":"RAPIDA",
                  "subtotal":179.80,"frete":24.90,"total":204.70,"prazoEntrega":"2026-12-12",
                  "cidade":"Palmas","uf":"TO","dataEnvio":"2026-12-11T15:30:00Z",
                  "itens":[{"nome":"Whey Teste Chocolate 900 g","sku":"TESTE-CHOC-900","quantidade":2,
                            "precoUnitario":89.90,"subtotal":179.80}],
                  "urlPedido":"http://localhost:4200/loja/meus-pedidos/7"}%s}
                """.formatted(extras);
    }

    static String dados(TipoEmail tipo) {
        return switch (tipo) {
            case BOAS_VINDAS -> "{\"urlLoja\":\"" + LOJA + "\"}";
            case PEDIDO_CONFIRMADO, PEDIDO_ENVIADO -> pedido("");
            case RECUPERAR_SENHA -> "{\"link\":\"" + LOJA + "/redefinir-senha#token=tokenficticio123\",\"expiraEm\":\"2026-12-10T13:30:00Z\"}";
            case SENHA_ALTERADA -> "{\"alteradaEm\":\"2026-12-10T13:10:00Z\",\"urlRecuperar\":\"" + LOJA + "/recuperar-senha\"}";
            case PEDIDO_AGUARDANDO_PAGAMENTO -> pedido(",\"forma\":\"PIX\",\"pixCopiaECola\":\"00020126PIXFICTICIO\",\"boletoUrl\":null,\"expiraEm\":\"2026-12-10T14:00:00Z\"");
            case PAGAMENTO_APROVADO -> pedido(",\"forma\":\"CARTAO\"");
            case PAGAMENTO_RECUSADO -> pedido(",\"forma\":\"CARTAO\",\"motivo\":\"Saldo insuficiente\"");
            case PEDIDO_CANCELADO -> pedido(",\"motivo\":\"EXPIRADO\"");
            case CONTATO -> "{\"nome\":\"Ana Teste\",\"email\":\"ana.teste@example.com\",\"assunto\":\"Dúvida sobre entrega\",\"mensagem\":\"Olá, qual o prazo para Palmas?\\nObrigada.\",\"enviadoEm\":\"2026-12-10T13:00:00Z\"}";
        };
    }
}
