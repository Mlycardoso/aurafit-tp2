import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ProdutoFormulario } from './produto-formulario';
import { ProdutoService } from '../produto.service';
import { MarcaService } from '../../marcas/marca.service';
import { CategoriaService } from '../../categorias/categoria.service';
import { FornecedorService } from '../../fornecedores/fornecedor.service';

describe('Marca do produto', () => {
  for (const marca of [null, { id: 3, nome: 'Marca exemplo', ativo: true }]) {
    it(marca ? 'carrega e envia a marca vinculada' : 'preserva produto sem marca', async () => {
      const update = vi.fn().mockReturnValue(of({}));
      TestBed.configureTestingModule({
        imports: [ProdutoFormulario],
        providers: [
          provideRouter([]),
          { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '1' }) } } },
          { provide: ProdutoService, useValue: {
            findById: () => of({ sku: 'WHEY-900', sabor: 'Chocolate', pesoGramas: 900, nome: 'Whey exemplo', preco: 99, estoque: 2, ativo: true, categoria: { id: 1 }, marca }),
            update,
          } },
          { provide: MarcaService, useValue: { opcoes: () => of(marca ? [{ ...marca, categorias: [{ id: 1, nome: 'Concentrado', descricao: null, ativo: true }] }] : []) } },
          { provide: FornecedorService, useValue: { listarOpcoes: () => of([{ id: 5, nome: 'Fornecedor exemplo', ativo: true }]) } },
          { provide: CategoriaService, useValue: { opcoes: () => of([{ id: 1, nome: 'Concentrado', ativo: true }]) } },
        ],
      });
      vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      const fixture = TestBed.createComponent(ProdutoFormulario);
      await fixture.whenStable();
      expect(fixture.nativeElement.querySelector('#sku').value).toBe('WHEY-900');
      expect(fixture.nativeElement.querySelector('#sabor').value).toBe('Chocolate');
      expect(fixture.nativeElement.querySelector('#pesoGramas').value).toBe('900');
      const select = fixture.nativeElement.querySelector('#marca') as HTMLSelectElement;
      expect(select.selectedOptions[0].textContent).toContain(marca?.nome ?? 'Sem marca informada');
      const fornecedor = fixture.nativeElement.querySelector('#fornecedor-5') as HTMLInputElement;
      fornecedor.checked = true;
      fornecedor.dispatchEvent(new Event('change'));
      fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
      expect(update).toHaveBeenCalledWith(1, expect.objectContaining({ idMarca: marca?.id ?? null, idsFornecedores: [5], sku: 'WHEY-900', sabor: 'Chocolate', pesoGramas: 900 }));
    });
  }
});

describe('Seletores de categoria e marca', () => {
  const tipo = (id: number) => ({ id, nome: 'Tipo ' + id, descricao: null, ativo: true });
  function criar(produto: object | null) {
    TestBed.configureTestingModule({
      imports: [ProdutoFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(produto ? { id: '1' } : {}) } } },
        { provide: ProdutoService, useValue: { findById: () => of(produto) } },
        { provide: CategoriaService, useValue: { opcoes: () => of([
          { id: 1, nome: 'Atual inativa', ativo: false }, { id: 2, nome: 'Outra inativa', ativo: false }, { id: 3, nome: 'Ativa', ativo: true }]) } },
        { provide: MarcaService, useValue: { opcoes: () => of([
          { id: 7, nome: 'Marca atual inativa', ativo: false, categorias: [tipo(1)] }, { id: 8, nome: 'Marca outra inativa', ativo: false, categorias: [tipo(1), tipo(3)] },
          { id: 9, nome: 'Marca ativa', ativo: true, categorias: [tipo(1), tipo(3)] }, { id: 10, nome: 'Marca de outro tipo', ativo: true, categorias: [tipo(2)] }]) } },
        { provide: FornecedorService, useValue: { listarOpcoes: () => of([]) } },
      ],
    });
    return TestBed.createComponent(ProdutoFormulario);
  }
  const opcoes = (el: HTMLElement, id: string) => [...el.querySelectorAll(`#${id} option`)].map((o) => o.textContent!.trim());

  it('na edicao mantem o vinculo atual inativo, marcado, e esconde os outros inativos', async () => {
    const fixture = criar({ nome: 'Whey', preco: 99, estoque: 1, ativo: true, categoria: { id: 1, nome: 'Atual inativa', ativo: false }, marca: { id: 7, nome: 'Marca atual inativa', ativo: false } });
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(opcoes(el, 'categoria')).toEqual(['Selecione uma categoria', 'Atual inativa (inativa, vínculo atual)', 'Ativa']);
    expect(opcoes(el, 'marca')).toEqual(['Sem marca informada', 'Marca atual inativa (inativa, vínculo atual)', 'Marca ativa']);
    expect((el.querySelector('#categoria') as HTMLSelectElement).selectedOptions[0].textContent).toContain('Atual inativa');
  });

  it('no cadastro novo so oferece itens ativos e as marcas da categoria escolhida', async () => {
    const fixture = criar(null);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(opcoes(el, 'categoria')).toEqual(['Selecione uma categoria', 'Ativa']);
    expect(opcoes(el, 'marca')).toEqual(['Sem marca informada']);
    expect(el.textContent).toContain('Escolha a categoria para ver as marcas');
    const categoria = el.querySelector('#categoria') as HTMLSelectElement;
    categoria.value = categoria.options[1].value;
    categoria.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(opcoes(el, 'marca')).toEqual(['Sem marca informada', 'Marca ativa']);
  });

  it('marca sem vinculo com a categoria mostra aviso com link para a tela da marca', async () => {
    const fixture = criar({ nome: 'Whey', preco: 99, estoque: 1, ativo: true, categoria: { id: 3, nome: 'Ativa', ativo: true }, marca: { id: 10, nome: 'Marca de outro tipo', ativo: true } });
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(opcoes(el, 'marca')).toEqual(['Sem marca informada', 'Marca ativa', 'Marca de outro tipo']);
    expect(el.textContent).toContain('não está vinculada a este tipo');
    expect(el.querySelector('a[href="/admin/marcas/editar/10"]')?.textContent).toContain('Vincular na tela da marca');
  });
});
