# Kit de SEO da AuraFit

Material pronto para implementar a auditoria de SEO (08/12/2026). Nada aqui foi aplicado ao código ainda.
Ordem sugerida: 1 → 2 → 3 → 4 → 5 (ganhos rápidos) e depois 6 e 7.

## 1. `front/src/index.html`: título, descrição e prévias de compartilhamento

Substitui o título "AuraFit | Administração", que aparece antes do Angular carregar e é o que buscadores e WhatsApp leem hoje.

```html
<!doctype html>
<html lang="pt-BR">
<head>
  <meta charset="utf-8">
  <title>AuraFit | Whey protein concentrado, isolado e hidrolisado</title>
  <meta name="description" content="Loja de whey protein: compare sabores, peso e custo por dose de wheys concentrados, isolados, hidrolisados e blends. Escolha o whey certo para a sua rotina.">
  <base href="/">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="theme-color" content="#b8224f">
  <link rel="icon" type="image/x-icon" href="favicon.ico">

  <!-- Prévias (WhatsApp, Instagram, Facebook, X). Em produção use a URL pública com HTTPS. -->
  <meta property="og:type" content="website">
  <meta property="og:site_name" content="AuraFit">
  <meta property="og:locale" content="pt_BR">
  <meta property="og:title" content="AuraFit | Whey protein do seu jeito">
  <meta property="og:description" content="Compare sabores, peso e custo por dose e escolha o whey certo para a sua rotina.">
  <meta property="og:image" content="/og-aurafit.jpg">
  <meta name="twitter:card" content="summary_large_image">
</head>
<body>
  <app-root></app-root>
</body>
</html>
```

Crie `front/public/og-aurafit.jpg` com 1200×630 px e menos de 300 KB (pode ser um recorte do banner).

## 2. Serviço de SEO no Angular: título, descrição, canonical, Open Graph e JSON-LD por página

`front/src/app/seo/seo.service.ts`:

```ts
import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { Produto } from '../produtos/produto.model';

export interface SeoPagina {
  titulo: string;
  descricao: string;
  caminho: string;          // ex.: '/loja/produto/1'
  imagem?: string | null;   // URL absoluta ou caminho
  jsonLd?: object | object[];
}

@Injectable({ providedIn: 'root' })
export class SeoService {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly doc = inject(DOCUMENT);

  aplicar(p: SeoPagina): void {
    const origem = this.doc.location.origin;
    const url = origem + p.caminho;
    const imagem = p.imagem ? new URL(p.imagem, origem).href : origem + '/og-aurafit.jpg';
    const descricao = p.descricao.length > 160 ? p.descricao.slice(0, 157).trimEnd() + '…' : p.descricao;

    this.title.setTitle(p.titulo);
    this.meta.updateTag({ name: 'description', content: descricao });
    this.meta.updateTag({ property: 'og:title', content: p.titulo });
    this.meta.updateTag({ property: 'og:description', content: descricao });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({ property: 'og:image', content: imagem });
    this.canonical(url);
    this.jsonLd(p.jsonLd);
  }

  /** Título e descrição de um produto; JSON-LD Product + BreadcrumbList. */
  produto(produto: Produto): void {
    const detalhes = [produto.sabor, produto.pesoGramas ? `${produto.pesoGramas} g` : null].filter(Boolean).join(' ');
    const titulo = `${produto.nome}${detalhes ? ' ' + detalhes : ''} | AuraFit`;
    const descricao = produto.descricao?.trim()
      || `${produto.nome}${produto.marca ? ' ' + produto.marca.nome : ''}: ${produto.categoria.nome.toLowerCase()} por R$ ${produto.preco.toFixed(2).replace('.', ',')}. Compre na AuraFit.`;
    const caminho = `/loja/produto/${produto.id}`;
    const origem = this.doc.location.origin;

    this.aplicar({
      titulo, descricao, caminho, imagem: produto.imagemUrl,
      jsonLd: [
        {
          '@context': 'https://schema.org',
          '@type': 'Product',
          name: produto.nome,
          description: descricao,
          sku: produto.sku || undefined,
          image: produto.imagemUrl ? [produto.imagemUrl] : undefined,
          brand: produto.marca ? { '@type': 'Brand', name: produto.marca.nome } : undefined,
          category: produto.categoria.nome,
          weight: produto.pesoGramas ? { '@type': 'QuantitativeValue', value: produto.pesoGramas, unitCode: 'GRM' } : undefined,
          offers: {
            '@type': 'Offer',
            url: origem + caminho,
            priceCurrency: 'BRL',
            price: produto.preco.toFixed(2),
            availability: produto.ativo && produto.estoque > 0
              ? 'https://schema.org/InStock' : 'https://schema.org/OutOfStock',
            itemCondition: 'https://schema.org/NewCondition',
          },
        },
        {
          '@context': 'https://schema.org',
          '@type': 'BreadcrumbList',
          itemListElement: [
            { '@type': 'ListItem', position: 1, name: 'Loja', item: origem + '/loja' },
            { '@type': 'ListItem', position: 2, name: produto.categoria.nome, item: origem + '/loja' },
            { '@type': 'ListItem', position: 3, name: produto.nome, item: origem + caminho },
          ],
        },
      ],
    });
  }

  /** Vitrine: título padrão e dados da organização. */
  vitrine(): void {
    const origem = this.doc.location.origin;
    this.aplicar({
      titulo: 'AuraFit | Whey protein concentrado, isolado e hidrolisado',
      descricao: 'Compare sabores, peso e custo por dose de wheys concentrados, isolados, hidrolisados e blends. Escolha o whey certo para a sua rotina.',
      caminho: '/loja',
      jsonLd: { '@context': 'https://schema.org', '@type': 'Organization', name: 'AuraFit', url: origem, logo: origem + '/logo-aurafit-96.webp' },
    });
  }

  private canonical(url: string): void {
    let link = this.doc.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    if (!link) { link = this.doc.createElement('link'); link.rel = 'canonical'; this.doc.head.appendChild(link); }
    link.href = url.split('?')[0];   // filtros e ordenação não geram páginas duplicadas
  }

  private jsonLd(dados?: object | object[]): void {
    this.doc.head.querySelectorAll('script[data-seo="aurafit"]').forEach(s => s.remove());
    if (!dados) return;
    const script = this.doc.createElement('script');
    script.type = 'application/ld+json';
    script.dataset['seo'] = 'aurafit';
    script.textContent = JSON.stringify(dados);   // campos undefined são omitidos pelo JSON.stringify
    this.doc.head.appendChild(script);
  }
}
```

Uso em `front/src/app/loja/loja.ts`: quando a rota `produto/:id` carregar o produto, chame `seo.produto(produto)`; na vitrine (`/loja`), chame `seo.vitrine()`. Teste com o Rich Results Test do Google (colando o HTML) ou com o validador do schema.org.

## 3. `front/public/robots.txt`

```text
User-agent: *
Allow: /loja
Disallow: /admin
Disallow: /api/
Disallow: /login
Disallow: /registro
Disallow: /loja/carrinho
Disallow: /loja/checkout
Disallow: /loja/conta
Disallow: /loja/meus-pedidos

Sitemap: https://SEU-DOMINIO/sitemap.xml
```

O Nginx já serve `.txt` com `try_files $uri =404`, então basta o arquivo existir em `public/`.

## 4. Imagens (maior ganho de desempenho)

Hoje: `logo-aurafit.png` 978 KB (1254×1254), `whey-hero.png` 1,9 MB (1536×1024), `whey-pouch.png` 1,6 MB.
Gere versões WebP (no Git Bash, dentro de `front/public`):

```bash
npx --yes sharp-cli -i logo-aurafit.png -o logo-aurafit-96.webp resize 96 96 -- --format webp
npx --yes sharp-cli -i logo-aurafit.png -o logo-aurafit-192.webp resize 192 192 -- --format webp
npx --yes sharp-cli -i whey-hero.png -o whey-hero-1200.webp resize 1200 -- --format webp
npx --yes sharp-cli -i whey-hero.png -o whey-hero-768.webp resize 768 -- --format webp
npx --yes sharp-cli -i whey-pouch.png -o whey-pouch-600.webp resize 600 -- --format webp
```

Depois:
- logo: `<img src="/logo-aurafit-96.webp" srcset="/logo-aurafit-192.webp 2x" width="48" height="48" alt="AuraFit">`;
- banner: trocar o `background: url('/whey-hero.png')` de `loja.scss` por um `<img>` com `fetchpriority="high"`, `srcset` (768/1200), `width`/`height` e `alt` descritivo. Ele é o maior elemento da tela (LCP);
- imagem padrão do produto: `/whey-pouch-600.webp`.

## 5. Card de produto sem "não informado"

Esconder linhas de sabor, peso e marca quando estiverem vazias (mesma regra já usada em `produto-lista.html` no admin). Texto vazio indexado como "não informado" piora a página para o buscador e para o cliente.

## 6. Sitemap dinâmico

Endpoint público no Quarkus que lista os produtos **ativos**:

```java
@Path("/sitemap.xml")
@PermitAll
public class SitemapResource {
    @Inject ProdutoRepository produtos;
    @ConfigProperty(name = "public.url", defaultValue = "http://localhost") String publicUrl;

    @GET
    @Produces("application/xml")
    public String sitemap() {
        var xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        xml.append(url(publicUrl + "/loja", null));
        produtos.find("ativo", true).list().forEach(p -> xml.append(url(
            publicUrl + "/loja/produto/" + p.getId(),
            p.getDataAlteracao() != null ? p.getDataAlteracao() : p.getDataCadastro())));
        return xml.append("</urlset>\n").toString();
    }

    private String url(String loc, java.time.LocalDateTime lastmod) {
        return "  <url><loc>" + loc + "</loc>"
            + (lastmod != null ? "<lastmod>" + lastmod.toLocalDate() + "</lastmod>" : "") + "</url>\n";
    }
}
```

Em `application.properties`: `%prod.public.url=${PUBLIC_URL}`. No Nginx (`deploy/nginx/default.conf`), dentro do `server`:

```nginx
# Sitemap gerado pela API (sem o prefixo /api).
location = /sitemap.xml {
    resolver 127.0.0.11 valid=10s ipv6=off;
    set $aurafit_api api:8080;
    proxy_pass http://$aurafit_api/sitemap.xml;
    proxy_set_header Host $host;
}
```

## 7. Pré-renderização (SSR) da loja: resolve o item crítico

Hoje o HTML entregue tem 785 bytes e nenhum produto: buscadores que não executam JavaScript e as prévias de redes sociais não veem a loja.
Opções, da mais simples para a mais completa:
1. **Prerender de rotas estáticas** (`/loja`) no build com `@angular/ssr` e `outputMode: 'static'`.
2. **SSR completo** (`ng add @angular/ssr`, `outputMode: 'server'`) rodando um container Node atrás do Nginx, na rede `borda`. Exige ajustar o Dockerfile do front, o `docker-compose.yml` e o uso de `document`/`sessionStorage` no código (só no navegador).
Recomendação para o prazo do trabalho: itens 1 a 6 primeiro; SSR só se sobrar tempo.

## Conteúdo que gera tráfego (ligado ao diferencial nutricional)

| Página | Palavra-chave principal | Intenção |
|---|---|---|
| Vitrine ordenada por custo por grama de proteína | whey custo benefício | Comercial |
| Calculadora de custo por dose | custo por dose de whey | Informacional |
| Categoria/filtro sem lactose | whey sem lactose | Comercial |
| Guia "concentrado x isolado x hidrolisado" | diferença entre whey concentrado e isolado | Informacional |
| Calculadora de proteína diária | quanto de proteína eu preciso | Informacional |
| Receitas com whey (macros calculados) | receita com whey | Informacional |
