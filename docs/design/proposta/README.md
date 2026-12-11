## Proposta AuraFit · Rótulo transparente

Abra `index.html` diretamente no navegador. A proposta usa HTML e CSS locais, com o logo existente e marcadores neutros para as fotos do seed. Os produtos, valores, endereços, registros e resultados ilustram a hierarquia e a navegação. Os controles nativos permitem explorar estados locais. Filtros, CEP, EAN, força da senha, cálculo, dados do carrinho e envio são representados por exemplos estáticos.

### Conceito e decisões

- A home mostra uma ficha de exemplo ao lado da promessa “Escolha seu whey pelo que ele entrega.” O leitor encontra preço por dose, concentração e custo por 10 g antes de percorrer a vitrine.
- A vitrine mantém preço do pote, sabor e peso, e acrescenta três métricas de leitura rápida e seleção para comparação. O sabor aparece por escrito e em cor suave. Rosa identifica a ação principal. Menta e texto identificam atributos como “Zero lactose” e resultados favoráveis.
- O PDP segue a sequência foto, variante, preço, adicionar, raio-X, tabela e alérgenos. A tabela usa texto selecionável. Marcas de melhor valor incluem rótulos como “Menor”, “Maior” e “Empate”.
- A compra segue carrinho → endereço e entrega → confirmação. O histórico usa os dois estados existentes, Pendente e Enviado. A estimativa de duração parte da primeira dose.
- Essa hierarquia faz a AuraFit competir pela comparabilidade do rótulo e pelo rendimento. A maior evidência visual é dada à informação que ajuda a decidir antes de comprar.

### Critérios do raio-X

| Métrica | Cálculo proposto |
| --- | --- |
| Doses por pote | Peso líquido ÷ peso da porção, exibido como aproximação |
| Preço por dose | Preço do pote × peso da porção ÷ peso líquido |
| Proteína em peso | Proteína por porção ÷ peso da porção × 100 |
| Preço por 10 g | Preço por dose ÷ proteína por porção × 10 |
| Duração | Doses por pote ÷ doses por dia |
| Melhor custo-benefício | Menor custo por 10 g entre variantes elegíveis, calculado antes do arredondamento |

Exemplo de morango: R$ 99,00, 1.000 g de peso líquido e 23 g de proteína por porção de 30 g. O custo é R$ 2,97 por dose e aproximadamente R$ 1,29 por 10 g. O comparador usa a variante exata. Na calculadora, as doses do suplemento ilustram a diferença entre meta e ingestão alimentar com uma hipótese explícita, a ser validada na Fase 3.5.

### Mapa de tokens para styles.scss

| Grupo | Valores propostos |
| --- | --- |
| Ação | Rosa #bc2457, hover #982047 |
| Menta | #deeee7 e #a8cdbb |
| Texto | #292d2c e suave #52615a |
| Superfície | Papel #ffffff, fundo #f8f9f5 |
| Bordas | Divisão #d4dad5, controles #78847d |
| Semântica | Sucesso #235b45, alerta #704608, erro #a01d38 |
| Sabores | Chocolate #ece1d7, baunilha #f5ebce, morango #f7e0e6, cookies #ebe4ef, doce de leite #f3dfca, sem sabor #e8ece8 |
| Tipografia | Inter, Segoe UI, Arial. Rótulos 13/700, corpo 16/400, subtítulos 20/800 e 28/800, títulos 44/850 e 76/850, valores com algarismos tabulares |
| Espaço | 4, 8, 12, 16, 24, 32 e 48 px |
| Raios | 6, 14 e 24 px |
| Sombras | `0 2px 8px #22332a0c` e `0 12px 36px #22332a1c` |
| Movimento | `--motion-rapido: 120ms`, `--motion-base: 200ms`, `--motion-lento: 320ms`, `cubic-bezier(0.2,0,0,1)` |

O CSS usa Inter quando disponível no dispositivo. A fonte embutida fica para a integração prevista no briefing.

### Animações e acessibilidade

- Esqueleto pulsa por opacidade em três ciclos. O feedback de adição entra com ✓. O contador salta e o coração cresce ao marcar.
- O card sobe no hover ou ao receber foco interno. A gaveta desliza ao abrir. Os valores do raio-X entram com deslocamento e opacidade.
- `prefers-reduced-motion` desativa animações e transições. Links e controles têm foco visível. O comparador usa cabeçalhos de tabela e rolagem própria no celular. Botões, controles, resumos e links de navegação têm alvo com altura mínima de 44 px.
- A página do design system mostra estados do botão e do campo, chips, selos, card, tabela, toast, gaveta, menu, paginação e linha do tempo. Para elementos informativos, o texto explicita os estados que se aplicam.

### Mudanças em relação à branch consultada

- A home atual usa um banner de produto e “Seu próximo scoop começa aqui”. A proposta mantém a marca da loja, muda a mensagem principal e dá ao raio-X o papel de destaque.
- As rotas consultadas incluem produto, favoritos, carrinho, checkout, conta e pedidos. Comparador e calculadora entram como caminhos próprios da proposta.
- O cadastro consultado pede 15 caracteres. A proposta segue o mínimo de 10 do briefing, com endereço iniciado por CEP, feedback de força e recuperação de senha acessível no login.
- O admin consultado usa um menu escuro, filtros de pedido por status e cliente e estilos globais de ação distintos da loja. A proposta mantém a navegação lateral, unifica a paleta e acrescenta filtro por período, alerta de atraso, resumo de operação e revisão de rótulo antes de salvar a importação EAN.

Referência disponível: branch `main` de `Mlycardoso/aurafit-tp2`, incluindo templates, rotas, estilos e lógica da loja, templates de autenticação, layout e pedidos do admin, formulário de produto e estilos globais. `docs/AVALIACAO_SITE.md`, `docs/ANALISE_CONCORRENCIA.md` e `docs/SEO_AURAFIT.md` retornaram 404 nessa branch. A proposta usa o resumo do briefing para esses pontos.

### Decisões para aprovação

1. Confirmar se a comparação de custo-benefício vale para toda a vitrine ou para o conjunto filtrado e como tratar empates e dados incompletos.
2. Validar com nutricionista a fórmula da calculadora, parâmetros por atividade e objetivo e a forma de informar proteína já consumida.
3. Confirmar a origem do prazo e do frete, o critério de atraso e a data de referência para sugerir reposição.
4. Alinhar o mínimo de senha com a regra do servidor e validar quais campos de EAN podem ser preenchidos automaticamente e quais exigem revisão manual.


### Contraste conferido

Razões calculadas a partir da luminância relativa sRGB. O limite usado foi 4,5:1 para texto comum e 3:1 para contorno dos controles e foco.

| Uso | Cores | Razão |
| --- | --- | --- |
| Texto/papel | #292d2c / #ffffff | 13,94:1 |
| Texto/fundo | #292d2c / #f8f9f5 | 13,19:1 |
| Suave/fundo | #52615a / #f8f9f5 | 6,17:1 |
| Suave/chocolate | #52615a / #ece1d7 | 5,07:1 |
| Suave/baunilha | #52615a / #f5ebce | 5,49:1 |
| Suave/morango | #52615a / #f7e0e6 | 5,21:1 |
| Primária/papel | #bc2457 / #ffffff | 5,95:1 |
| Primária/fundo | #bc2457 / #f8f9f5 | 5,63:1 |
| Primária/hero | #bc2457 / #f0f3ec | 5,31:1 |
| Hover/papel | #982047 / #ffffff | 7,98:1 |
| Sucesso/menta | #235b45 / #deeee7 | 6,59:1 |
| Alerta/fundo de alerta | #704608 / #fff0d7 | 7,28:1 |
| Erro/fundo de erro | #a01d38 / #fff0f3 | 6,97:1 |
| Borda do campo/papel | #78847d / #ffffff | 3,89:1 |
| Foco/papel | #235b45 / #ffffff | 7,91:1 |
| Menu/fundo escuro | #ffffff / #26312b | 13,49:1 |
| Menu ativo/fundo escuro | #deeee7 / #26312b | 11,24:1 |

### Revisão 2 (10/12/2026)

Mantidos e aprovados: conceito "rótulo transparente", tokens, raio-X, comparador, ordem da página de produto e acessibilidade. Ajustes aplicados:

1. **Mais personalidade, menos protótipo.** Cards e painéis sem borda, com sombra suave (`--sombra-1`, e `--sombra-2` no hover). Hero com o pouch da AuraFit em destaque sobre fundo rosa e o card do raio-X flutuando ao lado; faixa superior em rosa. Grifo rosa em "entrega".
2. **Cabeçalho completo.** Busca "Qual whey combina com você?" e ícones de Conta, Favoritos e Carrinho, com contador. O contador dá o "pulo" quando um produto é adicionado (card ou página do produto). No celular, os ícones ficam compactos (rótulo só para leitor de tela) e a busca ocupa a linha de baixo.
3. **"Carrinho" em todo lugar** (loja, e-mails, admin e README), no lugar de "sacola".
4. **Card da vitrine.** Marca acima do nome (AuraFit, Integralmedica, Growth Supplements; o filtro de marca lista também Dux Nutrition e Max Titanium), botão **Adicionar** com ✓, chips em uma linha com esmaecimento e rodapé alinhado: todos os cards têm a mesma altura.
5. **Fotos reais com fundo branco.** A área da foto é neutra (`#f4f5f1`) e a imagem usa `mix-blend-mode: multiply`, então o branco da foto some no fundo. O sabor aparece numa faixa fina na base da foto e no chip. O marcador "Foto real (fundo branco)" simula as fotos das marcas; o card AuraFit usa o pouch real.
6. **Admin com menu completo e agrupado:** Visão geral (Dashboard, Pedidos), Catálogo (Produtos, Categorias, Marcas, Fornecedores) e Pessoas (Clientes, Usuários). Categorias, Marcas, Fornecedores, Clientes e Usuários já existem no sistema e não foram prototipados.
7. **Sem textos de protótipo** ("Ver exemplo de filtro" → "Aplicar filtros", "Entrar · demonstração" → "Entrar", "Abrir comparação de exemplo" → "Comparar selecionados", "Ver resultado de exemplo" → "Calcular" etc.). Login, cadastro e recuperação de senha ganharam um painel da marca ao lado do formulário no desktop.

Também: nova página `favoritos.html` com o estado vazio correto ("Salve seus wheys preferidos" + "Explorar wheys"); logo reduzido para 96 px (`logo-aurafit-96.png`, 8 KB em vez de 978 KB); pouch em WebP com fundo transparente (`whey-pouch.webp`). Capturas refeitas em 1440 px e 375 px, sem rolagem horizontal em nenhuma página.
