import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { MarcaFormulario } from './marca-formulario';
import { MarcaService } from '../marca.service';
import { CategoriaService } from '../../categorias/categoria.service';

describe('MarcaFormulario', () => {
  it('mostra os tipos ativos e o inativo ja vinculado, e envia os vinculos marcados', async () => {
    const update = vi.fn().mockReturnValue(of({}));
    TestBed.configureTestingModule({
      imports: [MarcaFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '4' }) } } },
        { provide: MarcaService, useValue: {
          findById: () => of({ id: 4, nome: 'Marca exemplo', descricao: null, ativo: true,
            categorias: [{ id: 2, nome: 'Isolado antigo', descricao: null, ativo: false }] }),
          update, produtosAVenda: () => of(0),
        } },
        { provide: CategoriaService, useValue: { opcoes: () => of([
          { id: 1, nome: 'Concentrado', descricao: null, ativo: true },
          { id: 2, nome: 'Isolado antigo', descricao: null, ativo: false },
          { id: 3, nome: 'Outro inativo', descricao: null, ativo: false },
        ]) } },
      ],
    });
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(MarcaFormulario);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const rotulos = [...el.querySelectorAll('fieldset label')].map((l) => l.textContent?.trim());
    expect(rotulos).toEqual(['Concentrado', 'Isolado antigo (inativa)']);
    expect((el.querySelector('#categoria-2') as HTMLInputElement).checked).toBe(true);
    const concentrado = el.querySelector('#categoria-1') as HTMLInputElement;
    concentrado.checked = true;
    concentrado.dispatchEvent(new Event('change'));
    el.querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    expect(update).toHaveBeenCalledWith(4, expect.objectContaining({ idsCategorias: [2, 1] }));
  });
});
