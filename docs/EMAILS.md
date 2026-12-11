# E-mails transacionais da AuraFit (Fase 2.5)

A API não envia e-mail. Ela grava o evento numa tabela de saída (outbox) na mesma transação da ação: cadastro, pedido, envio ou senha. Um job publica esses eventos no RabbitMQ, e o serviço `notificacoes/` consome a fila, monta o e-mail pelos templates e envia por SMTP. Na VPS local, o SMTP é o Mailpit, que captura tudo e não envia nada para a internet.

```
API (transação) ──► email_outbox (V8) ──job 5 s──► exchange aurafit.emails ──► fila aurafit.emails ──► notificacoes ──► SMTP
                                                                                   │ rejeitada
                                                                                   ▼
                                                                    aurafit.emails.dlx ──► aurafit.emails.dlq (14 dias)
```

## Garantias

- **Nada se perde com o RabbitMQ fora do ar:** o pedido é criado normalmente (201) e o evento fica no outbox. O job tenta de novo com espera crescente (5 s até 15 min) e só marca o evento como publicado depois da confirmação do broker (publisher confirms). As mensagens são persistentes.
- **Pelo menos uma vez:** um mesmo evento pode chegar duas vezes. O `notificacoes` guarda o `eventoId` de cada e-mail enviado (tabela `email_enviado`, banco `notificacoes`, 30 dias) e descarta repetições.
- **Falhas:**
  - SMTP fora do ar: o `notificacoes` faz 5 tentativas com espera crescente (cerca de 1 min no total). Se todas falharem, a mensagem vai para a DLQ.
  - Mensagem inválida (versão, tipo, e-mail ou link fora da URL pública): vai direto para a DLQ, sem nova tentativa.
- **Ordem:** não é garantida entre eventos diferentes, e cada e-mail é independente.

## Contrato da mensagem (versão 1)

Fonte: `back/.../dto/EmailEventos.java` (produtor) e `notificacoes/.../Eventos.java` (consumidor). Ao mudar um campo, mude os dois lados e este documento. Uma mudança incompatível exige `versao: 2`.

Propriedades AMQP: `message_id` = `eventoId`, `content_type` = `application/json`, `delivery_mode` = 2, routing key `email`.

```json
{
  "versao": 1,
  "eventoId": "uuid",
  "tipo": "PEDIDO_CONFIRMADO",
  "criadoEm": "2026-12-10T17:30:00-03:00",
  "destinatario": { "email": "cliente@example.com", "nome": "Nome do cliente" },
  "dados": { "...": "conforme o tipo" }
}
```

**Nunca** entram na mensagem: senha, CPF, telefone, endereço completo (só cidade e UF), token de sessão, dados de cartão ou retorno bruto do gateway. O único segredo aceito é o link de recuperação de senha, que é de uso único e vale 30 minutos. Os logs das duas aplicações registram só `eventoId` e `tipo`.

Os links (`urlLoja`, `urlPedido`, `link`, `urlRecuperar`) precisam começar pela URL pública (`PUBLIC_URL`). O `boletoUrl` precisa usar `https`. Caso contrário, o `notificacoes` recusa a mensagem.

## Tipos

| Tipo | Quando | `dados` | Assunto |
|---|---|---|---|
| `BOAS_VINDAS` | Cadastro do cliente | `urlLoja` | Boas-vindas à AuraFit |
| `PEDIDO_CONFIRMADO` | Pedido criado, antes da Fase 2.6 (não é mais disparado: o pedido nasce aguardando pagamento) | `pedido` | Recebemos seu pedido #N |
| `PEDIDO_ENVIADO` | ADMIN marca como enviado | `pedido` | Seu pedido #N está a caminho |
| `RECUPERAR_SENHA` | `POST /auth/recuperar-senha` (conta CLIENTE ativa) | `link`, `expiraEm` | Redefinição de senha da AuraFit |
| `SENHA_ALTERADA` | Redefinição pelo link ou troca em "Minha conta" | `alteradaEm`, `urlRecuperar` | Sua senha da AuraFit foi alterada |
| `PEDIDO_AGUARDANDO_PAGAMENTO` | Fase 2.6: Pix ou boleto gerado pelo gateway (cartão não manda) | `pedido`, `forma` (`PIX`, `BOLETO` ou `CARTAO`), `pixCopiaECola`, `boletoUrl`, `expiraEm` | Pedido #N aguardando pagamento |
| `PAGAMENTO_APROVADO` | Fase 2.6: gateway aprova | `pedido`, `forma` | Pagamento aprovado: pedido #N |
| `PAGAMENTO_RECUSADO` | Fase 2.6: gateway recusa | `pedido`, `forma`, `motivo` (texto curto e amigável) | Pagamento não aprovado: pedido #N |
| `PEDIDO_CANCELADO` | Fase 2.6: prazo vence, pedido é cancelado ou pagamento é reembolsado | `pedido`, `motivo` (`EXPIRADO`, `CANCELADO`, `REEMBOLSADO` ou `REEMBOLSO_AUTOMATICO`) | Pedido #N expirado, cancelado ou reembolsado |

Os quatro últimos são disparados pelo `PagamentoService` da API, sempre a partir do status devolvido pelo gateway configurado. `PEDIDO_CANCELADO` sai quando o pedido expira, o cliente cancela, o admin confirma o reembolso total ou o gateway aprova um pagamento depois do encerramento; a recusa na última tentativa encerra o pedido só com o `PAGAMENTO_RECUSADO`.

`pedido` é o resumo do snapshot do pedido, nunca o cadastro atual:

- `numero`, `dataHora`, `tipoEntrega`, `subtotal`, `frete`, `total`, `prazoEntrega`;
- `cidade` e `uf`, `dataEnvio`, `urlPedido`;
- `desconto` e `cupom` (Fase 2.6, opcionais): só vêm quando o pedido usou cupom, com `desconto` maior que zero. O e-mail mostra a linha "Desconto (cupom X)" entre o subtotal e o frete;
- `itens`: lista com `nome`, `sku`, `quantidade`, `precoUnitario` e `subtotal`.

## Templates

`notificacoes/src/main/resources/templates/emails/`: cada tipo tem uma versão `.html` e uma `.txt`, montadas sobre `base.html`/`base.txt`. Os parciais são `_pedido` (itens e totais) e `_botao`.

- O Qute escapa o HTML de todos os valores.
- O layout usa tabela e estilos inline e funciona em 375 px.
- Datas aparecem no horário de Brasília e valores em reais.

Ao incluir outro template, use o nome com extensão (`emails/base.txt`). Sem a extensão, o Qute escolhe o `.html`.

## Operação

Comandos da VPS (fila, DLQ, reprocessamento, SMTP real) em `docs/DEPLOY_VPS_LOCAL.md`, seção "E-mails". Modo de desenvolvimento em `notificacoes/AGENTS.md`.

## Contato pelo site (V13)

O formulário de `/loja/contato` chama `POST /contato` (público, limitado a 3 por minuto por IP no Nginx). A API valida os campos e grava um evento `CONTATO` no outbox, endereçado a `AURAFIT_ADMIN_EMAIL`. O e-mail leva nome, e-mail para resposta, assunto e mensagem do cliente, e é a única mensagem que traz o e-mail de um cliente, porque o admin precisa responder. Nada mais fica gravado além do outbox.
