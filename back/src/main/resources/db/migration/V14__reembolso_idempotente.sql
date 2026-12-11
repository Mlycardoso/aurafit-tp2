ALTER TABLE pagamento
    ADD COLUMN reembolso_idempotency_key UUID UNIQUE,
    ADD COLUMN reembolso_processando BOOLEAN NOT NULL DEFAULT FALSE;
