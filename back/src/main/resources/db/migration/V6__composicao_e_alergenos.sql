-- V6: composicao do produto, para os filtros da Fase 4.3 e a pagina do produto.
--
-- zero_lactose, vegano, sem_acucar: BOOLEAN anulavel (NULL = nao informado; nao confundir com FALSE).
-- ingredientes: texto livre do rotulo, ate 4000 caracteres (VARCHAR para casar com o Hibernate em validate).
-- produto_alergeno: lista controlada (CHECK) com o tipo da declaracao do rotulo: CONTEM ou PODE_CONTER
--   (tracos). Um alergeno aparece no maximo uma vez por produto (PK). Sem linha = nao declarado.
--   Mantenha os valores iguais aos enums Alergeno e TipoAlergeno.
-- Produtos existentes ficam com tudo NULL/sem alergenos: nada e inventado para eles.
--
-- Locks: ADD COLUMN sem default e instantaneo; a tabela nova nao bloqueia produto alem da FK.
--
-- Reversao manual (nao ha migration "down" no Flyway Community):
--   DROP TABLE produto_alergeno;
--   ALTER TABLE produto DROP COLUMN zero_lactose, DROP COLUMN vegano, DROP COLUMN sem_acucar, DROP COLUMN ingredientes;
--   DELETE FROM flyway_schema_history WHERE version = '6';

ALTER TABLE produto
    ADD COLUMN zero_lactose BOOLEAN,
    ADD COLUMN vegano       BOOLEAN,
    ADD COLUMN sem_acucar   BOOLEAN,
    ADD COLUMN ingredientes VARCHAR(4000);

CREATE TABLE produto_alergeno (
    produto_id BIGINT      NOT NULL,
    alergeno   VARCHAR(20) NOT NULL,
    tipo       VARCHAR(20) NOT NULL,
    CONSTRAINT pk_produto_alergeno PRIMARY KEY (produto_id, alergeno),
    CONSTRAINT fk_produto_alergeno_produto FOREIGN KEY (produto_id) REFERENCES produto (id) ON DELETE CASCADE,
    CONSTRAINT ck_produto_alergeno_lista CHECK (alergeno IN
        ('LEITE', 'SOJA', 'GLUTEN', 'OVO', 'AMENDOIM', 'CASTANHAS', 'PEIXE', 'CRUSTACEOS', 'LATEX')),
    CONSTRAINT ck_produto_alergeno_tipo CHECK (tipo IN ('CONTEM', 'PODE_CONTER'))
);

-- Filtro "sem alergeno X" da Fase 4.3: busca por alergeno.
CREATE INDEX ix_produto_alergeno_alergeno ON produto_alergeno (alergeno);
