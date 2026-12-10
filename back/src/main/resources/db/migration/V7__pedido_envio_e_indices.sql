-- Passo 11 da Fase 2: data de envio do pedido e indices da listagem do admin.
-- Pedidos ja enviados antes desta versao ficam com dataenvio NULL (a data nao foi registrada).

ALTER TABLE pedido ADD COLUMN dataenvio TIMESTAMP(6) WITH TIME ZONE;

-- Pedido pendente nunca tem data de envio.
ALTER TABLE pedido ADD CONSTRAINT ck_pedido_dataenvio_status
    CHECK (dataenvio IS NULL OR status = 'ENVIADO');

-- Lista padrao (mais recentes primeiro), com ou sem filtro de status.
CREATE INDEX ix_pedido_datahora        ON pedido (datahora DESC);
CREATE INDEX ix_pedido_status_datahora ON pedido (status, datahora DESC);
-- Pendentes por prazo: filtro "atrasados" e contador do painel.
CREATE INDEX ix_pedido_pendente_prazo  ON pedido (prazoentrega) WHERE status = 'PENDENTE';
-- Contador "enviados hoje".
CREATE INDEX ix_pedido_dataenvio       ON pedido (dataenvio) WHERE dataenvio IS NOT NULL;
