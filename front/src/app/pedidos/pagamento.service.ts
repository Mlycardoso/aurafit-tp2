import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../auth/auth.service';
import { StatusPedido } from './pedido.service';

export type FormaPagamento = 'PIX' | 'BOLETO' | 'CARTAO';
export type StatusPagamento = 'PROCESSANDO' | 'PENDENTE' | 'APROVADO' | 'RECUSADO' | 'EXPIRADO' | 'CANCELADO' | 'REEMBOLSADO';
export interface CartaoTeste { bandeira: string; nome: string; numero: string; cvv: string; validade: string; }
export interface TitularTeste { nome: string; resultado: string; }
/** GET /pagamentos/config: gateway ativo; publicKey so com o Mercado Pago; cartoes de teste so na demonstracao. */
export interface ConfigPagamento {
  gateway: 'SIMULADO' | 'MERCADO_PAGO'; demonstracao: boolean; publicKey: string | null; maxParcelas: number;
  reservaMinutos: number; boletoDias: number; cartoesTeste: CartaoTeste[]; titularesTeste: TitularTeste[];
}
export interface Pagamento {
  id: number; gateway: string; forma: FormaPagamento; status: StatusPagamento; valor: number; parcelas: number | null;
  bandeira: string | null; ultimos4: string | null; pixCopiaECola: string | null; pixQrBase64: string | null;
  boletoUrl: string | null; boletoLinha: string | null; expiraEm: string | null; motivo: string | null;
  criadoEm: string; aprovadoEm: string | null;
  reembolsadoEm: string | null; reembolsadoPor: string | null;
}
export interface SituacaoPagamento {
  pedidoId: number; statusPedido: StatusPedido; total: number; reservaExpiraEm: string | null;
  tentativasRestantes: number; demonstracao: boolean; pagamento: Pagamento | null;
}
/** Cartao ja tokenizado no navegador: so token, bandeira, 4 ultimos digitos e parcelas vao para a API. */
export interface CartaoPagamento { token: string; bandeira: string; ultimos4: string; parcelas: number; titular?: string; }
export interface PagarRequest { forma: FormaPagamento; cpf?: string; cartao?: CartaoPagamento; }

export const STATUS_PAGAMENTO: Readonly<Record<StatusPagamento, string>> = {
  PROCESSANDO: 'Processando', PENDENTE: 'Aguardando pagamento', APROVADO: 'Aprovado', RECUSADO: 'Recusado',
  EXPIRADO: 'Expirado', CANCELADO: 'Cancelado', REEMBOLSADO: 'Reembolsado',
};

@Injectable({ providedIn: 'root' })
export class PagamentoService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/pedidos`;
  config() { return this.http.get<ConfigPagamento>(`${API_BASE_URL}/pagamentos/config`); }
  situacao(pedidoId: number) { return this.http.get<SituacaoPagamento>(`${this.url}/${pedidoId}/pagamento`); }
  pagar(pedidoId: number, request: PagarRequest) { return this.http.post<SituacaoPagamento>(`${this.url}/${pedidoId}/pagamentos`, request); }
  verificar(pedidoId: number) { return this.http.post<SituacaoPagamento>(`${this.url}/${pedidoId}/pagamento/verificar`, {}); }
  cancelar(pedidoId: number) { return this.http.post<SituacaoPagamento>(`${this.url}/${pedidoId}/cancelar`, {}); }
  reembolsar(pedidoId: number) { return this.http.post<SituacaoPagamento>(`${this.url}/${pedidoId}/reembolsar`, {}); }
}
