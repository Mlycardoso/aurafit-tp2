import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';

import { Categoria, CategoriaPayload } from './categoria.model';

@Injectable({ providedIn: 'root' })
export class CategoriaService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/categorias`;

  /** Todas as categorias, inclusive inativas (somente ADMIN), para o cadastro de produto. */
  opcoes(): Observable<Categoria[]> {
    return this.http.get<Categoria[]>(`${this.url}/opcoes`);
  }

  findAll(nome = ''): Observable<Categoria[]> {
    const endpoint = nome.trim() ? `${this.url}/nome/${encodeURIComponent(nome.trim())}` : this.url;
    return this.http.get<Categoria[]>(endpoint);
  }

  /** Produtos hoje à venda que sairiam da loja com a inativação (somente ADMIN). */
  produtosAVenda(id: number): Observable<number> {
    return this.http.get<{ quantidade: number }>(`${this.url}/${id}/produtos-a-venda`).pipe(map((r) => r.quantidade));
  }

  findById(id: number): Observable<Categoria> {
    return this.http.get<Categoria>(`${this.url}/${id}`);
  }

  create(payload: CategoriaPayload): Observable<Categoria> {
    return this.http.post<Categoria>(this.url, payload);
  }

  update(id: number, payload: CategoriaPayload): Observable<Categoria> {
    return this.http.put<Categoria>(`${this.url}/${id}`, payload);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
