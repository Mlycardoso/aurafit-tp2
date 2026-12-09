import { Categoria } from '../categorias/categoria.model';

export interface Marca {
  id: number;
  nome: string;
  descricao: string | null;
  ativo: boolean;
  /** Categorias (tipos de whey) em que a marca pode ter produtos. */
  categorias?: Categoria[];
}

/** Sem `idsCategorias`, a API mantém os vínculos atuais; com a lista, substitui. */
export interface MarcaPayload {
  nome: string;
  descricao: string | null;
  ativo: boolean;
  idsCategorias?: number[];
}
