import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { EMPTY, Observable, expand, reduce } from 'rxjs';
import { PageResponse } from '../shared/page-response.model';
import { API_BASE_URL } from '../auth/auth.service';
export interface Cep { cep: string; logradouro: string; bairro: string; municipio: string; uf: string; }
export interface FornecedorPayload {
  cnpj: string; ativo?: boolean; telefones?: string[];
  nome: string; email: string; telefone: string; cep: string; logradouro: string;
  bairro: string; numero: string; complemento: string;
}
export interface Fornecedor extends FornecedorPayload {
  id: number; municipio: { nome: string; estado: { sigla: string } };
  /** Produtos vinculados; vem só na listagem. */
  quantidadeProdutos?: number | null;
}
export type SituacaoFornecedor = 'todos' | 'ativos' | 'inativos';
/** Colunas ordenáveis aceitas pela API (lista branca). */
export type OrdemFornecedor = 'nome' | 'cnpj' | 'municipio' | 'uf' | 'situacao' | 'produtos';
export interface FiltrosFornecedor {
  q?: string; uf?: string; municipio?: string; situacao?: SituacaoFornecedor;
  sort?: OrdemFornecedor; dir?: 'asc' | 'desc'; page?: number; pageSize?: number;
}
@Injectable({ providedIn: 'root' })
export class FornecedorService {
  private http = inject(HttpClient);
  private url = `${API_BASE_URL}/fornecedores`;
  /** GET /fornecedores com filtros; valores vazios não vão para a URL. */
  listar(filtros: FiltrosFornecedor = {}) {
    const params: Record<string, string | number> = { page: filtros.page ?? 0, pageSize: filtros.pageSize ?? 10 };
    for (const chave of ['q', 'uf', 'municipio', 'situacao', 'sort', 'dir'] as const) {
      const valor = filtros[chave]?.trim();
      if (valor) params[chave] = valor;
    }
    return this.http.get<PageResponse<Fornecedor>>(this.url, { params });
  }
  buscar(id: number) { return this.http.get<Fornecedor>(this.url + '/' + id); }
  listarOpcoes(): Observable<Fornecedor[]> {
    return this.listar({ pageSize: 100 }).pipe(
      expand(p => p.page + 1 < p.totalPages ? this.listar({ page: p.page + 1, pageSize: 100 }) : EMPTY),
      reduce((items, p) => [...items, ...p.items], [] as Fornecedor[]),
    );
  }
  buscarCnpj(cnpj: string) { return this.http.get<Fornecedor>(this.url + '/cnpj/' + cnpj); }
  /** Fornecedor não é apagado: inativar preserva os vínculos com produtos. */
  inativar(id: number) { return this.http.patch<void>(this.url + '/' + id + '/inativar', {}); }
  reativar(id: number) { return this.http.patch<void>(this.url + '/' + id + '/reativar', {}); }
  consultar(cep: string) { return this.http.get<Cep>(this.url + '/cep/' + cep); }
  salvar(id: number | null, dto: FornecedorPayload): Observable<Fornecedor | void> {
    return id ? this.http.put<void>(this.url + '/' + id, dto) : this.http.post<Fornecedor>(this.url, dto);
  }
}
