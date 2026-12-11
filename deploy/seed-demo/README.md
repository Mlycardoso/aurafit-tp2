# Catálogo de demonstração

Cadastra 12 wheys reais pela API (login de admin com a senha do `.env`), sem SQL direto e sem migration. Não é executado automaticamente: rode só quando quiser popular a vitrine.

```bash
node deploy/seed-demo/seed-demo.mjs                # VPS local (http://localhost/api)
node deploy/seed-demo/seed-demo.mjs http://localhost:8080   # modo dev
```

- Precisa de Node 18+ e de `AURAFIT_ADMIN_PASSWORD` no `.env` (a senha nunca é impressa).
- Pode rodar de novo: categorias e marcas são achadas pelo nome e os produtos pelo SKU. Na segunda vez, o script atualiza os dados e preserva o estoque.
- Fotos: `imagens/<GTIN>.jpg`, enviadas só quando o produto ainda não tem foto. A pasta está no `.gitignore`: fotos de marcas nunca entram no Git. Sem a foto, a loja mostra a embalagem ilustrativa.

## Origem dos dados (`produtos.json`, consultado em 11/12/2026)

- **GTIN, porção e tabela nutricional:** rótulo transcrito no [Open Food Facts](https://world.openfoodfacts.org) (licença ODbL), pelo GTIN de cada produto. Campos ausentes no rótulo ficaram vazios, sem estimativa. Alergênicos só onde o rótulo os lista.
- **Nome, sabor e peso:** rótulo e página do produto no varejo. Onde o Open Food Facts divergia do catálogo do varejo para o mesmo GTIN (Essential 750 g; Vitafor), valeu a foto do rótulo; o Whey Fort 3W Neutro foi trocado pelo Paçoca (`skusRemovidos`: o antigo é inativado, não apagado).
- **Lactose:** só onde o rótulo diz "zero lactose" ou "contém lactose"; no resto, fica "Não informado". **Vegano:** não em todos, porque whey é derivado do leite.
- **Fotos:** catálogo público (VTEX) de farmácias de referência, buscado pelo GTIN, ou foto do Open Food Facts. Ficam só em `imagens/`, fora do Git.
- **Preço:** os sites oficiais das marcas não mostraram preço na consulta. Por isso, o preço é uma referência de varejo daquele dia, com a URL em `fontePreco`.
- **Estoque:** fictício, porque é estoque da loja de demonstração.
- **SKU:** código interno da AuraFit.
