import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { CatalogoNutricional, Melhor, ProdutoAnalisado, SelecaoComparador, analisar, indicesMelhores } from './ferramentas';
import { ProdutoVitrine } from './vitrine.service';

interface Linha { rotulo: string; melhor: Melhor | null; valor: (i: ProdutoAnalisado) => number | null; texto: (i: ProdutoAnalisado) => string }

/** Comparador de ate 3 wheys. A selecao fica no navegador e vai na URL (?ids=1,2,3) para compartilhar. */
@Component({
  standalone: true,
  imports: [RouterLink],
  styleUrl: './ferramentas.scss',
  templateUrl: './comparador.html',
})
export class Comparador {
  private readonly router = inject(Router);
  protected readonly selecao = inject(SelecaoComparador);
  private readonly catalogo = inject(CatalogoNutricional);
  readonly copiado = signal(false);

  readonly todos = toSignal(this.catalogo.carregar().pipe(catchError(() => of([] as ProdutoVitrine[]))), { initialValue: [] as ProdutoVitrine[] });
  readonly itens = computed(() => this.selecao.ids()
    .map((id) => this.todos().find((p) => p.id === id))
    .filter((p): p is ProdutoVitrine => !!p)
    .map((p) => analisar(p) ?? semTabela(p)));

  private readonly brl = new CurrencyPipe('pt-BR');
  private readonly num = new DecimalPipe('pt-BR');
  readonly linhas: Linha[] = [
    { rotulo: 'Preço do pote', melhor: 'MENOR', valor: (i) => i.produto.preco, texto: (i) => this.brl.transform(i.produto.preco, 'BRL') ?? '' },
    { rotulo: 'Peso', melhor: null, valor: (i) => i.produto.pesoGramas ?? null, texto: (i) => i.produto.pesoGramas ? `${i.produto.pesoGramas} g` : 'Não informado' },
    { rotulo: 'Proteína por dose', melhor: 'MAIOR', valor: (i) => nn(i.proteinaDoseG), texto: (i) => nn(i.proteinaDoseG) === null ? 'Sem tabela' : `${this.num.transform(i.proteinaDoseG, '1.0-1')} g (dose de ${this.num.transform(i.produto.nutricao?.porcaoG, '1.0-1')} g)` },
    { rotulo: '% de proteína', melhor: 'MAIOR', valor: (i) => nn(i.proteinaPercentual), texto: (i) => nn(i.proteinaPercentual) === null ? '—' : `${this.num.transform(i.proteinaPercentual, '1.0-0')}%` },
    { rotulo: 'Preço por grama de proteína', melhor: 'MENOR', valor: (i) => i.precoPorGramaProteina, texto: (i) => i.precoPorGramaProteina === null ? '—' : this.brl.transform(i.precoPorGramaProteina, 'BRL', 'symbol', '1.2-2') ?? '' },
    { rotulo: 'Calorias por dose', melhor: 'MENOR', valor: (i) => nn(i.kcalDose), texto: (i) => nn(i.kcalDose) === null ? '—' : `${this.num.transform(i.kcalDose, '1.0-0')} kcal` },
    { rotulo: 'Carboidratos por dose', melhor: 'MENOR', valor: (i) => nn(i.carboDoseG), texto: (i) => nn(i.carboDoseG) === null ? '—' : `${this.num.transform(i.carboDoseG, '1.0-1')} g` },
    { rotulo: 'Gorduras por dose', melhor: 'MENOR', valor: (i) => nn(i.gorduraDoseG), texto: (i) => nn(i.gorduraDoseG) === null ? '—' : `${this.num.transform(i.gorduraDoseG, '1.0-1')} g` },
    { rotulo: 'Lactose', melhor: null, valor: () => null, texto: (i) => i.produto.zeroLactose === true ? 'Zero lactose' : i.produto.zeroLactose === false ? 'Contém' : 'Não informado' },
    { rotulo: 'Vegano', melhor: null, valor: () => null, texto: (i) => i.produto.vegano === true ? 'Sim' : i.produto.vegano === false ? 'Não' : 'Não informado' },
  ];
  readonly destaques = computed(() => this.linhas.map((l) => l.melhor ? indicesMelhores(this.itens().map(l.valor), l.melhor) : new Set<number>()));
  readonly disponiveis = computed(() => this.todos().filter((p) => !this.selecao.ids().includes(p.id)));

  constructor() {
    inject(Title).setTitle('Comparador de whey | AuraFit');
    inject(Meta).updateTag({ name: 'description', content: 'Compare até 3 wheys lado a lado: preço, proteína por dose, % de proteína, preço por grama de proteína e tabela nutricional.' });
    // A URL manda quando traz ids (link compartilhado); senao, a URL passa a refletir a selecao do navegador.
    inject(ActivatedRoute).queryParamMap.pipe(map((q) => q.get('ids')), takeUntilDestroyed()).subscribe((ids) => {
      if (ids) this.selecao.definir(ids.split(',').map(Number));
    });
    effect(() => {
      const ids = this.selecao.ids();
      untracked(() => this.router.navigate([], { queryParams: { ids: ids.length ? ids.join(',') : null }, replaceUrl: true }));
    });
  }

  adicionar(id: string): void { if (id) this.selecao.alternar(Number(id)); }
  async copiarLink(): Promise<void> {
    try { await navigator.clipboard.writeText(location.href); this.copiado.set(true); setTimeout(() => this.copiado.set(false), 2500); } catch { /* sem area de transferencia */ }
  }
}
const nn = (v: number | null | undefined) => (v === null || v === undefined || Number.isNaN(v) ? null : v);
function semTabela(p: ProdutoVitrine): ProdutoAnalisado {
  return { produto: p, proteinaDoseG: NaN, proteinaPercentual: NaN, precoPorGramaProteina: null, kcalDose: NaN, carboDoseG: NaN, gorduraDoseG: NaN };
}
