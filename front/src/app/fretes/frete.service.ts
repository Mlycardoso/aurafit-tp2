import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';
import { FaixaFrete, FaixaFretePayload, FreteConfig, TabelaFrete } from './frete.model';

/** Tabela de frete e frete grátis (somente ADMIN). */
@Injectable({ providedIn: 'root' })
export class FreteService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/fretes`;

  tabela(): Observable<TabelaFrete> {
    return this.http.get<TabelaFrete>(this.url);
  }

  criar(payload: FaixaFretePayload): Observable<FaixaFrete> {
    return this.http.post<FaixaFrete>(this.url, payload);
  }

  alterar(id: number, payload: FaixaFretePayload): Observable<FaixaFrete> {
    return this.http.put<FaixaFrete>(`${this.url}/${id}`, payload);
  }

  excluir(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }

  config(): Observable<FreteConfig> {
    return this.http.get<FreteConfig>(`${this.url}/config`);
  }

  salvarConfig(config: FreteConfig): Observable<FreteConfig> {
    return this.http.put<FreteConfig>(`${this.url}/config`, config);
  }
}
