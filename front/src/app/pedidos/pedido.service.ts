import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { PageResponse } from '../shared/page-response.model';
import { API_BASE_URL } from '../auth/auth.service';

export type StatusPedido = 'PENDENTE' | 'ENVIADO';
export type TipoEntrega = 'NORMAL' | 'RAPIDA';
export interface OpcaoEntrega { tipo: TipoEntrega; nome: string; frete: number; diasUteis: number; prazoEstimado: string; }
export interface PedidoItem { produtoId: number | null; nomeProduto: string; sku: string | null; quantidade: number; precoUnitario: number; }
export interface Pedido {
  id: number; dataHora: string; status: StatusPedido; tipoEntrega: TipoEntrega; frete: number; prazoEntrega: string;
  nomeCliente: string; cep: string; logradouro: string; numero: string; complemento?: string; bairro: string;
  municipio: string; estado: string; total: number; itens: PedidoItem[];
}

@Injectable({ providedIn: 'root' })
export class PedidoService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/pedidos`;
  criar(tipoEntrega: TipoEntrega, itens: { produtoId: number; quantidade: number }[]) {
    return this.http.post<Pedido>(this.url, { tipoEntrega, itens });
  }
  /** Pedidos do cliente autenticado, do mais recente para o mais antigo. */
  meus(page = 0, pageSize = 10) { return this.http.get<PageResponse<Pedido>>(this.url + '/meus', { params: { page, pageSize } }); }
  /** Um pedido; o cliente só recebe os próprios (outro id responde 404). */
  buscar(id: number) { return this.http.get<Pedido>(`${this.url}/${id}`); }
  /** Frete e prazo definidos no back-end (fonte única). */
  opcoesEntrega() { return this.http.get<OpcaoEntrega[]>(this.url + '/opcoes-entrega'); }
  listar(page: number, pageSize: number, status?: StatusPedido | '', nome?: string) {
    const params: Record<string, string | number> = { page, pageSize };
    if (status) params['status'] = status;
    if (nome?.trim()) params['nome'] = nome.trim();
    return this.http.get<PageResponse<Pedido>>(this.url, { params });
  }
  marcarEnviado(id: number) { return this.http.patch<Pedido>(`${this.url}/${id}/enviar`, {}); }
}
