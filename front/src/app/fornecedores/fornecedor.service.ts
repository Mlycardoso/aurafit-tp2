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
}
@Injectable({ providedIn: 'root' })
export class FornecedorService {
  private http = inject(HttpClient);
  private url = `${API_BASE_URL}/fornecedores`;
  listar(nome: string, page: number) {
    const url = nome.trim() ? this.url + '/nome/' + encodeURIComponent(nome.trim()) : this.url;
    return this.http.get<PageResponse<Fornecedor>>(url, { params: { page, pageSize: 10 } });
  }
  buscar(id: number) { return this.http.get<Fornecedor>(this.url + '/' + id); }
  listarOpcoes(): Observable<Fornecedor[]> {
    return this.listar('', 0).pipe(
      expand(p => p.page + 1 < p.totalPages ? this.listar('', p.page + 1) : EMPTY),
      reduce((items, p) => [...items, ...p.items], [] as Fornecedor[]),
    );
  }
  buscarCnpj(cnpj: string) { return this.http.get<Fornecedor>(this.url + '/cnpj/' + cnpj); }
  /** Fornecedor não é apagado: inativar preserva os vínculos com produtos. Reativar pela edição. */
  inativar(id: number) { return this.http.patch<void>(this.url + '/' + id + '/inativar', {}); }
  consultar(cep: string) { return this.http.get<Cep>(this.url + '/cep/' + cep); }
  salvar(id: number | null, dto: FornecedorPayload): Observable<Fornecedor | void> {
    return id ? this.http.put<void>(this.url + '/' + id, dto) : this.http.post<Fornecedor>(this.url, dto);
  }
}
