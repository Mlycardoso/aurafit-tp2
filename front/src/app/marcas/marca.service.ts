import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';

import { Marca, MarcaPayload } from './marca.model';

@Injectable({ providedIn: 'root' })
export class MarcaService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/marcas`;

  /** Todas as marcas, inclusive inativas (somente ADMIN), para o cadastro de produto. */
  opcoes(): Observable<Marca[]> {
    return this.http.get<Marca[]>(`${this.url}/opcoes`);
  }

  findAll(nome = ''): Observable<Marca[]> {
    const endpoint = nome.trim() ? `${this.url}/nome/${encodeURIComponent(nome.trim())}` : this.url;
    return this.http.get<Marca[]>(endpoint);
  }

  /** Produtos hoje à venda que sairiam da loja com a inativação (somente ADMIN). */
  produtosAVenda(id: number): Observable<number> {
    return this.http.get<{ quantidade: number }>(`${this.url}/${id}/produtos-a-venda`).pipe(map((r) => r.quantidade));
  }

  findById(id: number): Observable<Marca> {
    return this.http.get<Marca>(`${this.url}/${id}`);
  }

  create(payload: MarcaPayload): Observable<Marca> {
    return this.http.post<Marca>(this.url, payload);
  }

  update(id: number, payload: MarcaPayload): Observable<Marca> {
    return this.http.put<Marca>(`${this.url}/${id}`, payload);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
