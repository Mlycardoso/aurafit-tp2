-- V4: indices da listagem de fornecedores (filtros por UF/municipio, busca e ordenacao pelo nome).
--
-- ix_fornecedor_municipio: fornecedor.id_municipio e FK sem indice desde a V1; atende o join com
--   municipio/estado nos filtros de UF e municipio.
-- ix_fornecedor_nome_lower: a busca e a ordenacao usam lower(nome).
--   A busca "contem" (LIKE '%x%') nao usa indice B-tree; ele atende a ordenacao paginada.
--
-- Dados existentes: nenhum ajuste. Locks: CREATE INDEX bloqueia escritas em fornecedor enquanto cria o
-- indice (o Flyway roda a migration numa transacao, entao CONCURRENTLY nao se aplica); a tabela e pequena.
--
-- Reversao manual (nao ha migration "down" no Flyway Community):
--   DROP INDEX ix_fornecedor_municipio;
--   DROP INDEX ix_fornecedor_nome_lower;
--   DELETE FROM flyway_schema_history WHERE version = '4';

CREATE INDEX ix_fornecedor_municipio ON fornecedor (id_municipio);
CREATE INDEX ix_fornecedor_nome_lower ON fornecedor (lower(nome));
