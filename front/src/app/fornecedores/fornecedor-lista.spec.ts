import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { FornecedorLista } from './fornecedor-lista';
import { FornecedorService } from './fornecedor.service';

describe('FornecedorLista', () => {
  const fornecedor = (id: number, ativo: boolean) => ({ id, nome: 'Fornecedor ' + id, email: 'teste@example.com', telefone: '63999999999',
    cnpj: '12345678000195', ativo, quantidadeProdutos: id, municipio: { nome: 'Palmas', estado: { sigla: 'TO' } } });
  let service: { listar: ReturnType<typeof vi.fn>; inativar: ReturnType<typeof vi.fn>; reativar: ReturnType<typeof vi.fn> };
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    service = {
      listar: vi.fn().mockReturnValue(of({ items: [fornecedor(1, true), fornecedor(2, false)], page: 0, totalPages: 3, totalItems: 25 })),
      inativar: vi.fn().mockReturnValue(of(undefined)),
      reativar: vi.fn().mockReturnValue(of(undefined)),
    };
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'admin/fornecedores', component: FornecedorLista }]), { provide: FornecedorService, useValue: service }],
    });
    harness = await RouterTestingHarness.create();
  });
  afterEach(() => vi.restoreAllMocks());

  async function abrir(url: string) {
    await harness.navigateByUrl(url, FornecedorLista);
    await harness.fixture.whenStable();
    harness.detectChanges();
    return harness.routeNativeElement as HTMLElement;
  }
  const botao = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto))!;

  it('le filtros, ordem e pagina da URL e envia para a API', async () => {
    await abrir('/admin/fornecedores?busca=ana&uf=to&municipio=Palmas&situacao=inativos&ordenar=produtos&direcao=desc&pagina=2&tamanho=20');
    expect(service.listar).toHaveBeenLastCalledWith({ q: 'ana', uf: 'TO', municipio: 'Palmas', situacao: 'inativos',
      sort: 'produtos', dir: 'desc', page: 1, pageSize: 20 });
  });

  it('ignora valores fora da lista na URL', async () => {
    await abrir('/admin/fornecedores?ordenar=senha&direcao=x&situacao=talvez&pagina=-1&tamanho=1000&uf=ZZ');
    expect(service.listar).toHaveBeenLastCalledWith(expect.objectContaining({ sort: 'nome', dir: 'asc', situacao: 'todos', page: 0, pageSize: 10, uf: '' }));
  });

  it('ordena pelo cabecalho com aria-sort e alterna a direcao', async () => {
    const el = await abrir('/admin/fornecedores');
    const th = () => [...el.querySelectorAll('th')].find((t) => t.textContent?.includes('Produtos'))!;
    expect(th().getAttribute('aria-sort')).toBeNull();
    (th().querySelector('button') as HTMLButtonElement).click();
    await harness.fixture.whenStable(); harness.detectChanges();
    expect(TestBed.inject(Router).url).toContain('ordenar=produtos');
    expect(th().getAttribute('aria-sort')).toBe('ascending');
    (th().querySelector('button') as HTMLButtonElement).click();
    await harness.fixture.whenStable(); harness.detectChanges();
    expect(th().getAttribute('aria-sort')).toBe('descending');
    expect(TestBed.inject(Router).url).toContain('direcao=desc');
  });

  it('filtro novo volta para a primeira pagina', async () => {
    const el = await abrir('/admin/fornecedores?pagina=3');
    const situacao = [...el.querySelectorAll('select')][1] as HTMLSelectElement;
    situacao.value = 'ativos';
    situacao.dispatchEvent(new Event('change'));
    await harness.fixture.whenStable();
    const url = TestBed.inject(Router).url;
    expect(url).toContain('situacao=ativos');
    expect(url).not.toContain('pagina');
  });

  it('busca so o ultimo texto digitado', async () => {
    const el = await abrir('/admin/fornecedores');
    const input = el.querySelector('input[type=search]') as HTMLInputElement;
    input.value = 'A'; input.dispatchEvent(new Event('input'));
    input.value = 'Ana'; input.dispatchEvent(new Event('input'));
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toContain('busca=Ana'));
    expect(service.listar).not.toHaveBeenCalledWith(expect.objectContaining({ q: 'A' }));
  });

  it('confirma antes de inativar e reativa sem confirmacao', async () => {
    const el = await abrir('/admin/fornecedores');
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(false);
    botao(el, 'Inativar').click();
    expect(service.inativar).not.toHaveBeenCalled();
    confirmar.mockReturnValue(true);
    botao(el, 'Inativar').click();
    expect(service.inativar).toHaveBeenCalledWith(1);
    confirmar.mockClear();
    botao(el, 'Reativar').click();
    expect(confirmar).not.toHaveBeenCalled();
    expect(service.reativar).toHaveBeenCalledWith(2);
  });

  it('mostra a quantidade de produtos e o tamanho de pagina', async () => {
    const el = await abrir('/admin/fornecedores?tamanho=50');
    expect(el.querySelector('tbody')?.textContent).toContain('Palmas');
    const tamanho = el.querySelector('nav.pagination select') as HTMLSelectElement;
    expect(tamanho.value).toBe('50');
    const el2 = await abrir('/admin/fornecedores?uf=to');
    expect((el2.querySelector('.toolbar select') as HTMLSelectElement).value).toBe('TO');
  });
});
