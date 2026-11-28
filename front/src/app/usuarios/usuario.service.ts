import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { PageResponse } from '../shared/page-response.model';
import { Cliente } from '../clientes/cliente.service';
import { API_BASE_URL } from '../auth/auth.service';

export type Perfil = 'ADMIN' | 'CLIENTE';
export const perfis: {id: Perfil; nome: string}[] = [
  {id: 'ADMIN', nome: 'Administrador'},
  {id: 'CLIENTE', nome: 'Cliente'}
];
export interface UsuarioPayload {
  idCliente?: number | null;
  nome: string; email: string; ativo: boolean; perfis: Perfil[];
}
export interface Usuario extends UsuarioPayload { id: number; keycloakId: string; cliente?: Cliente | null; }

@Injectable({providedIn: 'root'})
export class UsuarioService {
  private http = inject(HttpClient);
  private url = `${API_BASE_URL}/usuarios`;
  listar(nome = '', page = 0) {
    const url = nome.trim() ? this.url + '/nome/' + encodeURIComponent(nome.trim()) : this.url;
    return this.http.get<PageResponse<Usuario>>(url, {params: {page, pageSize: 10}});
  }
  buscar(id: number) { return this.http.get<Usuario>(this.url + '/' + id); }
  salvar(id: number | null, dto: UsuarioPayload) {
    return id ? this.http.put<Usuario>(this.url + '/' + id, dto) : this.http.post<Usuario>(this.url, dto);
  }
  excluir(id: number) { return this.http.delete<void>(this.url + '/' + id); }
}
