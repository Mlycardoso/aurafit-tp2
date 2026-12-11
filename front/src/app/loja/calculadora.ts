import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Meta, Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { Atividade, CatalogoNutricional, FATORES, FRACAO_ALIMENTACAO_PADRAO, Objetivo, Restricao, analisar, dosesParaMeta, metaProteina, recomendar } from './ferramentas';

export const AVISO_CALCULADORA = 'Estimativa educativa. Não substitui orientação de nutricionista ou outro profissional habilitado.';

@Component({
  standalone: true,
  imports: [RouterLink, DecimalPipe, CurrencyPipe],
  styleUrl: './ferramentas.scss',
  templateUrl: './calculadora.html',
})
export class Calculadora {
  protected readonly aviso = AVISO_CALCULADORA;
  protected readonly fatores = FATORES;
  protected readonly objetivos: Objetivo[] = ['MASSA', 'MANTER', 'EMAGRECER'];
  protected readonly atividades: Atividade[] = ['LEVE', 'MODERADA', 'INTENSA'];
  protected readonly fracaoPadrao = FRACAO_ALIMENTACAO_PADRAO;
  readonly peso = signal<number | null>(null);
  readonly objetivo = signal<Objetivo>('MASSA');
  readonly atividade = signal<Atividade>('MODERADA');
  readonly restricao = signal<Restricao>(null);
  readonly orcamento = signal<number | null>(null);
  readonly alimentacao = signal<number | null>(null);
  readonly calculado = signal(false);

  private readonly catalogo = toSignal(inject(CatalogoNutricional).carregar().pipe(
    map((l) => ({ itens: l.map(analisar).filter((x) => x !== null), erro: false })), catchError(() => of({ itens: [], erro: true }))));
  readonly carregando = computed(() => this.catalogo() === undefined);
  readonly erroCatalogo = computed(() => this.catalogo()?.erro ?? false);

  readonly meta = computed(() => metaProteina(this.peso() ?? 0, this.objetivo(), this.atividade()));
  readonly alimentacaoUsada = computed(() => this.alimentacao() ?? Math.round((this.meta()?.metaG ?? 0) * FRACAO_ALIMENTACAO_PADRAO));
  readonly recomendacoes = computed(() => recomendar(this.catalogo()?.itens ?? [], this.objetivo(), this.restricao(), this.orcamento()));
  readonly doseReferencia = computed(() => this.recomendacoes()[0]?.item.proteinaDoseG ?? 24);
  readonly doses = computed(() => this.meta() ? dosesParaMeta(this.meta()!.metaG, this.alimentacaoUsada(), this.doseReferencia()) : 0);

  constructor() {
    inject(Title).setTitle('Calculadora de proteína | AuraFit');
    inject(Meta).updateTag({ name: 'description', content: 'Estime sua meta diária de proteína, quantas doses de whey completam a meta e quais wheys da AuraFit combinam com você.' });
  }

  protected numero(v: string): number | null { const n = Number(String(v).replace(',', '.')); return v === '' || !Number.isFinite(n) || n <= 0 ? null : n; }
  protected imagem(url: string | null | undefined): string { return url || "/whey-pouch.png"; }
  protected readonly rotuloObjetivo: Record<Objetivo, string> = { MASSA: 'Ganhar massa', MANTER: 'Manter peso', EMAGRECER: 'Emagrecer' };
  protected readonly rotuloAtividade: Record<Atividade, string> = { LEVE: 'Leve', MODERADA: 'Moderada', INTENSA: 'Intensa' };
}
