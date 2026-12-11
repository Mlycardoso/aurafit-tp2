import { Component, computed, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { NutricaoVitrine } from './vitrine.service';

/** Tabela nutricional da página do produto. Os valores e cálculos vêm prontos da vitrine. */
@Component({
  selector: 'app-tabela-nutricional',
  imports: [DecimalPipe],
  template: `
    @let n = nutricao();
    <div class="nutrition">
      <ul class="highlights" aria-label="Resumo por dose">
        <li><strong>{{ n.proteinaPorDoseG | number: '1.0-1' }} g</strong> de proteína por dose</li>
        <li><strong>{{ n.percentualProteina }}%</strong> de proteína na porção</li>
        @if (n.dosesPorEmbalagem) {
          <li><strong>{{ n.dosesPorEmbalagem }}</strong> doses por embalagem (aprox.)</li>
        }
      </ul>
      <table class="nt">
        <caption>Porção de {{ n.porcaoG | number: '1.0-2' }} g{{ n.medidaCaseira ? ' (' + n.medidaCaseira + ')' : '' }}</caption>
        <thead><tr><th scope="col">Nutriente</th><th scope="col">Por porção</th></tr></thead>
        <tbody>
          @for (l of linhas(); track l.rotulo) {
            <tr [class.sub]="l.sub"><th scope="row">{{ l.rotulo }}</th><td>{{ l.valor | number: '1.0-2' }} {{ l.unidade }}</td></tr>
          }
        </tbody>
      </table>
      <p class="note">
        Informações cadastradas a partir do rótulo; podem variar entre lotes. Confira sempre a embalagem.
        @if (n.fonte === 'OPEN_FOOD_FACTS') {
          Dados do <a href="https://world.openfoodfacts.org" target="_blank" rel="noopener noreferrer">Open Food Facts</a>,
          sob a licença <a href="https://opendatacommons.org/licenses/odbl/1-0/" target="_blank" rel="noopener noreferrer">ODbL</a>.
        }
      </p>
    </div>
  `,
  styles: `
    .highlights { display: flex; flex-wrap: wrap; gap: 8px; list-style: none; margin: 0 0 14px; padding: 0; }
    .highlights li { background: #deeee7; border-radius: 6px; color: #315745; font-size: 13px; padding: 6px 10px; }
    /* Classe .nt: anula as regras globais de tabela do admin (inclusive o layout em cartões no celular). */
    .nt { border-collapse: collapse; display: table; font-size: 14px; min-width: 0; width: 100%; }
    .nt caption { caption-side: top; color: #20242d; font-weight: 700; padding-bottom: 8px; text-align: left; }
    .nt thead { display: table-header-group; }
    .nt tbody { display: table-row-group; }
    .nt tr { display: table-row; padding: 0; }
    .nt tbody tr:hover { background: none; }
    .nt th, .nt td { background: none; border-bottom: 1px solid #e6ebe7; color: #20242d; display: table-cell;
      font-size: 14px; letter-spacing: normal; overflow-wrap: normal; padding: 7px 4px; text-align: left; text-transform: none; }
    .nt thead th { color: #5b6472; font-size: 12px; font-weight: 700; }
    .nt td, .nt thead th:last-child { text-align: right; white-space: nowrap; }
    .nt tbody th { font-weight: 600; }
    .nt tr.sub th { color: #4a5361; font-weight: 400; padding-left: 18px; }
    .note { color: #5b6472; font-size: 12px; margin: 10px 0 0; }
  `,
})
export class TabelaNutricional {
  readonly nutricao = input.required<NutricaoVitrine>();

  /** Linhas na ordem do rótulo; nutrientes opcionais sem valor não aparecem. */
  protected readonly linhas = computed(() => {
    const n = this.nutricao();
    const todas: { rotulo: string; valor: number | null | undefined; unidade: string; sub?: boolean }[] = [
      { rotulo: 'Valor energético', valor: n.valorEnergeticoKcal, unidade: 'kcal' },
      { rotulo: 'Carboidratos', valor: n.carboidratosG, unidade: 'g' },
      { rotulo: 'Açúcares totais', valor: n.acucaresTotaisG, unidade: 'g', sub: true },
      { rotulo: 'Açúcares adicionados', valor: n.acucaresAdicionadosG, unidade: 'g', sub: true },
      { rotulo: 'Proteínas', valor: n.proteinasG, unidade: 'g' },
      { rotulo: 'Gorduras totais', valor: n.gordurasTotaisG, unidade: 'g' },
      { rotulo: 'Gorduras saturadas', valor: n.gordurasSaturadasG, unidade: 'g', sub: true },
      { rotulo: 'Gorduras trans', valor: n.gordurasTransG, unidade: 'g', sub: true },
      { rotulo: 'Fibra alimentar', valor: n.fibraAlimentarG, unidade: 'g' },
      { rotulo: 'Sódio', valor: n.sodioMg, unidade: 'mg' },
    ];
    return todas.filter((l) => l.valor !== null && l.valor !== undefined);
  });
}
