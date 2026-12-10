import { TestBed } from '@angular/core/testing';
import { TabelaNutricional } from './tabela-nutricional';
import { NutricaoVitrine } from './vitrine.service';

const base: NutricaoVitrine = {
  porcaoG: 30, medidaCaseira: '1 dosador', valorEnergeticoKcal: 120, carboidratosG: 3, proteinasG: 24,
  gordurasTotaisG: 1.5, sodioMg: 50, fonte: 'MANUAL', proteinaPorDoseG: 24, percentualProteina: 80, dosesPorEmbalagem: 30,
};

function render(n: NutricaoVitrine): HTMLElement {
  const fixture = TestBed.createComponent(TabelaNutricional);
  fixture.componentRef.setInput('nutricao', n);
  fixture.detectChanges();
  return fixture.nativeElement;
}

describe('TabelaNutricional', () => {
  it('mostra porção, cálculos e só os nutrientes informados', () => {
    const el = render(base);
    expect(el.querySelector('caption')?.textContent).toContain('Porção de 30 g (1 dosador)');
    expect(el.textContent).toContain('24 g de proteína por dose');
    expect(el.textContent).toContain('80% de proteína na porção');
    expect(el.textContent).toContain('30 doses por embalagem');
    const rotulos = [...el.querySelectorAll('tbody th')].map((th) => th.textContent);
    expect(rotulos).toEqual(['Valor energético', 'Carboidratos', 'Proteínas', 'Gorduras totais', 'Sódio']);
    expect(el.textContent).not.toContain('Open Food Facts');
  });

  it('sem peso do produto não mostra doses; Open Food Facts traz a atribuição ODbL', () => {
    const el = render({ ...base, dosesPorEmbalagem: null, fonte: 'OPEN_FOOD_FACTS' });
    expect(el.textContent).not.toContain('doses por embalagem');
    const links = [...el.querySelectorAll('a')].map((a) => a.textContent);
    expect(links).toEqual(['Open Food Facts', 'ODbL']);
  });
});
