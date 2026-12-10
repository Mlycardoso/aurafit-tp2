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

describe('GTIN e tabela nutricional', () => {
  const nutricao = { porcaoG: 30, medidaCaseira: '1 dosador', valorEnergeticoKcal: 120, carboidratosG: 3, proteinasG: 24,
    gordurasTotaisG: 1.5, sodioMg: 50, fonte: 'OPEN_FOOD_FACTS', importadoEm: '2026-12-01T09:30:00' };
  const produtoBase = { nome: 'Whey', preco: 99, estoque: 1, ativo: true, categoria: { id: 1, nome: 'Concentrado', ativo: true }, marca: null };

  function criar(produto: object) {
    const update = vi.fn().mockReturnValue(of({ id: 1 }));
    const removerNutricao = vi.fn().mockReturnValue(of(undefined));
    TestBed.configureTestingModule({
      imports: [ProdutoFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '1' }) } } },
        { provide: ProdutoService, useValue: { findById: () => of(produto), update, removerNutricao } },
        { provide: CategoriaService, useValue: { opcoes: () => of([{ id: 1, nome: 'Concentrado', ativo: true }]) } },
        { provide: MarcaService, useValue: { opcoes: () => of([]) } },
        { provide: FornecedorService, useValue: { listarOpcoes: () => of([]) } },
      ],
    });
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(ProdutoFormulario);
    return { fixture, update, removerNutricao };
  }
  const enviar = (el: HTMLElement) => el.querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
  const digitar = (el: HTMLElement, id: string, valor: string) => {
    const input = el.querySelector('#' + id) as HTMLInputElement;
    input.value = valor;
    input.dispatchEvent(new Event('input'));
  };

  it('carrega a tabela importada, preserva fonte e data e envia o GTIN', async () => {
    const { fixture, update, removerNutricao } = criar({ ...produtoBase, gtin: '2000000000008', nutricao });
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect((el.querySelector('#gtin') as HTMLInputElement).value).toBe('2000000000008');
    expect((el.querySelector('#porcaoG') as HTMLInputElement).value).toBe('30');
    expect(el.textContent).toContain('Fonte: Open Food Facts, importado em 01/12/2026');
    expect(el.querySelector('.nutrition-warnings')).toBeNull();
    enviar(el);
    expect(update).toHaveBeenCalledWith(1, expect.objectContaining({ gtin: '2000000000008',
      nutricao: expect.objectContaining({ porcaoG: 30, proteinasG: 24, sodioMg: 50, acucaresTotaisG: null,
        fonte: 'OPEN_FOOD_FACTS', importadoEm: '2026-12-01T09:30:00' }) }));
    expect(removerNutricao).not.toHaveBeenCalled();
  });

  it('mostra avisos de sanidade sem impedir salvar', async () => {
    const { fixture, update } = criar({ ...produtoBase, nutricao: { ...nutricao, fonte: 'MANUAL', importadoEm: null } });
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    digitar(el, 'valorEnergeticoKcal', '200');
    fixture.detectChanges();
    expect(el.querySelector('.nutrition-warnings')?.textContent).toContain('difere mais de 15%');
    enviar(el);
    expect(update).toHaveBeenCalledWith(1, expect.objectContaining({
      nutricao: expect.objectContaining({ valorEnergeticoKcal: 200, fonte: 'MANUAL', importadoEm: null }) }));
  });

  it('desmarcar a tabela avisa e a remove depois de salvar o produto', async () => {
    const { fixture, update, removerNutricao } = criar({ ...produtoBase, nutricao });
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const caixa = el.querySelector('#temNutricao') as HTMLInputElement;
    caixa.click();
    fixture.detectChanges();
    expect(el.textContent).toContain('a tabela nutricional deste produto será removida');
    expect(el.querySelector('#porcaoG')).toBeNull();
    enviar(el);
    expect(update).toHaveBeenCalledWith(1, expect.objectContaining({ nutricao: null }));
    expect(removerNutricao).toHaveBeenCalledWith(1);
  });

  it('GTIN com dígito verificador errado bloqueia o envio', async () => {
    const { fixture, update } = criar({ ...produtoBase });
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    digitar(el, 'gtin', '2000000000009');
    enviar(el);
    fixture.detectChanges();
    expect(update).not.toHaveBeenCalled();
    expect(el.textContent).toContain('O dígito verificador não confere');
  });

  it('tabela marcada sem campos obrigatórios bloqueia o envio', async () => {
    const { fixture, update } = criar({ ...produtoBase });
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    (el.querySelector('#temNutricao') as HTMLInputElement).click();
    fixture.detectChanges();
    enviar(el);
    fixture.detectChanges();
    expect(update).not.toHaveBeenCalled();
    expect(el.textContent).toContain('Informe a porção em gramas');
  });
});

describe('Composição e alergênicos', () => {
  it('carrega selos, ingredientes e alergênicos e envia a lista completa', async () => {
    const update = vi.fn().mockReturnValue(of({ id: 1 }));
    TestBed.configureTestingModule({
      imports: [ProdutoFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '1' }) } } },
        { provide: ProdutoService, useValue: { update, findById: () => of({
          nome: 'Whey', preco: 99, estoque: 1, ativo: true, categoria: { id: 1, nome: 'Concentrado', ativo: true }, marca: null,
          zeroLactose: true, vegano: false, semAcucar: null, ingredientes: 'Proteína do soro do leite.',
          alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }] }) } },
        { provide: CategoriaService, useValue: { opcoes: () => of([{ id: 1, nome: 'Concentrado', ativo: true }]) } },
        { provide: MarcaService, useValue: { opcoes: () => of([]) } },
        { provide: FornecedorService, useValue: { listarOpcoes: () => of([]) } },
      ],
    });
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(ProdutoFormulario);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const sel = (id: string) => el.querySelector('#' + id) as HTMLSelectElement;
    expect(sel('zeroLactose').value).toBe('sim');
    expect(sel('vegano').value).toBe('nao');
    expect(sel('semAcucar').value).toBe('');
    expect(sel('alergeno-LEITE').value).toBe('CONTEM');
    const soja = sel('alergeno-SOJA');
    soja.value = 'PODE_CONTER';
    soja.dispatchEvent(new Event('change'));
    const vegano = sel('vegano');
    vegano.value = '';
    vegano.dispatchEvent(new Event('change'));
    el.querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    expect(update).toHaveBeenCalledWith(1, expect.objectContaining({
      zeroLactose: true, vegano: null, semAcucar: null, ingredientes: 'Proteína do soro do leite.',
      alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }, { alergeno: 'SOJA', tipo: 'PODE_CONTER' }] }));
  });
});

describe('Importacao do Open Food Facts no formulario', () => {
  const resposta = {
    gtin: '7891234567895', nomeProduto: 'Whey Teste', marca: null, nutricao: null,
    por100g: { valorEnergeticoKcal: 400, carboidratosG: 10, acucaresTotaisG: null, acucaresAdicionadosG: null, proteinasG: 80,
      gordurasTotaisG: 5, gordurasSaturadasG: null, gordurasTransG: null, fibraAlimentarG: null, sodioMg: 100 },
    ingredientes: 'Proteína do soro do leite (fictício).', alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }], alergenosNaoMapeados: [],
    zeroLactose: null, vegano: null, semAcucar: true, avisos: [], importadoEm: '2026-12-10T15:00:00', atribuicao: 'Open Food Facts (ODbL).',
  };

  it('busca pelo GTIN, aplica ao formulario so depois de confirmar e salva com a fonte OFF', async () => {
    const create = vi.fn().mockReturnValue(of({ id: 9 }));
    const importarOpenFoodFacts = vi.fn().mockReturnValue(of(resposta));
    TestBed.configureTestingModule({
      imports: [ProdutoFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({}) } } },
        { provide: ProdutoService, useValue: { create, importarOpenFoodFacts } },
        { provide: MarcaService, useValue: { opcoes: () => of([]) } },
        { provide: FornecedorService, useValue: { listarOpcoes: () => of([]) } },
        { provide: CategoriaService, useValue: { opcoes: () => of([{ id: 1, nome: 'Concentrado', ativo: true }]) } },
      ],
    });
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(ProdutoFormulario);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const botao = (texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto)) as HTMLButtonElement;
    const digitar = (sel: string, valor: string) => {
      const i = el.querySelector(sel) as HTMLInputElement; i.value = valor; i.dispatchEvent(new Event('input')); fixture.detectChanges();
    };

    expect(botao('Buscar no Open Food Facts').disabled).toBe(true);
    digitar('#gtin', '7891234567890');
    expect(botao('Buscar no Open Food Facts').disabled).toBe(true);
    digitar('#gtin', '7891234567895');
    botao('Buscar no Open Food Facts').click();
    fixture.detectChanges();
    expect(importarOpenFoodFacts).toHaveBeenCalledWith('7891234567895');
    expect(el.querySelector('app-importacao-off-painel')).toBeTruthy();
    // Nada muda no formulario so por buscar.
    expect((el.querySelector('#temNutricao') as HTMLInputElement).checked).toBe(false);

    digitar('#off-porcao', '30');
    botao('Aplicar ao formulário').click();
    fixture.detectChanges();
    expect(el.querySelector('app-importacao-off-painel')).toBeNull();
    expect(el.textContent).toContain('clique em Salvar para gravar');
    expect((el.querySelector('#temNutricao') as HTMLInputElement).checked).toBe(true);
    expect((el.querySelector('#porcaoG') as HTMLInputElement).value).toBe('30');
    expect(el.textContent).toContain('Fonte: Open Food Facts');
    expect(create).not.toHaveBeenCalled();

    digitar('#nome', 'Whey importado');
    digitar('#preco', '99.9');
    const categoria = el.querySelector('#categoria') as HTMLSelectElement;
    categoria.selectedIndex = 1; categoria.dispatchEvent(new Event('change')); fixture.detectChanges();
    el.querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    expect(create).toHaveBeenCalledWith(expect.objectContaining({
      gtin: '7891234567895', ingredientes: 'Proteína do soro do leite (fictício).', semAcucar: true, vegano: null,
      alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }],
      nutricao: expect.objectContaining({ porcaoG: 30, proteinasG: 24, valorEnergeticoKcal: 120, sodioMg: 30,
        fonte: 'OPEN_FOOD_FACTS', importadoEm: '2026-12-10T15:00:00' }),
    }));
  });

  it('descartar fecha a pre-visualizacao sem alterar nada', async () => {
    TestBed.configureTestingModule({
      imports: [ProdutoFormulario],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({}) } } },
        { provide: ProdutoService, useValue: { importarOpenFoodFacts: () => of(resposta) } },
        { provide: MarcaService, useValue: { opcoes: () => of([]) } },
        { provide: FornecedorService, useValue: { listarOpcoes: () => of([]) } },
        { provide: CategoriaService, useValue: { opcoes: () => of([]) } },
      ],
    });
    const fixture = TestBed.createComponent(ProdutoFormulario);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const gtin = el.querySelector('#gtin') as HTMLInputElement;
    gtin.value = '7891234567895'; gtin.dispatchEvent(new Event('input')); fixture.detectChanges();
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Buscar no Open Food Facts'))!.click();
    fixture.detectChanges();
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Descartar'))!.click();
    fixture.detectChanges();
    expect(el.querySelector('app-importacao-off-painel')).toBeNull();
    expect((el.querySelector('#ingredientes') as HTMLTextAreaElement).value).toBe('');
  });
});
