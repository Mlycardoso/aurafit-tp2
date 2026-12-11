import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { NutricaoVitrine } from './vitrine.service';

export interface RaioX { proteinaDoseG: number; proteinaPercentual: number; precoPorGramaProteina: number | null }

/**
 * Raio-X do whey, a partir da tabela nutricional do rotulo:
 * proteina por dose = proteinas da porcao; % proteina = proteinas / porcao;
 * preco por grama de proteina = preco / (peso liquido / porcao x proteinas da porcao).
 */
export function calcularRaioX(preco: number, pesoGramas: number | null | undefined, n: NutricaoVitrine | null | undefined): RaioX | null {
  if (!n || !(n.porcaoG > 0) || n.proteinasG == null || n.proteinasG < 0) return null;
  const proteinaPote = pesoGramas && pesoGramas > 0 ? (pesoGramas / n.porcaoG) * n.proteinasG : 0;
  return {
    proteinaDoseG: n.proteinasG,
    proteinaPercentual: (n.proteinasG / n.porcaoG) * 100,
    precoPorGramaProteina: proteinaPote > 0 ? preco / proteinaPote : null,
  };
}

@Component({
  selector: 'app-raio-x',
  standalone: true,
  imports: [CurrencyPipe, DecimalPipe],
  template: `
    @if (raio(); as r) {
      <section class="raio-x" aria-labelledby="raio-x-titulo">
        <h2 id="raio-x-titulo">Raio-X do whey</h2>
        <div class="metricas">
          <div class="metrica"><strong>{{ r.proteinaDoseG | number: '1.0-1' }} g</strong><span>Proteína por dose de {{ nutricao()!.porcaoG | number: '1.0-1' }} g</span></div>
          <div class="metrica"><strong>{{ r.proteinaPercentual | number: '1.0-0' }}%</strong><span>Proteína em peso</span></div>
          @if (r.precoPorGramaProteina !== null) {
            <div class="metrica destaque"><strong>{{ r.precoPorGramaProteina | currency: 'BRL' : 'symbol' : '1.2-2' }}</strong><span>Preço por grama de proteína</span></div>
          }
        </div>
        <small>Calculado pela tabela nutricional do rótulo e pelo preço atual.</small>
      </section>
    }`,
  styles: [`
    .raio-x { margin: 20px 0; padding: 20px; background: var(--menta, #deeee7); border: 1px solid var(--menta-forte, #a8cdbb); border-radius: var(--raio-2, 14px); animation: aurafit-surgir var(--motion-lento, 320ms) var(--ease, ease) both; }
    h2 { margin: 0 0 12px; font-size: 20px; letter-spacing: -.03em; }
    .metricas { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
    .metrica { background: #fff; border-radius: var(--raio-1, 6px); padding: 12px; display: grid; gap: 2px; }
    .metrica strong { font-size: 26px; line-height: 1.1; font-variant-numeric: tabular-nums; letter-spacing: -.03em; }
    .metrica span { font-size: 12px; color: var(--suave, #52615a); }
    .destaque strong { color: var(--primaria, #bc2457); }
    small { display: block; margin-top: 10px; color: var(--suave, #52615a); font-size: 11px; }
    @media (max-width: 560px) { .metricas { grid-template-columns: 1fr; } .metrica { grid-template-columns: auto 1fr; align-items: baseline; gap: 10px; } }
  `],
})
export class RaioXProduto {
  readonly preco = input.required<number>();
  readonly pesoGramas = input<number | null | undefined>(null);
  readonly nutricao = input<NutricaoVitrine | null | undefined>(null);
  readonly raio = computed(() => calcularRaioX(this.preco(), this.pesoGramas(), this.nutricao()));
}
