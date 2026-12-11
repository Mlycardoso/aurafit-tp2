import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, DestroyRef, ElementRef, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Chart, registerables } from 'chart.js';
import { getApiError } from '../shared/api-error';
import { RelatorioService, RelatorioVendas } from './relatorio.service';

Chart.register(...registerables);
const CORES = ['#20242d', '#b8224f', '#55806a', '#d38a24', '#637da1', '#9b6aa1', '#508a91', '#c95d3d'];

@Component({
  standalone: true,
  imports: [CurrencyPipe, DatePipe, FormsModule],
  template: `
    <header class="cabecalho"><div><p class="eyebrow">ADMINISTRAÇÃO</p><h1>Relatórios</h1><p class="descricao">Vendas pagas e enviadas no período selecionado.</p></div>
      @if (relatorio()) { <div class="exportar"><button class="primary" type="button" [disabled]="baixando()" (click)="baixar('csv')">Baixar CSV</button><button class="primary" type="button" [disabled]="baixando()" (click)="baixar('pdf')">Baixar PDF</button></div> }
    </header>
    <section class="filtros" aria-label="Filtro do período">
      <div class="atalhos"><button type="button" (click)="atalho(7)">7 dias</button><button type="button" (click)="atalho(30)">30 dias</button><button type="button" (click)="mesAtual()">Mês atual</button></div>
      <form (ngSubmit)="buscar()"><label>De <input type="date" name="de" [(ngModel)]="de" required /></label><label>Até <input type="date" name="ate" [(ngModel)]="ate" required /></label>
        <button class="primary" type="submit" [disabled]="loading() || !de || !ate">Aplicar período</button></form>
    </section>
    @if (error()) { <div class="erro" role="alert">{{ error() }}</div> }
    @if (loading()) { <p class="estado" role="status">Carregando relatório…</p> }
    @if (relatorio(); as r) {
      <section class="metricas" aria-label="Totais do período">
        <article><span>Faturamento</span><strong>{{ r.faturamento | currency:'BRL' }}</strong></article>
        <article><span>Pedidos pagos</span><strong>{{ r.pedidosPagos }}</strong></article>
        <article><span>Ticket médio</span><strong>{{ r.ticketMedio | currency:'BRL' }}</strong></article>
        <article><span>Descontos de cupom</span><strong>{{ r.descontosCupons | currency:'BRL' }}</strong></article>
        <article><span>Frete cobrado</span><strong>{{ r.freteCobrado | currency:'BRL' }}</strong></article>
      </section>
      @if (!r.pedidosPagos) { <p class="vazio" role="status">Nenhuma venda paga ou enviada neste período.</p> }
      <div class="graficos">
        <section class="painel"><h2>Faturamento diário</h2><div class="canvas"><canvas #vendasCanvas role="img" aria-label="Gráfico de linha do faturamento diário"></canvas></div></section>
        <section class="painel"><h2>Vendas por produto</h2><div class="canvas"><canvas #produtosCanvas role="img" aria-label="Gráfico de barras das vendas por produto"></canvas></div></section>
        <section class="painel"><h2>Vendas por marca</h2><div class="canvas"><canvas #marcasCanvas role="img" aria-label="Gráfico de barras das vendas por marca"></canvas></div></section>
        <section class="painel"><h2>Formas de pagamento</h2><div class="canvas"><canvas #pagamentosCanvas role="img" aria-label="Gráfico de rosca das formas de pagamento"></canvas></div>
          <ul class="legenda" aria-label="Legenda das formas de pagamento">@for (f of r.formasPagamento; track f.forma; let i = $index) { <li><span class="ponto" [style.backgroundColor]="cor(i)"></span>{{ nomeForma(f.forma) }}: {{ f.valor | currency:'BRL' }}</li> }</ul>
        </section>
      </div>
      <section class="painel tabela-alternativa" aria-labelledby="alternativa-titulo"><h2 id="alternativa-titulo">Dados dos gráficos em tabela</h2>
        <div class="rolagem"><table><caption>Faturamento diário no período</caption><thead><tr><th>Dia</th><th>Faturamento</th></tr></thead><tbody>
          @for (d of r.serieDiaria; track d.dia) { <tr><td>{{ d.dia | date:'dd/MM/yyyy':'UTC' }}</td><td>{{ d.faturamento | currency:'BRL' }}</td></tr> }
        </tbody></table></div>
        <div class="tabelas-ranking"><div class="rolagem"><table><caption>Produtos vendidos</caption><thead><tr><th>Produto</th><th>Unidades</th><th>Valor</th></tr></thead><tbody>
          @for (p of r.produtos; track p.nome + p.sku) { <tr><td>{{ p.nome }}</td><td>{{ p.quantidade }}</td><td>{{ p.valor | currency:'BRL' }}</td></tr> }
        </tbody></table></div><div class="rolagem"><table><caption>Marcas vendidas</caption><thead><tr><th>Marca</th><th>Unidades</th><th>Valor</th></tr></thead><tbody>
          @for (m of r.marcas; track m.nome) { <tr><td>{{ m.nome }}</td><td>{{ m.quantidade }}</td><td>{{ m.valor | currency:'BRL' }}</td></tr> }
        </tbody></table></div><div class="rolagem"><table><caption>Formas de pagamento</caption><thead><tr><th>Forma</th><th>Pedidos</th><th>Valor</th></tr></thead><tbody>
          @for (f of r.formasPagamento; track f.forma) { <tr><td>{{ nomeForma(f.forma) }}</td><td>{{ f.quantidade }}</td><td>{{ f.valor | currency:'BRL' }}</td></tr> }
        </tbody></table></div><div class="rolagem"><table><caption>Tipos de entrega</caption><thead><tr><th>Tipo</th><th>Pedidos</th><th>Frete</th></tr></thead><tbody>
          @for (e of r.tiposEntrega; track e.tipo) { <tr><td>{{ e.tipo === 'RAPIDA' ? 'Rápida' : 'Normal' }}</td><td>{{ e.quantidade }}</td><td>{{ e.valorFrete | currency:'BRL' }}</td></tr> }
        </tbody></table></div><div class="rolagem"><table><caption>Cupons usados</caption><thead><tr><th>Cupom</th><th>Usos</th><th>Desconto</th></tr></thead><tbody>
          @for (c of r.cupons; track c.codigo) { <tr><td>{{ c.codigo }}</td><td>{{ c.usos }}</td><td>{{ c.desconto | currency:'BRL' }}</td></tr> }
        </tbody></table></div></div>
      </section>
      <p class="nota">O período usa o fuso de São Paulo. PENDENTE legado não conta como venda. O ranking de marcas usa o vínculo atual do produto, pois os pedidos não guardam snapshot da marca.</p>
    }
  `,
  styleUrl: './admin-relatorios.scss',
})
export class AdminRelatorios {
  @ViewChild('vendasCanvas') private vendasCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('produtosCanvas') private produtosCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('marcasCanvas') private marcasCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('pagamentosCanvas') private pagamentosCanvas?: ElementRef<HTMLCanvasElement>;
  private readonly service = inject(RelatorioService);
  private readonly destroyRef = inject(DestroyRef);
  private charts: Chart[] = [];
  protected de = '';
  protected ate = '';
  protected readonly loading = signal(false);
  protected readonly baixando = signal(false);
  protected readonly error = signal('');
  protected readonly relatorio = signal<RelatorioVendas | null>(null);

  constructor() {
    const hoje = hojeLoja(); this.ate = hoje; this.de = deslocar(hoje, -29);
    this.destroyRef.onDestroy(() => this.destruirGraficos());
    this.buscar();
  }
  protected atalho(dias: number): void { this.ate = hojeLoja(); this.de = deslocar(this.ate, -(dias - 1)); this.buscar(); }
  protected mesAtual(): void { this.ate = hojeLoja(); this.de = this.ate.slice(0, 7) + '-01'; this.buscar(); }
  protected buscar(): void {
    if (!this.de || !this.ate) return;
    if (this.de > this.ate) { this.error.set('A data inicial deve ser igual ou anterior à data final.'); return; }
    this.loading.set(true); this.error.set(''); this.destruirGraficos();
    this.service.consultar(this.de, this.ate).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => { this.relatorio.set(r); this.loading.set(false); setTimeout(() => this.criarGraficos(r), 0); },
      error: (e) => { this.error.set(getApiError(e)); this.loading.set(false); },
    });
  }
  protected nomeForma(forma: string): string { return forma === 'CARTAO' ? 'Cartão' : forma === 'PIX' ? 'Pix' : 'Boleto'; }
  protected cor(indice: number): string { return CORES[indice % CORES.length]; }
  protected baixar(tipo: 'csv' | 'pdf'): void {
    if (this.baixando()) return;
    this.baixando.set(true); this.error.set('');
    const req = tipo === 'csv' ? this.service.csv(this.de, this.ate) : this.service.pdf(this.de, this.ate);
    req.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (resposta) => {
        const blob = resposta.body;
        if (blob) {
          const url = URL.createObjectURL(blob); const link = document.createElement('a');
          link.href = url; link.download = `aurafit-vendas-${this.de}-a-${this.ate}.${tipo}`; link.click();
          setTimeout(() => URL.revokeObjectURL(url), 1000);
        }
        this.baixando.set(false);
      },
      error: (e) => { this.error.set(getApiError(e)); this.baixando.set(false); },
    });
  }
  private criarGraficos(r: RelatorioVendas): void {
    this.destruirGraficos();
    const line = this.contexto(this.vendasCanvas); const produto = this.contexto(this.produtosCanvas);
    const marca = this.contexto(this.marcasCanvas); const pagamento = this.contexto(this.pagamentosCanvas);
    if (line) this.charts.push(new Chart(line, { type: 'line', data: { labels: r.serieDiaria.map(x => x.dia), datasets: [{ label: 'Faturamento (R$)', data: r.serieDiaria.map(x => x.faturamento), borderColor: CORES[1], backgroundColor: '#b8224f22', fill: true, tension: 0.25 }] }, options: opcoes() }));
    if (produto) this.charts.push(new Chart(produto, { type: 'bar', data: { labels: r.produtos.slice(0, 10).map(x => x.nome), datasets: [{ label: 'Valor vendido (R$)', data: r.produtos.slice(0, 10).map(x => x.valor), backgroundColor: CORES[0] }] }, options: opcoes() }));
    if (marca) this.charts.push(new Chart(marca, { type: 'bar', data: { labels: r.marcas.map(x => x.nome), datasets: [{ label: 'Valor vendido (R$)', data: r.marcas.map(x => x.valor), backgroundColor: CORES[2] }] }, options: opcoes() }));
    if (pagamento) this.charts.push(new Chart(pagamento, { type: 'doughnut', data: { labels: r.formasPagamento.map(x => this.nomeForma(x.forma)), datasets: [{ data: r.formasPagamento.map(x => x.valor), backgroundColor: CORES.slice(0, 3) }] }, options: { ...opcoes(), plugins: { ...opcoes().plugins, legend: { display: true, position: 'bottom' } } } }));
  }
  private contexto(ref?: ElementRef<HTMLCanvasElement>): CanvasRenderingContext2D | null { return ref?.nativeElement.getContext('2d') ?? null; }
  private destruirGraficos(): void { this.charts.forEach(c => c.destroy()); this.charts = []; }
}

function hojeLoja(): string { return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date()); }
function deslocar(iso: string, dias: number): string { const [y, m, d] = iso.split('-').map(Number); return new Date(Date.UTC(y, m - 1, d + dias)).toISOString().slice(0, 10); }
function opcoes() { return { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: true, position: 'bottom' as const } }, scales: { y: { beginAtZero: true } } }; }
