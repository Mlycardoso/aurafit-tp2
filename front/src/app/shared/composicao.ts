/** Composição do produto (V6): selos, ingredientes e alergênicos. Mantenha igual aos enums Alergeno/TipoAlergeno da API. */
export type Alergeno = 'LEITE' | 'SOJA' | 'GLUTEN' | 'OVO' | 'AMENDOIM' | 'CASTANHAS' | 'PEIXE' | 'CRUSTACEOS' | 'LATEX';
export type TipoAlergeno = 'CONTEM' | 'PODE_CONTER';

export interface AlergenoDeclarado {
  alergeno: Alergeno;
  tipo: TipoAlergeno;
}

/** Na ordem da API. Castanhas agrupa as oleaginosas (amêndoa, avelã, caju, castanha-do-pará, macadâmia, nozes...). */
export const ALERGENOS: { valor: Alergeno; nome: string }[] = [
  { valor: 'LEITE', nome: 'Leite' },
  { valor: 'SOJA', nome: 'Soja' },
  { valor: 'GLUTEN', nome: 'Glúten' },
  { valor: 'OVO', nome: 'Ovo' },
  { valor: 'AMENDOIM', nome: 'Amendoim' },
  { valor: 'CASTANHAS', nome: 'Castanhas' },
  { valor: 'PEIXE', nome: 'Peixe' },
  { valor: 'CRUSTACEOS', nome: 'Crustáceos' },
  { valor: 'LATEX', nome: 'Látex natural' },
];

const nome = (a: Alergeno) => ALERGENOS.find((x) => x.valor === a)?.nome.toLowerCase() ?? a;

function juntar(itens: string[]): string {
  return itens.length < 2 ? itens.join('') : `${itens.slice(0, -1).join(', ')} e ${itens[itens.length - 1]}`;
}

/** Frases no estilo do rótulo: "Alérgicos: contém leite e soja." e "Pode conter glúten." */
export function declaracaoAlergenos(lista: AlergenoDeclarado[]): string[] {
  const contem = lista.filter((a) => a.tipo === 'CONTEM').map((a) => nome(a.alergeno));
  const pode = lista.filter((a) => a.tipo === 'PODE_CONTER').map((a) => nome(a.alergeno));
  const frases: string[] = [];
  if (contem.length) frases.push(`Alérgicos: contém ${juntar(contem)}.`);
  if (pode.length) frases.push(`${contem.length ? 'Pode' : 'Alérgicos: pode'} conter ${juntar(pode)}.`);
  return frases;
}

/** Selo tri-estado no formulário: '' = não informado. */
export type SeloForm = '' | 'sim' | 'nao';
export const seloParaForm = (v: boolean | null | undefined): SeloForm => (v === true ? 'sim' : v === false ? 'nao' : '');
export const seloDoForm = (v: SeloForm): boolean | null => (v === 'sim' ? true : v === 'nao' ? false : null);
