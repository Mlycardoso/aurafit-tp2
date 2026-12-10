import { Component, computed, input } from '@angular/core';
import { declaracaoAlergenos } from '../shared/composicao';
import { ProdutoVitrine } from './vitrine.service';

/** Selos, alergênicos e ingredientes da página do produto. Só mostra o que foi informado. */
@Component({
  selector: 'app-composicao-produto',
  template: `
    @if (selos().length) {
      <ul class="seals" aria-label="Selos do produto">
        @for (s of selos(); track s) { <li>{{ s }}</li> }
      </ul>
    }
    @for (f of alergenos(); track f) { <p class="allergens">{{ f }}</p> }
    @if (produto().ingredientes; as ingredientes) {
      <p class="ingredients"><strong>Ingredientes:</strong> {{ ingredientes }}</p>
    }
    @if (temInformacao()) {
      <p class="note">Conforme o rótulo cadastrado. Em caso de alergia ou restrição, confira sempre a embalagem.</p>
    } @else {
      <p class="note">Ingredientes e alergênicos ainda não cadastrados. Consulte o rótulo do fabricante.</p>
    }
  `,
  styles: `
    .seals { display: flex; flex-wrap: wrap; gap: 8px; list-style: none; margin: 0 0 12px; padding: 0; }
    .seals li { background: #deeee7; border-radius: 6px; color: #315745; font-size: 13px; font-weight: 600; padding: 6px 10px; }
    .allergens { font-weight: 700; margin: 0 0 6px; }
    .ingredients { font-size: 14px; line-height: 1.5; margin: 10px 0 0; overflow-wrap: anywhere; }
    .note { color: #5b6472; font-size: 12px; margin: 10px 0 0; }
  `,
})
export class ComposicaoProduto {
  readonly produto = input.required<ProdutoVitrine>();

  /** Só os selos confirmados (true); "não" e "não informado" não viram selo. */
  protected readonly selos = computed(() => {
    const p = this.produto();
    return [p.zeroLactose && 'Zero lactose', p.vegano && 'Vegano', p.semAcucar && 'Sem açúcar'].filter((s): s is string => !!s);
  });
  protected readonly alergenos = computed(() => declaracaoAlergenos(this.produto().alergenos ?? []));
  protected readonly temInformacao = computed(() =>
    this.selos().length > 0 || this.alergenos().length > 0 || !!this.produto().ingredientes);
}
