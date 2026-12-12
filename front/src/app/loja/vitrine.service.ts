import { AlergenoDeclarado } from '../shared/composicao';
import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';
import { PageResponse } from '../shared/page-response.model';

/** Contrato público da loja (`/vitrine`): sem estoque exato nem fornecedores. */
export type Disponibilidade = 'DISPONIVEL' | 'ULTIMAS_UNIDADES' | 'ESGOTADO' | 'INDISPONIVEL';
export type Ordem = 'nome' | 'menor-preco' | 'maior-preco' | 'custo-beneficio';

export interface OpcaoFreteCotada { tipo: 'NORMAL' | 'RAPIDA'; nome: string; frete: number; freteTabela: number; gratis: boolean; diasUteis: number; prazoEstimado: string; }
export interface CotacaoFrete { cep: string; municipio: string; uf: string; pesoTotalGramas: number; subtotal: number; gratisAPartirDe: number | null; gratisTipoEntrega: string | null; opcoes: OpcaoFreteCotada[]; }
export interface CupomValidado { codigo: string; descricao: string | null; tipo: string; valor: number; subtotal: number; desconto: number; subtotalComDesconto: number; }

export interface Referencia {
  id: number;
  nome: string;
}

export interface ProdutoVitrine {
  id: number;
  nome: string;
  descricao: string | null;
  preco: number;
  sku?: string | null;
  sabor?: string | null;
  pesoGramas?: number | null;
  imagemUrl?: string | null;
  categoria: Referencia;
  marca?: Referencia | null;
  disponibilidade: Disponibilidade;
  vendavel: boolean;
  limiteCompra: number;
  gtin?: string | null;
  /** No detalhe e nas listas da vitrine (para o Raio-X do card); no carrinho vem null. */
  nutricao?: NutricaoVitrine | null;
  /** Selos (null = não informado); também nas listas. */
  zeroLactose?: boolean | null;
  vegano?: boolean | null;
  semAcucar?: boolean | null;
  /** Só no detalhe. */
  ingredientes?: string | null;
  alergenos?: AlergenoDeclarado[] | null;
  mediaAvaliacoes?: number;
  quantidadeAvaliacoes?: number;
}

/** Tabela nutricional pública, por porção, com os cálculos feitos pela API. */
export interface NutricaoVitrine {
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
  fonte: 'MANUAL' | 'OPEN_FOOD_FACTS';
  proteinaPorDoseG: number;
  percentualProteina: number;
  /** Doses inteiras na embalagem; null quando o produto não tem peso cadastrado. */
  dosesPorEmbalagem?: number | null;
}

export interface FiltrosVitrine {
  categorias: Referencia[];
  marcas: Referencia[];
  sabores: string[];
  pesos: number[];
  precoMin: number | null;
  precoMax: number | null;
}

export interface ConsultaVitrine {
  q?: string;
  categoria?: number | null;
  marca?: number | null;
  sabor?: string;
  peso?: number | null;
  precoMax?: number | null;
  ordenar?: Ordem;
  ids?: number[];
  page?: number;
  pageSize?: number;
}

export interface ItemValidado {
  produtoId: number;
  quantidade: number;
  produto: ProdutoVitrine | null;
  atende: boolean;
  mensagem: string | null;
}

export interface CarrinhoValidado {
  itens: ItemValidado[];
  valido: boolean;
  subtotal: number;
}

@Injectable({ providedIn: 'root' })
export class VitrineService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/vitrine`;

  listar(consulta: ConsultaVitrine): Observable<PageResponse<ProdutoVitrine>> {
    let params = new HttpParams();
    const valores: Record<string, unknown> = { ...consulta, ids: consulta.ids?.join(',') };
    for (const [chave, valor] of Object.entries(valores))
      if (valor !== undefined && valor !== null && valor !== '') params = params.set(chave, String(valor));
    return this.http.get<PageResponse<ProdutoVitrine>>(`${this.url}/produtos`, { params }).pipe(
      map((page) => ({ ...page, items: page.items.map((p) => this.normalizar(p)) })),
    );
  }

  detalhar(id: number): Observable<ProdutoVitrine> {
    return this.http.get<ProdutoVitrine>(`${this.url}/produtos/${id}`).pipe(map((p) => this.normalizar(p)));
  }

  /** Com `categoria`, a lista de marcas traz só as que têm produtos à venda daquele tipo. */
  filtros(categoria?: number | null): Observable<FiltrosVitrine> {
    const params = categoria ? new HttpParams().set('categoria', categoria) : undefined;
    return this.http.get<FiltrosVitrine>(`${this.url}/filtros`, { params });
  }

  /** Frete e prazo pela UF do CEP (tabela da API); so cidade e UF voltam. */
  cotarFrete(cep: string, itens: { produtoId: number; quantidade: number }[]): Observable<CotacaoFrete> {
    return this.http.post<CotacaoFrete>(`${this.url}/frete`, { cep, itens });
  }

  /** Desconto do cupom sobre os produtos (CLIENTE); nada e gravado, o pedido valida de novo. */
  validarCupom(codigo: string, itens: { produtoId: number; quantidade: number }[]): Observable<CupomValidado> {
    return this.http.post<CupomValidado>(`${this.url}/cupons/validar`, { codigo, itens });
  }

  validarCarrinho(itens: { produtoId: number; quantidade: number }[]): Observable<CarrinhoValidado> {
    return this.http.post<CarrinhoValidado>(`${this.url}/carrinho/validar`, { itens }).pipe(
      map((resposta) => ({
        ...resposta,
        itens: resposta.itens.map((item) => ({
          ...item,
          produto: item.produto ? this.normalizar(item.produto) : null,
        })),
      })),
    );
  }

  private normalizar(produto: ProdutoVitrine): ProdutoVitrine {
    return {
      ...produto,
      imagemUrl: produto.imagemUrl ? new URL(`${API_BASE_URL}${produto.imagemUrl}`, document.baseURI).href : null,
    };
  }
}
