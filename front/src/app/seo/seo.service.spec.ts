import { TestBed } from '@angular/core/testing';
import { SeoService } from './seo.service';
import { ShopProduct } from '../loja/loja-state';

describe('SeoService', () => {
  beforeEach(() => TestBed.configureTestingModule({}));
  const produto = (extra: object = {}) => ({
    id: 12, nome: 'Whey <teste>', descricao: 'Proteína por porção', preco: 139.9, sku: 'AF-12', gtin: '78912345',
    sabor: 'Baunilha', pesoGramas: 900, imagemUrl: '/api/produtos/12/imagem', categoria: { id: 2, nome: 'Concentrado' },
    marca: { id: 3, nome: 'Marca teste' }, disponibilidade: 'DISPONIVEL', vendavel: true, limiteCompra: 10,
    ...extra,
  }) as ShopProduct;

  it('cria JSON-LD Product seguro sem aggregateRating quando não há avaliações', () => {
    const seo = TestBed.inject(SeoService);
    seo.produto(produto());
    const script = document.head.querySelector<HTMLScriptElement>('script[data-seo="aurafit"]')!;
    expect(script.type).toBe('application/ld+json');
    expect(script.textContent).not.toContain('<teste>');
    const dados = JSON.parse(script.textContent!) as object[];
    expect(dados[0]).toMatchObject({ '@type': 'Product', sku: 'AF-12', gtin: '78912345', offers: { priceCurrency: 'BRL', availability: 'https://schema.org/InStock' } });
    expect(dados[0]).not.toHaveProperty('aggregateRating');
    expect(document.head.querySelector('link[rel="canonical"]')?.getAttribute('href')).toContain('/loja/produto/12');
  });

  it('inclui aggregateRating somente quando há avaliações aprovadas e remove o script ao sair', () => {
    const seo = TestBed.inject(SeoService);
    seo.produto(produto({ mediaAvaliacoes: 4.5, quantidadeAvaliacoes: 8 }));
    const dados = JSON.parse(document.head.querySelector('script[data-seo="aurafit"]')!.textContent!) as object[];
    expect(dados[0]).toHaveProperty('aggregateRating', { '@type': 'AggregateRating', ratingValue: 4.5, reviewCount: 8 });
    seo.limpar();
    expect(document.head.querySelector('script[data-seo="aurafit"]')).toBeNull();
  });
});
