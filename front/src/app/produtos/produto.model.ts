import { Categoria } from '../categorias/categoria.model';
import { Marca } from '../marcas/marca.model';
import { Nutricao, NutricaoPayload } from './nutricao';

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
}
