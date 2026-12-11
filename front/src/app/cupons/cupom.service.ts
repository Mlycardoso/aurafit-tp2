import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';
import { Cupom, CupomPayload } from './cupom.model';

/** Cupons de desconto (somente ADMIN). */
@Injectable({ providedIn: 'root' })
export class CupomService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/cupons`;

  listar(): Observable<Cupom[]> {
    return this.http.get<Cupom[]>(this.url);
  }

  criar(payload: CupomPayload): Observable<Cupom> {
    return this.http.post<Cupom>(this.url, payload);
  }

  alterar(id: number, payload: CupomPayload): Observable<Cupom> {
    return this.http.put<Cupom>(`${this.url}/${id}`, payload);
  }

  excluir(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
