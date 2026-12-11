import { Injectable, inject, signal } from '@angular/core';
import { Observable, forkJoin, map, of, switchMap } from 'rxjs';
import { calcularRaioX } from './raio-x';
import { ProdutoVitrine, VitrineService } from './vitrine.service';

export type Objetivo = 'MASSA' | 'MANTER' | 'EMAGRECER';
export type Atividade = 'LEVE' | 'MODERADA' | 'INTENSA';
export type Restricao = 'SEM_LACTOSE' | 'VEGANO' | null;

/** Fatores em g de proteina por kg de peso por dia (1,2 a 2,0), por objetivo e atividade. */
export const FATORES: Record<Objetivo, Record<Atividade, number>> = {
  MANTER: { LEVE: 1.2, MODERADA: 1.4, INTENSA: 1.6 },
  EMAGRECER: { LEVE: 1.6, MODERADA: 1.8, INTENSA: 2.0 },
  MASSA: { LEVE: 1.6, MODERADA: 1.8, INTENSA: 2.0 },
};
/** Hipotese explicita da tela: a alimentacao ja fornece esta fracao da meta quando o usuario nao informa. */
export const FRACAO_ALIMENTACAO_PADRAO = 0.75;

export interface Meta { fator: number; metaG: number }
export function metaProteina(pesoKg: number, objetivo: Objetivo, atividade: Atividade): Meta | null {
  if (!(pesoKg >= 30 && pesoKg <= 300)) return null;
  const fator = FATORES[objetivo][atividade];
  return { fator, metaG: Math.round(pesoKg * fator) };
}

/** Doses de whey para completar a meta, dado o que a alimentacao ja fornece (g/dia). */
export function dosesParaMeta(metaG: number, alimentacaoG: number, proteinaDoseG: number): number {
  if (!(proteinaDoseG > 0)) return 0;
  const falta = Math.max(0, metaG - Math.max(0, alimentacaoG));
  return Math.ceil(falta / proteinaDoseG);
}

/** Produto com os numeros usados pela calculadora e pelo comparador. */
export interface ProdutoAnalisado {
  produto: ProdutoVitrine;
  proteinaDoseG: number;
  proteinaPercentual: number;
  precoPorGramaProteina: number | null;
  kcalDose: number;
  carboDoseG: number;
  gorduraDoseG: number;
}
export function analisar(p: ProdutoVitrine): ProdutoAnalisado | null {
  const r = calcularRaioX(p.preco, p.pesoGramas, p.nutricao);
  if (!r || !p.nutricao) return null;
  return { produto: p, ...r, kcalDose: p.nutricao.valorEnergeticoKcal, carboDoseG: p.nutricao.carboidratosG, gorduraDoseG: p.nutricao.gordurasTotaisG };
}

export interface Recomendacao { item: ProdutoAnalisado; motivo: string }
const brl = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL', minimumFractionDigits: 2 });

/**
 * Regras sobre os dados nutricionais: filtra (vendavel, restricao, orcamento) e ordena por objetivo:
 * MASSA = mais proteina por dose, depois menor preco por grama; EMAGRECER = maior % de proteina, depois menos kcal;
 * MANTER = menor preco por grama de proteina.
 */
export function recomendar(itens: ProdutoAnalisado[], objetivo: Objetivo, restricao: Restricao, orcamento: number | null): Recomendacao[] {
  const custo = (i: ProdutoAnalisado) => i.precoPorGramaProteina ?? Number.POSITIVE_INFINITY;
  const elegiveis = itens.filter((i) => i.produto.vendavel !== false
    && (restricao !== 'SEM_LACTOSE' || i.produto.zeroLactose === true)
    && (restricao !== 'VEGANO' || i.produto.vegano === true)
    && (orcamento == null || i.produto.preco <= orcamento));
  const ordem: Record<Objetivo, (a: ProdutoAnalisado, b: ProdutoAnalisado) => number> = {
    MASSA: (a, b) => b.proteinaDoseG - a.proteinaDoseG || custo(a) - custo(b),
    EMAGRECER: (a, b) => b.proteinaPercentual - a.proteinaPercentual || a.kcalDose - b.kcalDose,
    MANTER: (a, b) => custo(a) - custo(b) || b.proteinaPercentual - a.proteinaPercentual,
  };
  return [...elegiveis].sort(ordem[objetivo]).slice(0, 3).map((item) => ({ item, motivo: motivo(item, objetivo, restricao, orcamento) }));
}

function motivo(i: ProdutoAnalisado, objetivo: Objetivo, restricao: Restricao, orcamento: number | null): string {
  const base = objetivo === 'MASSA'
    ? `${fmt(i.proteinaDoseG)} g de proteína por dose, entre as maiores da loja`
    : objetivo === 'EMAGRECER'
      ? `${fmt(i.proteinaPercentual, 0)}% de proteína com ${fmt(i.kcalDose, 0)} kcal por dose`
      : i.precoPorGramaProteina !== null ? `${brl(i.precoPorGramaProteina)} por grama de proteína, um dos menores custos` : `${fmt(i.proteinaDoseG)} g de proteína por dose`;
  const extras = [restricao === 'SEM_LACTOSE' ? 'zero lactose' : restricao === 'VEGANO' ? 'vegano' : '', orcamento != null ? `dentro do orçamento de ${brl(orcamento)}` : ''].filter(Boolean);
  return `${base[0].toUpperCase()}${base.slice(1)}${extras.length ? `; ${extras.join(' e ')}` : ''}.`;
}
const fmt = (v: number, casas = 1) => v.toLocaleString('pt-BR', { maximumFractionDigits: casas });

/** Linhas do comparador: o melhor valor e o maior ou o menor, conforme a linha. */
export type Melhor = 'MAIOR' | 'MENOR';
export function indicesMelhores(valores: (number | null)[], melhor: Melhor): Set<number> {
  const validos = valores.map((v, i) => [v, i] as const).filter(([v]) => v !== null) as [number, number][];
  if (validos.length < 2) return new Set();
  const alvo = melhor === 'MAIOR' ? Math.max(...validos.map(([v]) => v)) : Math.min(...validos.map(([v]) => v));
  return new Set(validos.filter(([v]) => Math.abs(v - alvo) < 1e-9).map(([, i]) => i));
}

/** Catalogo com tabela nutricional (lista + detalhe de cada item, que traz a tabela). */
@Injectable({ providedIn: 'root' })
export class CatalogoNutricional {
  private readonly vitrine = inject(VitrineService);
  carregar(ids?: number[]): Observable<ProdutoVitrine[]> {
    return this.vitrine.listar({ page: 0, pageSize: 100, ...(ids?.length ? { ids } : {}) }).pipe(
      switchMap((page) => page.items.length ? forkJoin(page.items.map((p) => this.vitrine.detalhar(p.id))) : of([])),
      map((lista) => lista as ProdutoVitrine[]),
    );
  }
}

/** Selecao do comparador (ate 3), guardada no navegador. */
export const MAX_COMPARAR = 3;
const CHAVE = 'aurafit.comparar';
@Injectable({ providedIn: 'root' })
export class SelecaoComparador {
  readonly ids = signal<number[]>(ler());
  alternar(id: number): void {
    const atual = this.ids();
    this.definir(atual.includes(id) ? atual.filter((x) => x !== id) : [...atual, id].slice(-MAX_COMPARAR));
  }
  definir(ids: number[]): void {
    const limpos = [...new Set(ids.filter((x) => Number.isInteger(x) && x > 0))].slice(0, MAX_COMPARAR);
    this.ids.set(limpos);
    try { localStorage.setItem(CHAVE, JSON.stringify(limpos)); } catch { /* navegador sem armazenamento */ }
  }
}
function ler(): number[] {
  try { const v = JSON.parse(localStorage.getItem(CHAVE) || '[]'); return Array.isArray(v) ? v.filter((x) => Number.isInteger(x)).slice(0, MAX_COMPARAR) : []; } catch { return []; }
}
