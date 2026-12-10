-- V5: GTIN do produto e tabela nutricional (1:1 com produto).
--
-- gtin: so digitos, com 8, 12, 13 ou 14 posicoes (EAN-8, UPC-A, EAN-13, GTIN-14). O digito verificador
-- e validado no back-end (ProdutoServiceImpl/Gtin); aqui ficam o formato e a unicidade quando preenchido.
-- Produtos existentes ficam com gtin NULL: o indice unico parcial ignora os nulos.
--
-- produto_nutricao: valores por porcao, com a unidade no nome da coluna. Somente as regras fisicas
-- viram CHECK (porcao > 0, nutrientes >= 0, proteina <= porcao). As regras de sanidade (proteina 50-95%
-- da porcao, kcal ~ 4P+4C+9G) sao apenas avisos na tela do admin, porque rotulos reais arredondam.
-- Em CHECK, coluna NULL nao viola "coluna >= 0"; por isso os nutrientes opcionais nao precisam de IS NULL.
-- fonte = MANUAL ou OPEN_FOOD_FACTS; importado_em e obrigatorio so para OPEN_FOOD_FACTS.
-- ON DELETE CASCADE: a tabela pertence ao produto (a API nunca apaga produtos; so a limpeza dos testes).
--
-- Locks: ADD COLUMN sem default e instantaneo; o CHECK e o indice leem a tabela produto (pequena),
-- bloqueando escritas por pouco tempo. CREATE INDEX CONCURRENTLY nao roda dentro da transacao do Flyway.
--
-- Reversao manual (nao ha migration "down" no Flyway Community):
--   DROP TABLE produto_nutricao;
--   DROP INDEX ux_produto_gtin;
--   ALTER TABLE produto DROP CONSTRAINT ck_produto_gtin_formato, DROP COLUMN gtin;
--   DELETE FROM flyway_schema_history WHERE version = '5';

ALTER TABLE produto ADD COLUMN gtin VARCHAR(14);

ALTER TABLE produto ADD CONSTRAINT ck_produto_gtin_formato
    CHECK (gtin IS NULL OR gtin ~ '^([0-9]{8}|[0-9]{12,14})$');

CREATE UNIQUE INDEX ux_produto_gtin ON produto (gtin) WHERE gtin IS NOT NULL;

CREATE TABLE produto_nutricao (
    produto_id             BIGINT        NOT NULL,
    porcao_g               NUMERIC(6, 2) NOT NULL,
    medida_caseira         VARCHAR(60),
    valor_energetico_kcal  NUMERIC(7, 2) NOT NULL,
    carboidratos_g         NUMERIC(6, 2) NOT NULL,
    acucares_totais_g      NUMERIC(6, 2),
    acucares_adicionados_g NUMERIC(6, 2),
    proteinas_g            NUMERIC(6, 2) NOT NULL,
    gorduras_totais_g      NUMERIC(6, 2) NOT NULL,
    gorduras_saturadas_g   NUMERIC(6, 2),
    gorduras_trans_g       NUMERIC(6, 2),
    fibra_alimentar_g      NUMERIC(6, 2),
    sodio_mg               NUMERIC(8, 2),
    fonte                  VARCHAR(20)   NOT NULL,
    importado_em           TIMESTAMP(6),
    atualizado_em          TIMESTAMP(6)  NOT NULL,
    CONSTRAINT pk_produto_nutricao PRIMARY KEY (produto_id),
    CONSTRAINT fk_produto_nutricao_produto FOREIGN KEY (produto_id) REFERENCES produto (id) ON DELETE CASCADE,
    CONSTRAINT ck_produto_nutricao_porcao CHECK (porcao_g > 0),
    CONSTRAINT ck_produto_nutricao_nao_negativos CHECK (
        valor_energetico_kcal >= 0 AND carboidratos_g >= 0 AND acucares_totais_g >= 0
        AND acucares_adicionados_g >= 0 AND proteinas_g >= 0 AND gorduras_totais_g >= 0
        AND gorduras_saturadas_g >= 0 AND gorduras_trans_g >= 0 AND fibra_alimentar_g >= 0 AND sodio_mg >= 0),
    CONSTRAINT ck_produto_nutricao_proteina CHECK (proteinas_g <= porcao_g),
    CONSTRAINT ck_produto_nutricao_fonte CHECK (fonte IN ('MANUAL', 'OPEN_FOOD_FACTS')),
    CONSTRAINT ck_produto_nutricao_importacao CHECK (
        (fonte = 'MANUAL' AND importado_em IS NULL) OR (fonte = 'OPEN_FOOD_FACTS' AND importado_em IS NOT NULL))
);
