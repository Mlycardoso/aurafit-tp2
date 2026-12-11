/** Tabela nutricional por porção (gramas; sódio em mg), igual ao NutricaoDTO da API. */
export type FonteNutricao = 'MANUAL' | 'OPEN_FOOD_FACTS';

export interface NutricaoValores {
  porcaoG: number;
  medidaCaseira?: string | null;
  valorEnergeticoKcal: number;
  carboidratosG: number;
  acucaresTotaisG?: number | null;
  acucaresAdicionadosG?: number | null;
  proteinasG: number;
  gordurasTotaisG: number;
  gordurasSaturadasG?: number | null;
  gordurasTransG?: number | null;
  fibraAlimentarG?: number | null;
  sodioMg?: number | null;
}

export interface NutricaoPayload extends NutricaoValores {
  fonte: FonteNutricao;
  /** Obrigatória para OPEN_FOOD_FACTS; a API grava nula para MANUAL. */
  importadoEm?: string | null;
}

export interface Nutricao extends NutricaoPayload {
  atualizadoEm?: string | null;
}

type Parcial = Partial<Record<keyof NutricaoValores, number | string | null>>;

const num = (v: unknown): number | null => (v === null || v === undefined || v === '' ? null : Number(v));

/**
 * Regras de sanidade da tabela. São só avisos: rótulos reais arredondam, então a API não bloqueia por elas
 * (bloqueia apenas porção <= 0, valores negativos e proteína maior que a porção).
 */
export function avisosNutricao(n: Parcial): string[] {
  const porcao = num(n.porcaoG), proteina = num(n.proteinasG), carbo = num(n.carboidratosG);
  const gordura = num(n.gordurasTotaisG), kcal = num(n.valorEnergeticoKcal);
  const avisos: string[] = [];
  if (porcao !== null && porcao > 0 && (porcao < 15 || porcao > 60)) {
    avisos.push(`Porção de ${fmt(porcao)} g fora do comum para whey (15 a 60 g). Confira o rótulo.`);
  }
  if (porcao && proteina !== null && proteina <= porcao) {
    const pct = (proteina / porcao) * 100;
    if (pct < 50 || pct > 95) {
      avisos.push(`Proteína com ${Math.round(pct)}% da porção; o esperado para whey é de 50% a 95%. Confira o rótulo.`);
    }
  }
  if (kcal !== null && proteina !== null && carbo !== null && gordura !== null) {
    const estimado = 4 * proteina + 4 * carbo + 9 * gordura;
    if (estimado > 0 && Math.abs(kcal - estimado) / estimado > 0.15) {
      avisos.push(`Valor energético de ${fmt(kcal)} kcal difere mais de 15% do estimado pelos macronutrientes `
        + `(4 × proteína + 4 × carboidratos + 9 × gorduras = ${fmt(estimado)} kcal). Confira o rótulo.`);
    }
  }
  const acucares = num(n.acucaresTotaisG);
  if (acucares !== null && carbo !== null && acucares > carbo) avisos.push('Açúcares totais maiores que os carboidratos.');
  const saturadas = num(n.gordurasSaturadasG) ?? 0, trans = num(n.gordurasTransG) ?? 0;
  if (gordura !== null && saturadas + trans > gordura) avisos.push('Gorduras saturadas e trans somam mais que as gorduras totais.');
  return avisos;
}

function fmt(valor: number): string {
  return valor.toLocaleString('pt-BR', { maximumFractionDigits: 1 });
}
