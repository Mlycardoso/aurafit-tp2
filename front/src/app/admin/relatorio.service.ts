import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../auth/auth.service';

export interface SerieRelatorio { dia: string; faturamento: number; }
export interface RankingRelatorio { nome: string; sku: string | null; quantidade: number; valor: number; }
export interface FormaRelatorio { forma: 'PIX' | 'CARTAO' | 'BOLETO'; quantidade: number; valor: number; }
export interface EntregaRelatorio { tipo: 'NORMAL' | 'RAPIDA'; quantidade: number; valorFrete: number; }
export interface CupomRelatorio { codigo: string; usos: number; desconto: number; }
export interface RelatorioVendas {
  de: string; ate: string; faturamento: number; pedidosPagos: number; ticketMedio: number; descontosCupons: number; freteCobrado: number;
  serieDiaria: SerieRelatorio[]; produtos: RankingRelatorio[]; marcas: RankingRelatorio[];
  formasPagamento: FormaRelatorio[]; tiposEntrega: EntregaRelatorio[]; cupons: CupomRelatorio[];
}

@Injectable({ providedIn: 'root' })
export class RelatorioService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_BASE_URL}/admin/relatorios/vendas`;
  consultar(de: string, ate: string) { return this.http.get<RelatorioVendas>(this.url, { params: { de, ate } }); }
  csv(de: string, ate: string) { return this.http.get(this.url + '/csv', { params: { de, ate }, observe: 'response', responseType: 'blob' }); }
  pdf(de: string, ate: string) { return this.http.get(this.url + '/pdf', { params: { de, ate }, observe: 'response', responseType: 'blob' }); }
}
