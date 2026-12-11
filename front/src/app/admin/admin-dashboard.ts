import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { DashboardAdmin, DashboardService } from './dashboard.service';
import { rotuloStatus } from '../pedidos/pedido.service';

@Component({
  standalone: true,
  imports: [CurrencyPipe, DatePipe, RouterLink],
  template: `
    <header class="page-header"><div><p class="eyebrow">ADMINISTRAÇÃO</p><h1>Visão geral</h1><p class="descricao">Resumo de vendas, pedidos e pontos de atenção do catálogo.</p></div>
      <button class="primary atualizar" type="button" [disabled]="loading()" (click)="carregar()">Atualizar</button></header>
    @if (loading()) { <p class="estado" role="status">Carregando indicadores…</p> }
    @else if (error()) { <div class="erro" role="alert">{{ error() }} <button class="primary" type="button" (click)="carregar()">Tentar novamente</button></div> }
    @else if (dados(); as d) {
      <section class="metricas" aria-label="Indicadores de vendas e pedidos">
        <article><span>Vendas hoje</span><strong>{{ d.vendasHoje | currency:'BRL' }}</strong><small>{{ d.pedidosHoje }} pedidos</small></article>
        <article><span>Vendas no mês</span><strong>{{ d.vendasMes | currency:'BRL' }}</strong><small>{{ d.pedidosMes }} pedidos</small></article>
        <article><span>Ticket médio do mês</span><strong>{{ d.ticketMedioMes | currency:'BRL' }}</strong><small>Pedidos pagos ou enviados</small></article>
        <article><span>A enviar</span><strong>{{ d.aEnviar }}</strong><small>Pedidos pagos e pendentes antigos</small></article>
        <article><span>Aguardando pagamento</span><strong>{{ d.aguardandoPagamento }}</strong><small>Pedidos com reserva ativa</small></article>
        <article><span>Cancelados ou expirados</span><strong>{{ d.canceladosOuExpiradosMes }}</strong><small>No mês de criação</small></article>
      </section>
      <nav class="atalhos" aria-label="Atalhos de administração">
        <a class="primary" routerLink="/admin/produtos/novo">Novo produto</a>
        <a class="primary" routerLink="/admin/pedidos">Pedidos a enviar</a>
        <a class="primary" routerLink="/admin/cupons">Cupons</a>
        <a class="primary" routerLink="/admin/fretes">Fretes</a>
      </nav>
      <section class="painel recentes" aria-labelledby="recentes-titulo"><div class="painel-titulo"><h2 id="recentes-titulo">Últimos pedidos</h2><a routerLink="/admin/pedidos">Ver todos</a></div>
        @if (d.ultimosPedidos.length) {
          <ul>@for (pedido of d.ultimosPedidos; track pedido.id) {
            <li><a [routerLink]="['/admin/pedidos', pedido.id]"><strong>Pedido #{{ pedido.id }}</strong><span>{{ pedido.nomeCliente }} · {{ pedido.dataHora | date:'dd/MM/yyyy HH:mm' }}</span></a><span class="status">{{ rotulo(pedido.status) }}</span><strong>{{ pedido.total | currency:'BRL' }}</strong></li>
          }</ul>
        } @else { <p class="vazio">Ainda não há pedidos.</p> }
      </section>
      <div class="listas">
        <section class="painel" aria-labelledby="estoque-titulo"><h2 id="estoque-titulo">Estoque baixo (até 5)</h2>
          @if (d.estoqueBaixo.length) { <ul class="produtos">@for (p of d.estoqueBaixo; track p.id) { <li><a [routerLink]="['/admin/produtos/editar', p.id]">{{ p.nome }}</a><span>{{ p.estoque }} un.</span></li> }</ul> }
          @else { <p class="vazio">Nenhum produto ativo com estoque baixo.</p> }
        </section>
        <section class="painel" aria-labelledby="peso-titulo"><h2 id="peso-titulo">Produtos sem peso</h2>
          @if (d.semPeso.length) { <ul class="produtos">@for (p of d.semPeso; track p.id) { <li><a [routerLink]="['/admin/produtos/editar', p.id]">{{ p.nome }}</a><span>{{ p.sku || 'SKU não informado' }}</span></li> }</ul> }
          @else { <p class="vazio">Todos os produtos ativos têm peso cadastrado.</p> }
        </section>
      </div>
    }
  `,
  styles: `
    :host { display:block; }
    .page-header { display:flex; justify-content:space-between; align-items:flex-end; gap:16px; margin-bottom:22px; }
    h1 { margin:0; font:700 30px var(--fonte-titulo, Archivo,sans-serif); color:#20242d; }
    .eyebrow { margin:0 0 5px; color:#687181; font-size:12px; font-weight:700; letter-spacing:.08em; }
    .descricao { margin:7px 0 0; color:#596170; font-size:14px; }
    .metricas { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:14px; }
    .metricas article,.painel { min-width:0; padding:18px; border:1px solid #e5e8ed; border-radius:9px; background:#fff; }
    .metricas article { display:grid; gap:7px; }
    .metricas span,.metricas small { color:#626b79; font-size:13px; }
    .metricas strong { color:#20242d; font-size:24px; }
    .primary { min-height:44px; display:inline-flex; align-items:center; justify-content:center; padding:10px 15px; border:1px solid #20242d; border-radius:5px; color:#fff; background:#20242d; font:700 14px var(--fonte-texto,Inter,sans-serif); text-decoration:none; cursor:pointer; }
    .primary:hover { background:#343a46; } .primary:focus-visible,a:focus-visible { outline:3px solid #a22e51; outline-offset:3px; }
    .primary:disabled { opacity:.65; cursor:wait; }
    .atalhos { display:flex; flex-wrap:wrap; gap:10px; margin:18px 0; }
    .painel { margin-top:18px; }
    .painel-titulo { display:flex; justify-content:space-between; align-items:center; gap:12px; }
    h2 { margin:0 0 14px; color:#20242d; font-size:17px; }
    .painel-titulo h2 { margin:0; } .painel-titulo a { color:#29303a; font-size:14px; }
    ul { margin:14px 0 0; padding:0; list-style:none; }
    .recentes li { display:grid; grid-template-columns:minmax(0,1fr) auto auto; align-items:center; gap:16px; padding:12px 0; border-top:1px solid #edf0f3; }
    .recentes li a { display:grid; gap:3px; color:#252a33; text-decoration:none; }
    .recentes li a span,.status,.produtos li span { color:#687181; font-size:13px; }
    .status { white-space:nowrap; } .recentes li > strong { white-space:nowrap; }
    .listas { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:16px; }
    .produtos li { display:flex; justify-content:space-between; align-items:center; gap:12px; padding:10px 0; border-top:1px solid #edf0f3; }
    .produtos a { color:#252a33; }
    .vazio,.estado { color:#687181; font-size:14px; }
    .erro { display:flex; flex-wrap:wrap; align-items:center; gap:12px; padding:16px; border:1px solid #e7a7b8; border-radius:8px; color:#80213c; background:#fff3f6; }
    @media(max-width:850px) { .metricas { grid-template-columns:repeat(2,minmax(0,1fr)); } }
    @media(max-width:580px) { .page-header { align-items:flex-start; } .metricas,.listas { grid-template-columns:1fr; } .recentes li { grid-template-columns:1fr auto; gap:7px 12px; } .recentes li a { grid-column:1/-1; } .atalhos > * { flex:1 1 44%; text-align:center; } }
    @media(prefers-reduced-motion:reduce) { * { scroll-behavior:auto !important; } }
  `,
})
export class AdminDashboard {
  protected readonly rotulo = rotuloStatus;
  private readonly service = inject(DashboardService);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly dados = signal<DashboardAdmin | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');

  constructor() { this.carregar(); }
  protected carregar(): void {
    this.loading.set(true); this.error.set('');
    this.service.buscar().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (d) => { this.dados.set(d); this.loading.set(false); },
      error: () => { this.error.set('Não foi possível carregar a visão geral. Tente novamente.'); this.loading.set(false); },
    });
  }
}
