import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, catchError, map, switchMap, tap } from 'rxjs';
import { Pedido, PedidoService, estaAtrasado, podeSerEnviado, rotuloStatus, encerrado } from '../pedidos/pedido.service';
import { getApiError } from '../shared/api-error';
import { Confirmacao } from '../shared/confirmacao';
import { PagamentoService, SituacaoPagamento } from '../pedidos/pagamento.service';

/** Detalhe de um pedido no admin (/admin/pedidos/:id): linha do tempo, itens, entrega, envio e impressão. */
@Component({
  standalone: true,
  imports: [CurrencyPipe, DatePipe, RouterLink, Confirmacao],
  template: `
    <a class="back-link no-print" routerLink="/admin/pedidos">← Pedidos</a>
    @if (loading()) { <div class="loading-state" aria-live="polite">Carregando o pedido...</div> }
    @else if (naoEncontrado()) { <div class="empty-state">Pedido não encontrado. <a routerLink="/admin/pedidos">Voltar para a lista</a></div> }
    @else if (pedido(); as p) {
      <section class="page-header">
        <div>
          <p class="eyebrow">PEDIDO</p>
          <h1>Pedido #{{ p.id }}</h1>
          <p class="page-description">Feito em {{ p.dataHora | date: 'dd/MM/yyyy HH:mm' }} ·
            <span class="badge" [class.sent]="p.status === 'ENVIADO'" [class.inactive]="fechado(p.status)">{{ rotulo(p.status) }}</span>
            @if (atrasado()) { <span class="badge late">Atrasado</span> }</p>
        </div>
        <div class="header-actions no-print">
          <button type="button" class="btn btn-secondary" (click)="imprimir()">Imprimir</button>
          @if (enviavel(p.status)) {
            <button type="button" class="btn btn-primary" [disabled]="enviando()" (click)="confirmando.set(true)">Marcar como enviado</button>
          }
          @if (p.status === 'PAGO') {
            <button type="button" class="btn btn-secondary" [disabled]="reembolsando()" (click)="confirmandoReembolso.set(true)">Reembolsar pedido</button>
          }
        </div>
      </section>
      @if (aviso()) { <div class="alert success" role="status">{{ aviso() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (situacao()?.pagamento?.reembolsadoEm; as reembolsadoEm) {
        <p class="muted">Reembolsado em {{ reembolsadoEm | date: 'dd/MM/yyyy HH:mm' }} por {{ situacao()?.pagamento?.reembolsadoPor }}.</p>
      }

      <div class="grid">
        <section class="painel" aria-labelledby="itens-titulo">
          <h2 id="itens-titulo">Itens</h2>
          <table class="itens">
            <thead><tr><th>Produto</th><th>SKU</th><th class="num">Qtd.</th><th class="num">Unitário</th><th class="num">Subtotal</th></tr></thead>
            <tbody>
              @for (item of p.itens; track $index) {
                <tr><td>{{ item.nomeProduto }}</td><td>{{ item.sku || '—' }}</td><td class="num">{{ item.quantidade }}</td>
                  <td class="num">{{ item.precoUnitario | currency: 'BRL' }}</td>
                  <td class="num">{{ item.quantidade * item.precoUnitario | currency: 'BRL' }}</td></tr>
              }
            </tbody>
          </table>
          <dl class="totais">
            <div><dt>Subtotal</dt><dd>{{ subtotal() | currency: 'BRL' }}</dd></div>
            @if (p.desconto) { <div><dt>Desconto{{ p.cupomCodigo ? ' (cupom ' + p.cupomCodigo + ')' : '' }}</dt><dd>−{{ p.desconto | currency: 'BRL' }}</dd></div> }
            <div><dt>Frete ({{ p.tipoEntrega === 'RAPIDA' ? 'rápida' : 'normal' }})</dt><dd>{{ p.frete | currency: 'BRL' }}</dd></div>
            <div class="total"><dt>Total</dt><dd>{{ p.total | currency: 'BRL' }}</dd></div>
          </dl>
          <small>Valores guardados no momento da compra. Pagamento fora da aplicação: nenhuma cobrança é processada.</small>
        </section>

        <div class="lateral">
          <section class="painel" aria-labelledby="tempo-titulo">
            <h2 id="tempo-titulo">Linha do tempo</h2>
            <ol class="tempo">
              <li class="feito"><strong>Pedido feito</strong><span>{{ p.dataHora | date: 'dd/MM/yyyy HH:mm' }}</span></li>
              @if (p.status === 'ENVIADO') {
                <li class="feito"><strong>Enviado</strong>
                  <span>{{ p.dataEnvio ? (p.dataEnvio | date: 'dd/MM/yyyy HH:mm') : 'Data não registrada (envio anterior ao registro da data)' }}</span></li>
              } @else if (!enviavel(p.status)) {
                <li><strong>{{ rotulo(p.status) }}</strong><span>{{ p.status === 'AGUARDANDO_PAGAMENTO' ? 'Ainda não pode ser enviado.' : 'Não será enviado.' }}</span></li>
              } @else {
                <li><strong>Aguardando envio</strong><span>Prazo até {{ p.prazoEntrega | date: 'dd/MM/yyyy' }}{{ atrasado() ? ' (vencido)' : '' }}</span></li>
              }
              <li><strong>Entrega prevista</strong><span>até {{ p.prazoEntrega | date: 'dd/MM/yyyy' }}</span></li>
            </ol>
          </section>

          <section class="painel" aria-labelledby="entrega-titulo">
            <h2 id="entrega-titulo">Cliente e entrega</h2>
            <address>
              <strong>{{ p.nomeCliente }}</strong><br />
              {{ p.logradouro }}, {{ p.numero }}{{ p.complemento ? ', ' + p.complemento : '' }}<br />
              {{ p.bairro }} · {{ p.municipio }}/{{ p.estado }}<br />
              CEP {{ cep(p.cep) }}
            </address>
            <p class="muted">Entrega {{ p.tipoEntrega === 'RAPIDA' ? 'rápida' : 'normal' }}. Endereço e nome como estavam na compra.</p>
          </section>
        </div>
      </div>

      <app-confirmacao [aberto]="confirmando()" [ocupado]="enviando()" titulo="Marcar como enviado"
        [mensagem]="'Confirmar o envio do pedido #' + p.id + ' de ' + p.nomeCliente + '? A data de envio será registrada e o pedido não volta para pendente.'"
        textoConfirmar="Marcar como enviado" (confirmar)="marcarEnviado()" (cancelar)="cancelar()" />
      <app-confirmacao [aberto]="confirmandoReembolso()" [ocupado]="reembolsando()" titulo="Reembolsar pedido"
        [mensagem]="'Confirmar o reembolso total do pedido #' + p.id + '? O estoque será devolvido e o pedido cancelado.'"
        textoConfirmar="Reembolsar" (confirmar)="reembolsar()" (cancelar)="cancelarReembolso()" />
    }`,
  styles: `
    :host { display: block; }
    .back-link { display: inline-block; margin-bottom: 14px; }
    .page-description { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
    .header-actions { display: flex; flex-wrap: wrap; gap: 10px; }
    .badge { padding: 5px 9px; border-radius: 20px; color: #75551a; background: #fff1d5; font-weight: 700; font-size: 12px; }
    .badge.sent { color: #315745; background: #deeee7; }
    .badge.inactive { color: #687181; background: #eef0f3; }
    .badge.late { color: #9b2447; background: #fde8ed; }
    .alert.success { background: #eef8f2; border-color: #b8dfc7; color: #1f5e3a; }
    .grid { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr); gap: 16px; align-items: start; }
    .lateral { display: grid; gap: 16px; }
    .painel { padding: 20px; background: #fff; border: 1px solid #e7e9ee; border-radius: 8px; }
    h2 { margin: 0 0 14px; font-size: 16px; color: #20242d; }
    table.itens { min-width: 0; width: 100%; }
    table.itens th, table.itens td { padding: 10px 8px; font-size: 13px; }
    .num { text-align: right; white-space: nowrap; }
    .totais { margin: 14px 0 10px; }
    .totais div { display: flex; justify-content: space-between; gap: 12px; padding: 4px 8px; color: #49515f; font-size: 14px; }
    .totais dd { margin: 0; white-space: nowrap; }
    .totais .total { margin-top: 6px; padding-top: 10px; border-top: 1px solid #edf0f3; color: #20242d; font-weight: 800; font-size: 16px; }
    small, .muted { color: #687181; font-size: 12px; }
    address { font-style: normal; line-height: 1.6; color: #424a56; }
    .tempo { list-style: none; margin: 0; padding: 0 0 0 18px; border-left: 2px solid #e7e9ee; }
    .tempo li { position: relative; display: grid; gap: 2px; padding: 0 0 14px 6px; font-size: 13px; color: #687181; }
    .tempo li::before { content: ''; position: absolute; left: -26px; top: 3px; width: 12px; height: 12px; border-radius: 50%; background: #fff; border: 2px solid #c9ced8; }
    .tempo li.feito::before { background: #e8336f; border-color: #e8336f; }
    .tempo strong { color: #20242d; }
    @media (max-width: 900px) { .grid { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 640px) {
      /* Itens em linhas: nome; "SKU · qtd. × unitário" e o subtotal a direita. */
      table.itens tbody tr { display: flex; flex-wrap: wrap; align-items: baseline; gap: 2px 6px; padding: 10px 0; border-bottom: 1px solid #eceef2; }
      table.itens tbody td:nth-child(n) { display: inline; padding: 0; border: 0; font-size: 13px; text-align: left; }
      table.itens tbody td:nth-child(1) { flex: 1 1 100%; color: #20242d; font-weight: 700; }
      table.itens tbody td:nth-child(2) { color: #687181; font-size: 12px; }
      table.itens tbody td:nth-child(2)::before { content: "SKU "; }
      table.itens tbody td:nth-child(2)::after { content: " ·"; }
      table.itens tbody td:nth-child(3)::after { content: " ×"; }
      table.itens tbody td:nth-child(5) { margin-left: auto; font-weight: 700; }
    }
    @media print { .painel { border: 0; padding: 0 0 12px; } .grid { grid-template-columns: 1fr; } }
  `,
})
export class AdminPedidoDetalhe {
  protected readonly rotulo = rotuloStatus;
  protected readonly enviavel = podeSerEnviado;
  protected readonly fechado = encerrado;
  private readonly service = inject(PedidoService);
  private readonly pagamentos = inject(PagamentoService);
  private readonly route = inject(ActivatedRoute);
  protected readonly pedido = signal<Pedido | null>(null);
  protected readonly loading = signal(true);
  protected readonly naoEncontrado = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');
  protected readonly confirmando = signal(false);
  protected readonly enviando = signal(false);
  protected readonly situacao = signal<SituacaoPagamento | null>(null);
  protected readonly confirmandoReembolso = signal(false);
  protected readonly reembolsando = signal(false);
  protected readonly subtotal = computed(() => (this.pedido()?.itens ?? []).reduce((s, i) => s + i.quantidade * i.precoUnitario, 0));
  protected readonly atrasado = computed(() => { const p = this.pedido(); return !!p && estaAtrasado(p); });

  constructor() {
    this.route.paramMap.pipe(
      map((params) => Number(params.get('id'))),
      tap(() => { this.loading.set(true); this.naoEncontrado.set(false); this.error.set(''); this.pedido.set(null); }),
      switchMap((id) => this.service.buscar(id).pipe(catchError((e: HttpErrorResponse) => {
        if (e.status === 404) this.naoEncontrado.set(true); else this.error.set(getApiError(e));
        this.loading.set(false);
        return EMPTY;
      }))),
      takeUntilDestroyed(),
    ).subscribe((p) => {
      this.pedido.set(p); this.loading.set(false);
      this.pagamentos.situacao(p.id).subscribe({ next: (s) => this.situacao.set(s), error: () => undefined });
    });
  }

  protected cep(valor: string): string { return /^\d{8}$/.test(valor) ? valor.slice(0, 5) + '-' + valor.slice(5) : valor; }
  protected imprimir(): void { window.print(); }
  protected cancelar(): void { if (!this.enviando()) this.confirmando.set(false); }
  protected cancelarReembolso(): void { if (!this.reembolsando()) this.confirmandoReembolso.set(false); }

  protected reembolsar(): void {
    const p = this.pedido();
    if (!p || this.reembolsando()) return;
    this.reembolsando.set(true); this.error.set(''); this.aviso.set('');
    this.pagamentos.reembolsar(p.id).subscribe({
      next: (s) => {
        this.situacao.set(s); this.aviso.set('Reembolso confirmado pelo gateway. O estoque foi devolvido e o pedido cancelado.');
        this.pedido.set({ ...p, status: 'CANCELADO' }); this.reembolsando.set(false); this.confirmandoReembolso.set(false);
      },
      error: (e) => {
        this.error.set(getApiError(e)); this.reembolsando.set(false); this.confirmandoReembolso.set(false);
        this.service.buscar(p.id).subscribe({ next: (atual) => this.pedido.set(atual), error: () => undefined });
        this.pagamentos.situacao(p.id).subscribe({ next: (s) => this.situacao.set(s), error: () => undefined });
      },
    });
  }

  protected marcarEnviado(): void {
    const p = this.pedido();
    if (!p || this.enviando()) return;
    this.enviando.set(true); this.error.set(''); this.aviso.set('');
    this.service.marcarEnviado(p.id).subscribe({
      next: (atualizado) => {
        this.pedido.set(atualizado); this.aviso.set('Pedido marcado como enviado.');
        this.enviando.set(false); this.confirmando.set(false);
      },
      error: (e) => {
        this.error.set(getApiError(e)); this.enviando.set(false); this.confirmando.set(false);
        // 409: outro admin já marcou; mostra o estado atual.
        this.service.buscar(p.id).subscribe({ next: (atual) => this.pedido.set(atual), error: () => undefined });
      },
    });
  }
}
