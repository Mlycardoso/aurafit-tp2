import { HttpErrorResponse } from '@angular/common/http';
import { ALERGENOS, AlergenoDeclarado, SeloForm } from '../shared/composicao';
import { NutricaoPayload, NutricaoValores } from './nutricao';

/** Valores por 100 g (sódio em mg), como `ImportacaoOpenFoodFactsDTO.Por100g` da API. */
export type Por100g = Record<Exclude<keyof NutricaoValores, 'porcaoG' | 'medidaCaseira'>, number | null>;

/** Pré-visualização de GET /nutricao/importar/{gtin} (nada é gravado pela API). */
export interface ImportacaoOff {
  gtin: string;
  nomeProduto: string | null;
  marca: string | null;
  /** null quando o Open Food Facts não informa a porção em gramas. */
  nutricao: NutricaoPayload | null;
  /** Valores por 100 g, quando existem; sem a porção, a tela calcula a tabela com a porção do rótulo. */
  por100g: Por100g | null;
  ingredientes: string | null;
  alergenos: AlergenoDeclarado[];
  /** Tags fora da lista da loja (ex.: en:mustard). */
  alergenosNaoMapeados: string[];
  /** Só true (declarado no rótulo) ou null (sem informação). */
  zeroLactose: boolean | null;
  vegano: boolean | null;
  semAcucar: boolean | null;
  avisos: string[];
  importadoEm: string;
  atribuicao: string;
}

/** O que o formulário recebe ao clicar em "Aplicar ao formulário". Campos null = manter o valor atual. */
export interface AplicacaoOff {
  nutricao: NutricaoPayload | null;
  ingredientes: string | null;
  /** null = o Open Food Facts não declarou alergênicos; mantém os atuais. */
  alergenos: AlergenoDeclarado[] | null;
  zeroLactose: boolean | null;
  vegano: boolean | null;
  semAcucar: boolean | null;
}

/** Valores do formulário usados na comparação "atual × importado". */
export interface ValoresAtuais {
  nutricao: Partial<Record<keyof NutricaoValores, number | string | null>> | null;
  ingredientes: string;
  alergenos: Partial<Record<string, string>>;
  zeroLactose: SeloForm;
  vegano: SeloForm;
  semAcucar: SeloForm;
}

const CAMPOS_100G: (keyof Por100g)[] = ['valorEnergeticoKcal', 'carboidratosG', 'acucaresTotaisG', 'acucaresAdicionadosG',
  'proteinasG', 'gordurasTotaisG', 'gordurasSaturadasG', 'gordurasTransG', 'fibraAlimentarG', 'sodioMg'];

/** Porção válida para o cálculo: maior que zero, até 500 g, até duas casas. */
export function porcaoValida(valor: unknown): number | null {
  const n = typeof valor === 'number' ? valor : Number(String(valor ?? '').replace(',', '.'));
  return Number.isFinite(n) && n > 0 && n <= 500 && Math.abs(Math.round(n * 100) - n * 100) < 1e-6 ? n : null;
}

/** Tabela por porção a partir dos valores por 100 g: valor × porção / 100, com duas casas. */
export function tabelaPorPorcao(por100g: Por100g, porcaoG: number, importadoEm: string): NutricaoPayload {
  const calc = (v: number | null) => (v === null || v === undefined ? null : Math.round(v * porcaoG) / 100);
  const valores = Object.fromEntries(CAMPOS_100G.map((c) => [c, calc(por100g[c])])) as Record<keyof Por100g, number | null>;
  return {
    porcaoG, medidaCaseira: null,
    valorEnergeticoKcal: valores.valorEnergeticoKcal as number, carboidratosG: valores.carboidratosG as number,
    acucaresTotaisG: valores.acucaresTotaisG, acucaresAdicionadosG: valores.acucaresAdicionadosG,
    proteinasG: valores.proteinasG as number, gordurasTotaisG: valores.gordurasTotaisG as number,
    gordurasSaturadasG: valores.gordurasSaturadasG, gordurasTransG: valores.gordurasTransG,
    fibraAlimentarG: valores.fibraAlimentarG, sodioMg: valores.sodioMg,
    fonte: 'OPEN_FOOD_FACTS', importadoEm,
  };
}

/** Tabela que será aplicada: a da API, ou a calculada com a porção informada pelo admin. */
export function tabelaImportada(r: ImportacaoOff, porcaoInformada: unknown): NutricaoPayload | null {
  if (r.nutricao) return r.nutricao;
  const porcao = porcaoValida(porcaoInformada);
  return r.por100g && porcao !== null ? tabelaPorPorcao(r.por100g, porcao, r.importadoEm) : null;
}

/** O Open Food Facts trouxe só valores por 100 g: falta a porção do rótulo para montar a tabela. */
export function precisaDePorcao(r: ImportacaoOff): boolean {
  return !r.nutricao && !!r.por100g;
}

export function montarAplicacao(r: ImportacaoOff, porcaoInformada: unknown): AplicacaoOff {
  return {
    nutricao: tabelaImportada(r, porcaoInformada),
    ingredientes: r.ingredientes,
    alergenos: r.alergenos.length ? r.alergenos : null,
    zeroLactose: r.zeroLactose === true ? true : null,
    vegano: r.vegano === true ? true : null,
    semAcucar: r.semAcucar === true ? true : null,
  };
}

/** Linha da comparação lado a lado. */
export interface LinhaComparacao { campo: string; atual: string; importado: string; muda: boolean; }

const ROTULOS: [keyof NutricaoValores, string, string][] = [
  ['porcaoG', 'Porção', 'g'], ['medidaCaseira', 'Medida caseira', ''], ['valorEnergeticoKcal', 'Valor energético', 'kcal'],
  ['carboidratosG', 'Carboidratos', 'g'], ['acucaresTotaisG', 'Açúcares totais', 'g'], ['acucaresAdicionadosG', 'Açúcares adicionados', 'g'],
  ['proteinasG', 'Proteínas', 'g'], ['gordurasTotaisG', 'Gorduras totais', 'g'], ['gordurasSaturadasG', 'Gorduras saturadas', 'g'],
  ['gordurasTransG', 'Gorduras trans', 'g'], ['fibraAlimentarG', 'Fibra alimentar', 'g'], ['sodioMg', 'Sódio', 'mg'],
];
const VAZIO = '—';
const MANTEM = 'sem dados (mantém o atual)';

function numero(v: unknown, unidade: string): string {
  if (v === null || v === undefined || v === '') return VAZIO;
  if (typeof v === 'string' && Number.isNaN(Number(v))) return v;
  const n = Number(v).toLocaleString('pt-BR', { maximumFractionDigits: 2 });
  return unidade ? `${n} ${unidade}` : n;
}
const selo = (v: SeloForm) => (v === 'sim' ? 'Sim' : v === 'nao' ? 'Não' : 'Não informado');
const resumoTexto = (t: string | null | undefined) => (!t?.trim() ? VAZIO : t.trim().length > 90 ? t.trim().slice(0, 90) + '…' : t.trim());

function alergenosAtuais(a: Partial<Record<string, string>>): string {
  const itens = ALERGENOS.filter((x) => a[x.valor]).map((x) => `${x.nome} (${a[x.valor] === 'CONTEM' ? 'contém' : 'pode conter'})`);
  return itens.length ? itens.join(', ') : 'Nenhum declarado';
}
function alergenosImportados(lista: AlergenoDeclarado[]): string {
  return lista.map((a) => `${ALERGENOS.find((x) => x.valor === a.alergeno)?.nome ?? a.alergeno} (${a.tipo === 'CONTEM' ? 'contém' : 'pode conter'})`).join(', ');
}

/** Comparação "valores atuais × importados", na ordem do formulário. */
export function compararComAtual(atual: ValoresAtuais, aplicacao: AplicacaoOff): LinhaComparacao[] {
  const linhas: LinhaComparacao[] = [];
  for (const [campo, rotulo, unidade] of ROTULOS) {
    const a = numero(atual.nutricao?.[campo], unidade);
    // Medida caseira nao e nutriente: sem ela no Open Food Facts, o formulario mantem a atual.
    const semMedida = campo === 'medidaCaseira' && !aplicacao.nutricao?.medidaCaseira;
    const i = aplicacao.nutricao && !semMedida ? numero(aplicacao.nutricao[campo], unidade) : MANTEM;
    if (semMedida) { linhas.push({ campo: rotulo, atual: a, importado: MANTEM, muda: false }); continue; }
    linhas.push({ campo: rotulo, atual: a, importado: i, muda: !!aplicacao.nutricao && a !== i });
  }
  const ingAtual = resumoTexto(atual.ingredientes);
  linhas.push(aplicacao.ingredientes === null
    ? { campo: 'Ingredientes', atual: ingAtual, importado: MANTEM, muda: false }
    : { campo: 'Ingredientes', atual: ingAtual, importado: resumoTexto(aplicacao.ingredientes),
      muda: atual.ingredientes.trim() !== aplicacao.ingredientes.trim() });
  for (const [nome, rotulo] of [['zeroLactose', 'Zero lactose'], ['vegano', 'Vegano'], ['semAcucar', 'Sem açúcar']] as const) {
    const sim = aplicacao[nome] === true;
    linhas.push({ campo: rotulo, atual: selo(atual[nome]), importado: sim ? 'Sim' : MANTEM, muda: sim && atual[nome] !== 'sim' });
  }
  const aAtual = alergenosAtuais(atual.alergenos);
  const aImp = aplicacao.alergenos ? alergenosImportados(aplicacao.alergenos) : MANTEM;
  linhas.push({ campo: 'Alergênicos', atual: aAtual, importado: aImp, muda: !!aplicacao.alergenos && aAtual !== aImp });
  return linhas;
}

/** Mensagens da busca; 404, 429 e 503 trazem o texto amigável da API, com um padrão caso ele falte. */
export function erroImportacao(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    const detalhe: string | undefined = e.error?.errors?.[0]?.message ?? e.error?.detail;
    switch (e.status) {
      case 0: return 'Não foi possível conectar ao servidor. Tente de novo em instantes.';
      case 400: return detalhe ?? 'Código de barras inválido.';
      case 404: return detalhe ?? 'Produto não encontrado no Open Food Facts. Confira o código ou preencha a tabela manualmente.';
      case 429: return detalhe ?? 'Muitas consultas seguidas ao Open Food Facts. Aguarde um minuto e tente de novo.';
      case 503: return detalhe ?? 'O Open Food Facts não respondeu agora. Tente mais tarde ou preencha a tabela manualmente.';
    }
  }
  return 'Não foi possível consultar o Open Food Facts agora. Preencha a tabela manualmente.';
}
