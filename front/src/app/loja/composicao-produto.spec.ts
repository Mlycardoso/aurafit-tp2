import { TestBed } from '@angular/core/testing';
import { ComposicaoProduto } from './composicao-produto';
import { ProdutoVitrine } from './vitrine.service';

const base = { id: 1, nome: 'Whey', descricao: null, preco: 100, categoria: { id: 1, nome: 'Concentrado' },
  disponibilidade: 'DISPONIVEL', vendavel: true, limiteCompra: 10 } as ProdutoVitrine;

function render(p: Partial<ProdutoVitrine>): HTMLElement {
  const fixture = TestBed.createComponent(ComposicaoProduto);
  fixture.componentRef.setInput('produto', { ...base, ...p });
  fixture.detectChanges();
  return fixture.nativeElement;
}

describe('ComposicaoProduto', () => {
  it('mostra só selos confirmados, frases de alergênicos e ingredientes', () => {
    const el = render({ zeroLactose: true, vegano: false, semAcucar: null, ingredientes: 'Proteína do soro do leite.',
      alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }, { alergeno: 'SOJA', tipo: 'PODE_CONTER' }] });
    expect([...el.querySelectorAll('.seals li')].map((li) => li.textContent)).toEqual(['Zero lactose']);
    expect([...el.querySelectorAll('.allergens')].map((p) => p.textContent)).toEqual(['Alérgicos: contém leite.', 'Pode conter soja.']);
    expect(el.querySelector('.ingredients')?.textContent).toContain('Proteína do soro do leite.');
    expect(el.textContent).toContain('confira sempre a embalagem');
  });

  it('sem informação orienta consultar o rótulo', () => {
    const el = render({ zeroLactose: false, alergenos: [] });
    expect(el.querySelector('.seals')).toBeNull();
    expect(el.textContent).toContain('ainda não cadastrados');
  });
});
