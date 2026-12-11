import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../auth/auth.service';
import { StatusPedido } from '../pedidos/pedido.service';

export interface ProdutoEstoqueAdmin { id: number; nome: string; sku: string | null; estoque: number; }
export interface PedidoRecenteAdmin { id: number; dataHora: string; nomeCliente: string; status: StatusPedido; total: number; }
export interface DashboardAdmin {
  pedidosHoje: number; vendasHoje: number; pedidosMes: number; vendasMes: number; ticketMedioMes: number;
  aEnviar: number; aguardandoPagamento: number; canceladosOuExpiradosMes: number;
  estoqueBaixo: ProdutoEstoqueAdmin[]; semPeso: ProdutoEstoqueAdmin[]; ultimosPedidos: PedidoRecenteAdmin[];
}

@Injectable({ providedIn: 'root' })
export class DashboardService {
  private readonly http = inject(HttpClient);
  buscar() { return this.http.get<DashboardAdmin>(`${API_BASE_URL}/admin/dashboard`); }
}
