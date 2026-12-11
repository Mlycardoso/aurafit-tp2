-- V3: vinculo N:N entre marcas e categorias (tipos de whey).
-- Um produto so pode usar uma marca vinculada a sua categoria; a regra fica no ProdutoServiceImpl.
--
-- Dados existentes: cria os vinculos a partir dos produtos ja cadastrados (cada par marca/categoria
-- em uso), para que nenhum produto atual fique com marca nao vinculada.
-- Locks: so cria uma tabela nova e le produto (SELECT simples, sem bloquear escritas por muito tempo).
-- A PK (marca_id, categoria_id) atende buscas por marca; ix_marca_categoria_cid atende buscas por categoria.
--
-- Reversao manual (nao ha migration "down" no Flyway Community):
--   DROP TABLE marca_categoria;
--   DELETE FROM flyway_schema_history WHERE version = '3';

CREATE TABLE marca_categoria (
    marca_id     BIGINT NOT NULL,
    categoria_id BIGINT NOT NULL,
    CONSTRAINT pk_marca_categoria PRIMARY KEY (marca_id, categoria_id),
    CONSTRAINT fk_marca_categoria_marca FOREIGN KEY (marca_id) REFERENCES marca (id),
    CONSTRAINT fk_marca_categoria_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id)
);

CREATE INDEX ix_marca_categoria_cid ON marca_categoria (categoria_id);

INSERT INTO marca_categoria (marca_id, categoria_id)
SELECT DISTINCT id_marca, id_categoria
  FROM produto
 WHERE id_marca IS NOT NULL;
