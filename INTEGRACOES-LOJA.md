# Loja AuraFit

A vitrine fica em `/loja` e também abre pela raiz. O acesso à API administrativa exige role `ADMIN`; checkout e histórico do cliente exigem role `CLIENTE`. A configuração local está em [KEYCLOAK.md](KEYCLOAK.md).

## Disponível

- Catálogo pela API pública `/vitrine`, com busca (sem diferenciar acentos), filtros (tipo, marca, sabor, peso, preço máximo), ordenação e paginação **no servidor**. Filtros e página ficam na URL (`/loja?busca=&categoria=&marca=&sabor=&peso=&precoMax=&ordenar=&pagina=`), então podem ser compartilhados e voltam com o botão "voltar".
- O contrato público (`ProdutoVitrine`) não expõe estoque exato nem fornecedores: informa `disponibilidade` (DISPONIVEL, ULTIMAS_UNIDADES, ESGOTADO ou INDISPONIVEL), `vendavel` e `limiteCompra` (10 unidades por produto; o mesmo limite é conferido de novo pela API ao criar o pedido).
- Só aparece na vitrine o produto à venda: produto ativo, categoria ativa e marca ativa (ou sem marca). Produto fora de venda aberto por link direto mostra "Indisponível", sem botão de compra.
- Carrinho e favoritos por ID persistidos no navegador; esses dados permanecem locais ao sair da conta. O carrinho é conferido no servidor (`POST /vitrine/carrinho/validar`) sempre que muda; item indisponível, esgotado ou acima do limite bloqueia o checkout com a mensagem do servidor. Os favoritos são carregados por `ids`.
- "Minha conta": o cliente altera nome, telefone e endereço e troca a senha. A troca encerra as outras sessões e mantém a atual.
- Recuperação de senha ("Esqueci minha senha"): link de uso único por e-mail, válido por 30 minutos.
- E-mails transacionais: boas-vindas, pedido recebido, pedido enviado, recuperação e alteração de senha. A API grava cada e-mail no outbox, na mesma transação da ação, e o serviço `notificacoes` envia pela fila. Se o RabbitMQ ou o SMTP estiverem fora do ar, o pedido não falha. Os e-mails de pagamento (aguardando Pix/boleto, aprovado, recusado, expirado/cancelado) têm templates prontos e só são disparados a partir da Fase 2.6. Detalhes em [docs/EMAILS.md](docs/EMAILS.md).
- Login, cadastro e logout intermediados pela API; o navegador não acessa o Keycloak. Login e cadastro têm limite de tentativas; a renovação de sessão tem um limite mais folgado (veja [KEYCLOAK.md](KEYCLOAK.md)).
- Endereço do cliente usado para criar o snapshot de entrega do pedido. Cidade e UF vêm só da consulta de CEP feita pela API; se o serviço de CEP estiver fora do ar, a API responde 503, o cadastro e "Minha conta" mantêm o que foi digitado e oferecem "Tentar novamente" (CEPs já confirmados nas últimas 24 h continuam funcionando).
- Checkout com entrega normal ou rápida, resumo e confirmação do pedido.
- Tela “Meus pedidos” para clientes e “Produtos vendidos” para ADMIN, com paginação, filtros e atualização de status.
- Imagens PNG/JPEG de produto armazenadas em S3 compatível; veja [TRABALHO-05-S3.md](TRABALHO-05-S3.md). A URL com `?v=` da versão atual é servida com cache imutável.

## Regras de entrega e pagamento

Frete e prazo são definidos só no back-end (`TipoEntrega`) e o checkout os lê de `GET /pedidos/opcoes-entrega`:

- Normal: frete de R$ 14,90 e previsão de 7 dias úteis.
- Rápida: frete de R$ 29,90 e previsão de 2 dias úteis.
- O prazo exclui sábado e domingo e não considera feriados.
- O status inicia como pendente; o administrador pode marcar o pedido como enviado (a data de envio fica registrada).
- Pagamento: ainda não implementado; hoje o sistema não coleta forma de pagamento e não faz cobrança. Na Fase 2.6 entra o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders: Pix (QR Code e copia-e-cola), cartão de crédito com parcelamento e boleto. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no `.env`. O valor cobrado é sempre calculado pelo back-end, e nenhum status de pagamento aparece sem vir do gateway configurado.

O backend valida produto à venda e estoque e desconta a quantidade dentro da transação do pedido. Pedido e itens guardam snapshots do nome e preço do produto, além do nome e endereço do cliente, para preservar o histórico.

## Fora do escopo atual

- Cotação de frete com transportadora (a Fase 2.6 traz frete por tabela de região/UF e peso, calculado no back-end).
- Sincronização de favoritos entre dispositivos.
- Variantes por SKU e galeria de múltiplas fotos.

As imagens `whey-hero.png` e `whey-pouch.png` são ilustrativas, não fotografias dos produtos. A aplicação não mostra avaliações, promoções, frete ou pagamentos fictícios. Quando o gateway simulado da Fase 2.6 estiver ativo, a interface mostra o selo "modo demonstração".

## Catálogo administrativo

- SKU único, sabor, peso líquido e estoque.
- Lista de produtos com filtro de situação (ativos, inativos ou todos).
- Inativação preserva produto, vínculos e imagem.
- Upload, visualização, download e remoção de uma imagem PNG/JPEG por produto via API e S3.
- O endpoint legado `DELETE /produtos/{id}` inativa o cadastro em vez de excluir fisicamente.
- Fornecedores também só são inativados (`PATCH /fornecedores/{id}/inativar` ou o `DELETE` legado), preservando os vínculos; reativação pela edição.
- Cliente com pedidos não pode ser excluído: a API orienta a inativá-lo.
