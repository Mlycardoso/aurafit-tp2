import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { CategoriaLista } from './categoria-lista';
import { CategoriaService } from '../categoria.service';
import { avisoInativacao } from '../../shared/inativacao';

describe('CategoriaLista', () => {
  const itens = [
    { id: 1, nome: 'Concentrado', descricao: null, ativo: true },
    { id: 2, nome: 'Isolado', descricao: 'Mais puro', ativo: false },
  ];
  let update: ReturnType<typeof vi.fn>;

  function criar() {
    update = vi.fn().mockReturnValue(of({}));
    TestBed.configureTestingModule({
      imports: [CategoriaLista],
      providers: [provideRouter([]), { provide: CategoriaService, useValue: {
        findAll: () => of(itens), produtosAVenda: () => of(3), update,
      } }],
    });
    const fixture = TestBed.createComponent(CategoriaLista);
    fixture.detectChanges();
    return fixture;
  }
  const botao = (el: HTMLElement, texto: string) =>
    [...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === texto) as HTMLButtonElement;

  afterEach(() => vi.restoreAllMocks());

  it('filtra pela situacao', () => {
    const fixture = criar();
    const el = fixture.nativeElement as HTMLElement;
    const select = el.querySelector('.toolbar-filter select') as HTMLSelectElement;
    select.value = 'inativas';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(el.querySelectorAll('tbody tr').length).toBe(1);
    expect(el.querySelector('tbody')?.textContent).toContain('Isolado');
    expect(el.querySelector('.result-count')?.textContent).toContain('1 registro');
  });

  it('avisa quantos produtos saem da loja antes de inativar', () => {
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fixture = criar();
    botao(fixture.nativeElement, 'Inativar').click();
    expect(confirmar).toHaveBeenCalledWith(expect.stringContaining('3 produtos deixarão de aparecer na loja'));
    expect(update).toHaveBeenCalledWith(1, { nome: 'Concentrado', descricao: null, ativo: false });
  });

  it('nao inativa se o admin desistir', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    const fixture = criar();
    botao(fixture.nativeElement, 'Inativar').click();
    expect(update).not.toHaveBeenCalled();
  });

  it('reativa sem aviso', () => {
    const confirmar = vi.spyOn(window, 'confirm');
    const fixture = criar();
    botao(fixture.nativeElement, 'Reativar').click();
    expect(confirmar).not.toHaveBeenCalled();
    expect(update).toHaveBeenCalledWith(2, { nome: 'Isolado', descricao: 'Mais puro', ativo: true });
  });

  it('texto do aviso no singular e sem produtos', () => {
    expect(avisoInativacao('marca', 'X', 1)).toContain('1 produto deixará de aparecer');
    expect(avisoInativacao('marca', 'X', 0)).toContain('Nenhum produto à venda');
  });
});
