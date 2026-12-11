import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import type { ShopProduct } from '../loja/loja-state';

const TITULO_VITRINE = 'AuraFit | Whey protein concentrado, isolado e hidrolisado';
const DESCRICAO_VITRINE = 'Compare sabores, peso e custo por dose de wheys concentrados, isolados, hidrolisados e blends. Escolha o whey certo para a sua rotina.';

@Injectable({ providedIn: 'root' })
export class SeoService {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly document = inject(DOCUMENT);

  vitrine(): void {
    const origem = this.document.location.origin;
    this.aplicar(TITULO_VITRINE, DESCRICAO_VITRINE, '/loja', {
      '@context': 'https://schema.org', '@type': 'Organization', name: 'AuraFit', url: origem,
      logo: origem + '/logo-aurafit.png',
    }, origem + '/logo-aurafit.png');
  }

  produto(p: ShopProduct): void {
    const origem = this.document.location.origin;
    const caminho = `/loja/produto/${p.id}`;
    const variacao = [p.sabor, p.pesoGramas ? `${p.pesoGramas} g` : null].filter(Boolean).join(' ');
    const titulo = `${p.nome}${variacao ? ' ' + variacao : ''} | AuraFit`;
    const descricao = (p.descricao?.trim() || `${p.nome}${p.marca ? ' ' + p.marca.nome : ''}: ${p.categoria.nome.toLowerCase()} na AuraFit.`).slice(0, 160);
    const product: Record<string, unknown> = {
      '@context': 'https://schema.org', '@type': 'Product', name: p.nome, description: descricao,
      sku: p.sku || undefined, gtin: p.gtin || undefined,
      image: p.imagemUrl ? [new URL(p.imagemUrl, origem).href] : undefined,
      brand: p.marca ? { '@type': 'Brand', name: p.marca.nome } : undefined,
      offers: {
        '@type': 'Offer', url: origem + caminho, priceCurrency: 'BRL', price: p.preco.toFixed(2),
        availability: p.vendavel && p.disponibilidade !== 'ESGOTADO' && p.disponibilidade !== 'INDISPONIVEL'
          ? 'https://schema.org/InStock' : 'https://schema.org/OutOfStock',
        itemCondition: 'https://schema.org/NewCondition',
      },
    };
    const nota = (p as ShopProduct & { mediaAvaliacoes?: number | null; quantidadeAvaliacoes?: number }).mediaAvaliacoes;
    const quantidade = (p as ShopProduct & { quantidadeAvaliacoes?: number }).quantidadeAvaliacoes;
    if (nota && quantidade) product['aggregateRating'] = {
      '@type': 'AggregateRating', ratingValue: nota, reviewCount: quantidade,
    };
    const breadcrumb = {
      '@context': 'https://schema.org', '@type': 'BreadcrumbList', itemListElement: [
        { '@type': 'ListItem', position: 1, name: 'Loja', item: origem + '/loja' },
        { '@type': 'ListItem', position: 2, name: p.categoria.nome, item: origem + '/loja' },
        { '@type': 'ListItem', position: 3, name: p.nome, item: origem + caminho },
      ],
    };
    this.aplicar(titulo, descricao, caminho, [product, breadcrumb], p.imagemUrl ? new URL(p.imagemUrl, origem).href : origem + '/logo-aurafit.png');
  }

  limpar(): void {
    this.document.head.querySelectorAll('script[data-seo="aurafit"]').forEach((s) => s.remove());
    this.document.head.querySelector('link[rel="canonical"]')?.remove();
    this.title.setTitle(TITULO_VITRINE);
    this.meta.updateTag({ name: 'description', content: DESCRICAO_VITRINE });
    this.meta.updateTag({ property: 'og:type', content: 'website' });
    this.meta.updateTag({ property: 'og:title', content: TITULO_VITRINE });
    this.meta.updateTag({ property: 'og:description', content: DESCRICAO_VITRINE });
    this.meta.updateTag({ property: 'og:url', content: this.document.location.origin + '/loja' });
  }

  private aplicar(titulo: string, descricao: string, caminho: string, jsonLd: object | object[], imagem: string): void {
    const origem = this.document.location.origin;
    const url = origem + caminho;
    this.title.setTitle(titulo);
    this.meta.updateTag({ name: 'description', content: descricao });
    this.meta.updateTag({ property: 'og:type', content: caminho.startsWith('/loja/produto/') ? 'product' : 'website' });
    this.meta.updateTag({ property: 'og:site_name', content: 'AuraFit' });
    this.meta.updateTag({ property: 'og:title', content: titulo });
    this.meta.updateTag({ property: 'og:description', content: descricao });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({ property: 'og:image', content: imagem });
    this.meta.updateTag({ name: 'twitter:card', content: 'summary_large_image' });
    let canonical = this.document.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    if (!canonical) { canonical = this.document.createElement('link'); canonical.rel = 'canonical'; this.document.head.appendChild(canonical); }
    canonical.href = url;
    this.document.head.querySelectorAll('script[data-seo="aurafit"]').forEach((s) => s.remove());
    const script = this.document.createElement('script');
    script.type = 'application/ld+json'; script.dataset['seo'] = 'aurafit';
    script.textContent = JSON.stringify(jsonLd).replace(/</g, '\\u003c');
    this.document.head.appendChild(script);
  }
}
