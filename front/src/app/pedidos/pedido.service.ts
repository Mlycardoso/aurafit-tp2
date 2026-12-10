import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { PageResponse } from '../shared/page-response.model';
import { API_BASE_URL } from '../auth/auth.service';

export type StatusPedido = 'PENDENTE' | 'ENVIADO';
export type TipoEntrega = 'NORMAL' | 'RAPIDA';
export interface OpcaoEntrega { tipo: TipoEntrega; nome: string; frete: number; diasUteis: number; prazoEstimado: string; }
export interface PedidoItem { produtoId: number | null; nomeProduto: string; sku: string | null; quantidade: number; precoUnitario: number; }
export interface Pedido {
  id: number; dataHora: string; status: StatusPedido;
  /** Quando foi marcado como enviado; null nos pendentes e nos enviados antes do registro da data. */
  dataEnvio?: string | null; tipoEntrega: TipoEntrega; frete: number; prazoEntrega: string;
  nomeCliente: string; cep: string; logradouro: string; numero: string; complemento?: string; bairro: string;
  municipio: string; estado: string; total: number; itens: PedidoItem[];
}

export type OrdemPedido = 'dataHora' | 'prazoEntrega' | 'total' | 'nomeCliente';
/** Filtros de GET /pedidos (admin). Datas AAAA-MM-DD no fuso de São Paulo. */
export interface FiltrosPedido {
  status?: StatusPedido | ''; nome?: string; de?: string; ate?: string; tipoEntrega?: TipoEntrega | '';
  atrasados?: boolean; sort?: OrdemPedido; dir?: 'asc' | 'desc'; page: number; pageSize: number;
}
export interface ResumoPedidos { pendentes: number; atrasados: number; enviadosHoje: number; }

/** Data de hoje (AAAA-MM-DD) no fuso da loja, o mesmo usado pela API para "atrasados". */
export function hojeNaLoja(agora = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' }).format(agora);
}

/** Pendente com prazo anterior a hoje (mesma regra do filtro "atrasados" da API). */
export function estaAtrasado(pedido: Pick<Pedido, 'status' | 'prazoEntrega'>, hoje = hojeNaLoja()): boolean {
  return pedido.status === 'PENDENTE' && pedido.prazoEntrega < hoje;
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
  /** Lista do admin com filtros; só envia os filtros preenchidos. */
  listar(filtros: FiltrosPedido) {
    const params: Record<string, string | number | boolean> = { page: filtros.page, pageSize: filtros.pageSize };
    if (filtros.status) params['status'] = filtros.status;
    if (filtros.nome?.trim()) params['nome'] = filtros.nome.trim();
    if (filtros.de) params['de'] = filtros.de;
    if (filtros.ate) params['ate'] = filtros.ate;
    if (filtros.tipoEntrega) params['tipoEntrega'] = filtros.tipoEntrega;
    if (filtros.atrasados) params['atrasados'] = true;
    if (filtros.sort) params['sort'] = filtros.sort;
    if (filtros.dir) params['dir'] = filtros.dir;
    return this.http.get<PageResponse<Pedido>>(this.url, { params });
  }
  /** Contadores do painel (admin). */
  resumo() { return this.http.get<ResumoPedidos>(this.url + '/resumo'); }
  marcarEnviado(id: number) { return this.http.patch<Pedido>(`${this.url}/${id}/enviar`, {}); }
}
