import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { PageResponse } from '../shared/page-response.model';
import { API_BASE_URL } from '../auth/auth.service';

/** Fase 2.6: o pedido nasce AGUARDANDO_PAGAMENTO; PENDENTE fica so para pedidos anteriores ao pagamento. */
export type StatusPedido = 'PENDENTE' | 'AGUARDANDO_PAGAMENTO' | 'PAGO' | 'RECUSADO' | 'EXPIRADO' | 'CANCELADO' | 'ENVIADO';
export const STATUS_PEDIDO: Readonly<Record<StatusPedido, string>> = {
  PENDENTE: 'Pendente', AGUARDANDO_PAGAMENTO: 'Aguardando pagamento', PAGO: 'Pago', RECUSADO: 'Pagamento recusado',
  EXPIRADO: 'Expirado', CANCELADO: 'Cancelado', ENVIADO: 'Enviado',
};
export const STATUS_PEDIDO_LISTA = Object.keys(STATUS_PEDIDO) as StatusPedido[];
export function rotuloStatus(status: StatusPedido): string { return STATUS_PEDIDO[status] ?? status; }
/** Mesma regra da API (StatusPedido.A_ENVIAR): pagos e pendentes antigos. */
export function podeSerEnviado(status: StatusPedido): boolean { return status === 'PAGO' || status === 'PENDENTE'; }
/** Pedido encerrado sem envio (recusado, expirado ou cancelado). */
export function encerrado(status: StatusPedido): boolean { return status === 'RECUSADO' || status === 'EXPIRADO' || status === 'CANCELADO'; }
export type TipoEntrega = 'NORMAL' | 'RAPIDA';
export interface OpcaoEntrega { tipo: TipoEntrega; nome: string; frete: number; diasUteis: number; prazoEstimado: string; }
export interface PedidoItem { produtoId: number | null; nomeProduto: string; sku: string | null; quantidade: number; precoUnitario: number; }
export interface Pedido {
  id: number; dataHora: string; status: StatusPedido;
  /** Quando foi marcado como enviado; null nos pendentes e nos enviados antes do registro da data. */
  dataEnvio?: string | null; tipoEntrega: TipoEntrega; frete: number; prazoEntrega: string;
  nomeCliente: string; cep: string; logradouro: string; numero: string; complemento?: string; bairro: string;
  municipio: string; estado: string; total: number; itens: PedidoItem[];
  /** Fase 2.6: soma dos itens, desconto do cupom (so sobre os produtos) e prazo da reserva do estoque. */
  subtotal?: number; desconto?: number; cupomCodigo?: string | null; reservaExpiraEm?: string | null;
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

/** A enviar (pago ou pendente antigo) com prazo anterior a hoje (mesma regra do filtro "atrasados" da API). */
export function estaAtrasado(pedido: Pick<Pedido, 'status' | 'prazoEntrega'>, hoje = hojeNaLoja()): boolean {
  return podeSerEnviado(pedido.status) && pedido.prazoEntrega < hoje;
}

@Injectable({ providedIn: 'root' })
export class PedidoService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/pedidos`;
  criar(tipoEntrega: TipoEntrega, itens: { produtoId: number; quantidade: number }[], cupom?: string) {
    return this.http.post<Pedido>(this.url, cupom ? { tipoEntrega, itens, cupom } : { tipoEntrega, itens });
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
