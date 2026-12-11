-- V2: chave primaria composta em produto_fornecedor.
-- A V1 criou a tabela de associacao sem PK, o que permitia o mesmo vinculo repetido.
--
-- Dados existentes: remove vinculos duplicados antes de criar a PK, mantendo uma linha de cada par.
-- Locks: ADD PRIMARY KEY bloqueia a tabela durante a criacao do indice; a tabela e pequena
-- (um vinculo por fornecedor de cada produto), entao o bloqueio e curto.
-- O indice ix_produto_fornecedor_pid fica redundante: a PK (produto_id, fornecedor_id) ja atende
-- buscas por produto_id. O ix_produto_fornecedor_fid continua (buscas por fornecedor).
--
-- Reversao manual (nao ha migration "down" no Flyway Community):
--   ALTER TABLE produto_fornecedor DROP CONSTRAINT pk_produto_fornecedor;
--   CREATE INDEX ix_produto_fornecedor_pid ON produto_fornecedor (produto_id);
--   DELETE FROM flyway_schema_history WHERE version = '2';

DELETE FROM produto_fornecedor a
    USING produto_fornecedor b
    WHERE a.produto_id = b.produto_id
      AND a.fornecedor_id = b.fornecedor_id
      AND a.ctid < b.ctid;

ALTER TABLE produto_fornecedor
    ADD CONSTRAINT pk_produto_fornecedor PRIMARY KEY (produto_id, fornecedor_id);

DROP INDEX IF EXISTS ix_produto_fornecedor_pid;
