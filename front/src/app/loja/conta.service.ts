import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../auth/auth.service';

/** Cadastro do proprio cliente (GET/PUT /auth/me/cliente). */
export interface ContaCliente {
  id: number; nome: string; email: string; telefone: string; telefones?: string[]; cpf?: string | null;
  cep: string; logradouro: string; bairro: string; numero: string; complemento?: string | null;
  municipio: { nome: string; estado: { sigla: string } };
}
export interface ContaClientePayload {
  nome: string; telefone: string; cep: string; logradouro: string; bairro: string; numero: string; complemento: string | null;
}

/** "Minha conta": sempre a conta do token; a API nao recebe id. */
@Injectable({ providedIn: 'root' })
export class ContaService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/auth/me`;
  dados() { return this.http.get<ContaCliente>(`${this.url}/cliente`); }
  atualizar(payload: ContaClientePayload) { return this.http.put<ContaCliente>(`${this.url}/cliente`, payload); }
  trocarSenha(senhaAtual: string, novaSenha: string) { return this.http.post<void>(`${this.url}/senha`, { senhaAtual, novaSenha }); }
  exportar() { return this.http.get(`${this.url}/dados`, { responseType: 'blob', observe: 'response' }); }
  excluir(senhaAtual: string) { return this.http.delete<void>(`${this.url}/cliente`, { body: { senhaAtual } }); }
}
