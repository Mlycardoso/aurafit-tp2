import { Categoria } from '../categorias/categoria.model';
import { Marca } from '../marcas/marca.model';
import { Nutricao, NutricaoPayload } from './nutricao';
import { AlergenoDeclarado } from '../shared/composicao';

export interface Produto {
  id: number;
  imagemUrl?: string | null;
  sku?: string | null;
  sabor?: string | null;
  pesoGramas?: number | null;
  nome: string;
  descricao: string | null;
  preco: number;
  estoque: number;
  ativo: boolean;
  categoria: Categoria;
  marca?: Marca | null;
  fornecedores?: { id: number; nome: string; ativo: boolean }[];
  gtin?: string | null;
  /** Só vem no detalhe (GET /produtos/{id}), na criação e na edição. */
  nutricao?: Nutricao | null;
  /** Selos: null = não informado. */
  zeroLactose?: boolean | null;
  vegano?: boolean | null;
  semAcucar?: boolean | null;
  ingredientes?: string | null;
  /** Só no detalhe, na criação e na edição. */
  alergenos?: AlergenoDeclarado[] | null;
}

export interface ProdutoPayload {
  sku?: string | null;
  sabor?: string | null;
  pesoGramas?: number | null;
  nome: string;
  descricao: string | null;
  preco: number;
  estoque: number;
  ativo: boolean;
  idCategoria: number;
  idMarca?: number | null;
  idsFornecedores?: number[];
  /** Vazio ou null remove o código. */
  gtin?: string | null;
  /** Omitida ou null preserva a tabela atual; para remover use ProdutoService.removerNutricao. */
  nutricao?: NutricaoPayload | null;
  /** Gravados como vierem: null = não informado. */
  zeroLactose?: boolean | null;
  vegano?: boolean | null;
  semAcucar?: boolean | null;
  ingredientes?: string | null;
  /** Omitida ou null preserva; [] remove todos. */
  alergenos?: AlergenoDeclarado[] | null;
}
