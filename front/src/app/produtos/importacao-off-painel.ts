import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { avisosNutricao } from './nutricao';
import {
  AplicacaoOff, ImportacaoOff, ValoresAtuais, compararComAtual, erroImportacao, montarAplicacao, porcaoValida, precisaDePorcao,
} from './importacao-off';
import { ProdutoService } from './produto.service';

/**
 * Pré-visualização do Open Food Facts no formulário do produto: compara os valores atuais com os importados,
 * mostra avisos e só altera o formulário em "Aplicar ao formulário". Nada é gravado até o admin salvar o produto.
 */
@Component({
  selector: 'app-importacao-off-painel',
  imports: [DatePipe],
  template: `
    <section class="off-painel" aria-labelledby="off-titulo" aria-live="polite">
      <header>
        <h3 id="off-titulo">Open Food Facts · GTIN {{ gtin() }}</h3>
        <button type="button" class="icon-button" (click)="descartar.emit()" aria-label="Fechar a pré-visualização">×</button>
      </header>

      @if (carregando()) {
        <p class="estado">Consultando o Open Food Facts...</p>
      } @else if (erro()) {
        <div class="alert error" role="alert">{{ erro() }}</div>
        <div class="acoes"><button type="button" class="btn btn-secondary" (click)="descartar.emit()">Fechar</button></div>
      } @else if (resultado(); as r) {
        <p class="produto-off">
          <strong>{{ r.nomeProduto || 'Produto sem nome no Open Food Facts' }}</strong>{{ r.marca ? ' · ' + r.marca : '' }}<br />
          <small>Confira se é o mesmo produto do rótulo antes de aplicar.</small>
        </p>

        @if (precisaPorcao()) {
          <div class="porcao-off">
            <label for="off-porcao">Porção do rótulo (g)</label>
            <input id="off-porcao" type="number" min="0.01" max="500" step="0.01" placeholder="Ex.: 30" [value]="porcao()"
              (input)="porcao.set($any($event.target).value)" aria-describedby="off-porcao-ajuda" />
            <small id="off-porcao-ajuda">O Open Food Facts só tem os valores por 100 g. Informe a porção para calcular a tabela por porção.</small>
            @if (porcao() !== '' && !porcaoOk()) { <small class="field-error">Informe a porção em gramas, maior que zero e até 500, com até duas casas.</small> }
          </div>
        }

        @if (avisos().length) {
          <div class="alert warning" role="status"><div><strong>Revise antes de aplicar:</strong>
            <ul>@for (a of avisos(); track a) { <li>{{ a }}</li> }</ul></div></div>
        }
        @if (r.alergenosNaoMapeados.length) {
          <div class="alert fora-lista" role="status"><div><strong>Alergênicos fora da lista da loja</strong> (não são aplicados; avalie pelo rótulo):
            <ul class="tags">@for (t of r.alergenosNaoMapeados; track t) { <li><code>{{ t }}</code></li> }</ul></div></div>
        }

        <div class="tabela-wrap">
          <table class="comparacao">
            <caption class="sr-only">Valores atuais do formulário e valores importados</caption>
            <thead><tr><th scope="col">Campo</th><th scope="col">Atual</th><th scope="col">Importado</th></tr></thead>
            <tbody>
              @for (l of linhas(); track l.campo) {
                <tr [class.muda]="l.muda"><th scope="row">{{ l.campo }}</th><td>{{ l.atual }}</td>
                  <td>{{ l.importado }}@if (l.muda) { <span class="sr-only"> (muda)</span> }</td></tr>
              }
            </tbody>
          </table>
        </div>
        <p class="legenda"><span class="marca-muda"></span> Linhas destacadas mudam ao aplicar. Selos só são marcados como "Sim"; os demais campos sem dados mantêm o valor atual.</p>

        <p class="atribuicao">{{ r.atribuicao }} Consulta em {{ r.importadoEm | date: 'dd/MM/yyyy HH:mm' }} ·
          <a [href]="'https://world.openfoodfacts.org/product/' + r.gtin" target="_blank" rel="noopener noreferrer">ver no Open Food Facts</a></p>

        <div class="acoes">
          <button type="button" class="btn btn-secondary" (click)="descartar.emit()">Descartar</button>
          <button type="button" class="btn btn-primary" [disabled]="precisaPorcao() && !porcaoOk() && !temOutrosDados()" (click)="aplicarAoFormulario()">Aplicar ao formulário</button>
        </div>
        @if (precisaPorcao() && !porcaoOk() && temOutrosDados()) {
          <small class="nota">Sem a porção, só ingredientes, selos e alergênicos são aplicados.</small>
        }
      }
    </section>`,
  styles: `
    :host { display: block; }
    .off-painel { grid-column: 1 / -1; border: 1px solid #cfe6db; background: #f7fcf9; border-radius: 8px; padding: 16px; }
    header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
    h3 { margin: 0; font-size: 15px; color: #20242d; }
    .icon-button { font-size: 20px; line-height: 1; }
    .estado, .produto-off { margin: 12px 0; color: #424a56; }
    .produto-off small, .legenda, .atribuicao, .nota { color: #5b6472; font-size: 12px; }
    .porcao-off { display: grid; gap: 6px; max-width: 360px; margin: 0 0 12px; }
    .porcao-off label { font-weight: 700; font-size: 13px; color: #303744; }
    .porcao-off input { height: 42px; border: 1px solid #d9dde4; border-radius: 6px; padding: 0 12px; font: inherit; }
    .alert { margin: 12px 0; }
    .alert ul { margin: 6px 0 0; padding-left: 18px; }
    .alert.warning { background: #fff8e8; border-color: #f0d9a6; color: #75551a; }
    .alert.fora-lista { background: #fff3f5; border-color: #f2bdc9; color: #9b2447; }
    .tags { display: flex; flex-wrap: wrap; gap: 6px; list-style: none; padding: 0 !important; }
    .tags code { background: #fff; border: 1px solid #f2bdc9; border-radius: 4px; padding: 2px 6px; }
    .tabela-wrap { overflow-x: auto; background: #fff; border: 1px solid #e2e5ea; border-radius: 6px; }
    /* Reset da tabela global do admin (layout em cartao no celular). */
    table.comparacao { display: table; width: 100%; min-width: 0; border-collapse: collapse; }
    table.comparacao thead { display: table-header-group; }
    table.comparacao tbody { display: table-row-group; }
    table.comparacao tr, table.comparacao tbody tr { display: table-row; padding: 0; }
    table.comparacao th, table.comparacao td, table.comparacao tbody td:nth-child(n) {
      display: table-cell; padding: 7px 10px; border-bottom: 1px solid #eceef2; font-size: 13px; text-align: left; vertical-align: top; }
    table.comparacao thead th { background: #fafbfc; color: #667080; font-size: 12px; text-transform: uppercase; }
    table.comparacao tbody th { color: #303744; font-weight: 700; background: none; text-transform: none; font-size: 13px;
      white-space: nowrap; overflow-wrap: normal; width: 1%; }
    table.comparacao td { overflow-wrap: break-word; width: 45%; }
    table.comparacao tr.muda td:last-child { background: #e6f5ec; color: #14532d; font-weight: 700; }
    .marca-muda { display: inline-block; width: 12px; height: 12px; background: #e6f5ec; border: 1px solid #b8dfc7; vertical-align: -2px; }
    .acoes { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 10px; margin-top: 12px; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
    @media (max-width: 640px) { .acoes .btn { flex: 1 1 100%; } table.comparacao tbody th { white-space: normal; width: 30%; } }
  `,
})
export class ImportacaoOffPainel implements OnInit {
  private readonly service = inject(ProdutoService);
  readonly gtin = input.required<string>();
  readonly atual = input.required<ValoresAtuais>();
  readonly aplicar = output<AplicacaoOff>();
  readonly descartar = output<void>();

  protected readonly carregando = signal(true);
  protected readonly erro = signal('');
  protected readonly resultado = signal<ImportacaoOff | null>(null);
  protected readonly porcao = signal<string>('');
  protected readonly porcaoOk = computed(() => porcaoValida(this.porcao()) !== null);
  protected readonly precisaPorcao = computed(() => { const r = this.resultado(); return !!r && precisaDePorcao(r); });
  protected readonly aplicacao = computed(() => { const r = this.resultado(); return r ? montarAplicacao(r, this.porcao()) : null; });
  protected readonly linhas = computed(() => { const a = this.aplicacao(); return a ? compararComAtual(this.atual(), a) : []; });
  /** Avisos da API e, para a tabela calculada pela porção informada, as mesmas regras de sanidade do formulário. */
  protected readonly avisos = computed(() => {
    const r = this.resultado();
    if (!r) return [];
    const calculada = this.precisaPorcao() ? this.aplicacao()?.nutricao : null;
    const extras = calculada ? ['Tabela calculada a partir dos valores por 100 g com a porção informada.', ...avisosNutricao(calculada)] : [];
    return [...r.avisos, ...extras];
  });
  protected readonly temOutrosDados = computed(() => {
    const a = this.aplicacao();
    return !!a && (a.ingredientes !== null || a.alergenos !== null || !!a.zeroLactose || !!a.vegano || !!a.semAcucar);
  });

  ngOnInit(): void {
    this.service.importarOpenFoodFacts(this.gtin()).subscribe({
      next: (r) => { this.resultado.set(r); this.carregando.set(false); },
      error: (e) => { this.erro.set(erroImportacao(e)); this.carregando.set(false); },
    });
  }

  protected aplicarAoFormulario(): void {
    const a = this.aplicacao();
    if (a) this.aplicar.emit(a);
  }
}
