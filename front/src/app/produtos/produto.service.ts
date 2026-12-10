import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';

import { PageResponse } from '../shared/page-response.model';
import { Produto, ProdutoPayload } from './produto.model';
import { ImportacaoOff } from './importacao-off';

export type SituacaoProduto = 'todos' | 'ativos' | 'inativos';

/** Cadastro completo de produtos (somente ADMIN). A loja usa o VitrineService. */
@Injectable({ providedIn: 'root' })
export class ProdutoService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/produtos`;

  findAll(nome = '', page = 0, pageSize = 5, situacao: SituacaoProduto = 'todos'): Observable<PageResponse<Produto>> {
    const endpoint = nome.trim() ? `${this.url}/nome/${encodeURIComponent(nome.trim())}` : this.url;
    let params = new HttpParams().set('page', page).set('pageSize', pageSize);
    if (situacao !== 'todos') params = params.set('situacao', situacao);
    return this.http.get<PageResponse<Produto>>(endpoint, { params }).pipe(
      map(page => ({ ...page, items: page.items.map(p => this.normalizar(p)) })));
  }

  findById(id: number): Observable<Produto> {
    return this.http.get<Produto>(`${this.url}/${id}`).pipe(map(p => this.normalizar(p)));
  }

  create(payload: ProdutoPayload): Observable<Produto> {
    return this.http.post<Produto>(this.url, payload);
  }

  update(id: number, payload: ProdutoPayload): Observable<Produto> {
    return this.http.put<Produto>(`${this.url}/${id}`, payload);
  }

  /** Pré-visualização do Open Food Facts pelo GTIN (a API consulta; nada é gravado). */
  importarOpenFoodFacts(gtin: string): Observable<ImportacaoOff> {
    return this.http.get<ImportacaoOff>(`${API_BASE_URL}/nutricao/importar/${encodeURIComponent(gtin)}`);
  }

  /** Remove a tabela nutricional (enviar nutricao null no update apenas a preserva). */
  removerNutricao(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}/nutricao`);
  }

  inativar(id: number): Observable<void> {
    return this.http.patch<void>(`${this.url}/${id}/inativar`, {});
  }

  private normalizar(produto: Produto): Produto {
    return { ...produto, imagemUrl: produto.imagemUrl ? this.imagemAbsoluta(produto.imagemUrl) : null };
  }

  private imagemAbsoluta(caminho: string): string {
    return new URL(`${API_BASE_URL}${caminho}`, document.baseURI).href;
  }

  enviarImagem(id: number, arquivo: File): Observable<{ imagemUrl: string; aviso: string | null }> {
    const form = new FormData();
    form.append('arquivo', arquivo);
    return this.http.post<{ imagemUrl: string; aviso: string | null }>(`${this.url}/${id}/imagem`, form).pipe(
      map(result => ({ ...result, imagemUrl: this.imagemAbsoluta(result.imagemUrl) })));
  }

  removerImagem(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}/imagem`);
  }

  baixarImagem(id: number): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/imagem?download=true`, { responseType: 'blob' });
  }
}
