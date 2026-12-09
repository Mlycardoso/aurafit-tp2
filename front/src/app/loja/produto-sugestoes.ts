import { Component, input, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ShopProduct } from './loja-state';

/** "Outras opções" da mesma categoria na página do produto (a lista vem pronta da vitrine). */
@Component({
  selector: 'app-produto-sugestoes',
  imports: [RouterLink, CurrencyPipe],
  template: `
    @if (produtos().length) {
      <section class="suggestions" aria-labelledby="sugestoes-titulo">
        <h2 id="sugestoes-titulo">Outras opções de {{ categoria() }}</h2>
        <div class="grid">
          @for (s of produtos(); track s.id) {
            <a class="item" [routerLink]="['/loja/produto', s.id]">
              <img [src]="imagem(s)" [alt]="temImagem(s) ? s.nome : ''" (error)="falhas.update((ids) => [...ids, s.id])" loading="lazy" />
              <span class="name">{{ s.nome }}</span>
              <small>{{ s.marca?.nome || 'Marca não informada' }}</small>
              <strong>{{ s.preco | currency: 'BRL' }}</strong>
            </a>
          }
        </div>
      </section>
    }
  `,
  styles: `
    .suggestions { margin-top: 56px; border-top: 1px solid #e6ebe7; padding-top: 32px; }
    h2 { margin: 0 0 20px; font-size: 20px; }
    .grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 20px; }
    .item { display: grid; gap: 6px; align-content: start; color: inherit; font-size: 13px; text-decoration: none; }
    img { width: 100%; aspect-ratio: 1; object-fit: contain; background: #f6f7f6; }
    small { color: #68706c; }
    .item:hover .name, .item:focus-visible .name { color: #bc2457; text-decoration: underline; }
    @media (max-width: 700px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; } }
  `,
})
export class ProdutoSugestoes {
  readonly produtos = input.required<ShopProduct[]>();
  readonly categoria = input.required<string>();
  protected readonly falhas = signal<number[]>([]);

  protected temImagem(p: ShopProduct): boolean {
    return !!p.imagemUrl && !this.falhas().includes(p.id);
  }

  protected imagem(p: ShopProduct): string {
    return this.temImagem(p) ? p.imagemUrl! : '/whey-pouch.png';
  }
}
