import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Loja, PAGE_SIZE } from './loja';
import { ProdutoVitrine, VitrineService } from './vitrine.service';
import { LojaState } from './loja-state';
import { PedidoService } from '../pedidos/pedido.service';
import { AvaliacoesService } from './avaliacoes.service';

const produto = (id: number, extra: Partial<ProdutoVitrine> = {}): ProdutoVitrine => ({
  id,
  nome: `Whey ${id} 900g`,
  descricao: null,
  preco: 80,
  categoria: { id: 1, nome: 'Concentrado' },
  marca: { id: 7, nome: 'Marca X' },
  disponibilidade: 'DISPONIVEL',
  vendavel: true,
  limiteCompra: 10,
  ...extra,
});
const pagina = (items: ProdutoVitrine[], totalPages = 1) => ({
  items, page: 0, pageSize: PAGE_SIZE, totalItems: items.length, totalPages,
});

describe('Loja', () => {
  const vitrine = {
    listar: vi.fn(),
    detalhar: vi.fn(),
    filtros: vi.fn(),
    validarCarrinho: vi.fn(),
  };
  const pedidos = { opcoesEntrega: vi.fn(), criar: vi.fn() };
  const reviews = { listar: vi.fn(), elegibilidade: vi.fn(), criar: vi.fn() };
  let harness: RouterTestingHarness;

  async function abrir(url: string): Promise<Loja> {
    const loja = await harness.navigateByUrl(url, Loja);
    await harness.fixture.whenStable();
    harness.detectChanges();
    return loja;
  }
  const ultimaConsulta = () => vitrine.listar.mock.calls.at(-1)?.[0];
  const texto = () => (harness.routeNativeElement as HTMLElement).textContent ?? '';

  beforeEach(async () => {
    localStorage.clear();
    vi.clearAllMocks();
    pedidos.opcoesEntrega.mockReturnValue(of([]));
    reviews.listar.mockReturnValue(of({ items: [], page: 0, pageSize: 10, totalItems: 0, totalPages: 0 }));
    reviews.elegibilidade.mockReturnValue(of({ podeAvaliar: false, jaAvaliou: false, pedidoId: null }));
    reviews.criar.mockReturnValue(of({ id: 1, autor: 'Cliente', nota: 5, comentario: 'Teste', data: '2026-12-12' }));
    vitrine.listar.mockReturnValue(of(pagina([produto(1), produto(2, { disponibilidade: 'ESGOTADO', limiteCompra: 0 })])));
    vitrine.filtros.mockReturnValue(of({
      categorias: [{ id: 1, nome: 'Concentrado' }], marcas: [{ id: 7, nome: 'Marca X' }],
      sabores: ['Chocolate'], pesos: [900], precoMin: 50, precoMax: 180,
    }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'loja', component: Loja },
          { path: 'loja/favoritos', component: Loja },
          { path: 'loja/carrinho', component: Loja },
          { path: 'loja/checkout', component: Loja },
          { path: 'loja/produto/:id', component: Loja },
        ]),
        provideHttpClient(),
        { provide: VitrineService, useValue: vitrine },
        { provide: PedidoService, useValue: pedidos },
        { provide: AvaliacoesService, useValue: reviews },
      ],
    });
    harness = await RouterTestingHarness.create();
  });

  it('busca no servidor com os filtros, a ordem e a pagina da URL', async () => {
    const loja = await abrir('/loja?busca=choco&categoria=1&marca=7&sabor=Chocolate&peso=900&precoMax=120&ordenar=menor-preco&pagina=2');
    expect(ultimaConsulta()).toEqual(expect.objectContaining({
      q: 'choco', categoria: 1, marca: 7, sabor: 'Chocolate', peso: 900, precoMax: 120,
      ordenar: 'menor-preco', page: 1, pageSize: PAGE_SIZE,
    }));
    expect(ultimaConsulta().ids).toBeUndefined();
    expect(loja.products().map((p) => p.id)).toEqual([1, 2]);
    expect(loja.ceiling()).toBe(200);
    expect(texto()).toContain('Esgotado');
  });

  it('ignora valores invalidos na URL', async () => {
    await abrir('/loja?categoria=abc&ordenar=preco&pagina=-2&precoMax=x');
    expect(ultimaConsulta()).toEqual(expect.objectContaining({
      categoria: null, ordenar: 'nome', page: 0, precoMax: null,
    }));
  });

  it('o filtro de marcas segue o tipo escolhido e descarta marca que nao existe nele', async () => {
    await abrir('/loja?categoria=1&marca=8');
    await harness.fixture.whenStable();
    expect(vitrine.filtros).toHaveBeenLastCalledWith(1);
    expect(TestBed.inject(Router).url).not.toContain('marca=8');
    expect(ultimaConsulta()).toEqual(expect.objectContaining({ categoria: 1, marca: null }));
  });

  it('filtro novo volta para a primeira pagina e vai para a URL', async () => {
    const loja = await abrir('/loja?pagina=3&busca=whey');
    loja.setFilter({ marca: 7 });
    await harness.fixture.whenStable();
    const url = TestBed.inject(Router).url;
    expect(url).toContain('marca=7');
    expect(url).toContain('busca=whey');
    expect(url).not.toContain('pagina');
    expect(ultimaConsulta()).toEqual(expect.objectContaining({ marca: 7, page: 0, q: 'whey' }));
  });

  it('espera a digitacao terminar antes de buscar', async () => {
    const loja = await abrir('/loja');
    const chamadas = vitrine.listar.mock.calls.length;
    loja.search('i');
    loja.search('iso');
    loja.search('isolado');
    expect(vitrine.listar.mock.calls.length).toBe(chamadas);
    await new Promise((resolve) => setTimeout(resolve, 350));
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).url).toContain('busca=isolado');
    expect(vitrine.listar.mock.calls.length).toBe(chamadas + 1);
    expect(ultimaConsulta().q).toBe('isolado');
  });

  it('carrega os favoritos pelos ids e nao chama a API sem favoritos', async () => {
    TestBed.inject(LojaState).favorites.set([5, 6]);
    await abrir('/loja/favoritos');
    expect(ultimaConsulta().ids).toEqual([5, 6]);

    vitrine.listar.mockClear();
    TestBed.inject(LojaState).favorites.set([]);
    const loja = await abrir('/loja/favoritos?pagina=2');
    expect(vitrine.listar).not.toHaveBeenCalled();
    expect(loja.products()).toEqual([]);
  });

  it('exibe erro recuperavel sem inventar produtos', async () => {
    vitrine.listar.mockReturnValue(throwError(() => new Error('offline')));
    const loja = await abrir('/loja');
    expect(loja.loading()).toBe(false);
    expect(loja.error()).toBeTruthy();
    expect(loja.products()).toEqual([]);
    vitrine.listar.mockReturnValue(of(pagina([produto(1)])));
    loja.load();
    await harness.fixture.whenStable();
    expect(loja.error()).toBe('');
    expect(loja.products().length).toBe(1);
  });

  it('mostra produto fora de venda como indisponivel e sem compra', async () => {
    vitrine.detalhar.mockReturnValue(of(produto(9, { vendavel: false, limiteCompra: 0, disponibilidade: 'INDISPONIVEL' })));
    const loja = await abrir('/loja/produto/9');
    expect(vitrine.detalhar).toHaveBeenCalledWith(9);
    expect(loja.selected()?.id).toBe(9);
    expect(texto()).toContain('Indisponível');
    expect(texto()).toContain('não está à venda');
    const botao = [...harness.routeNativeElement!.querySelectorAll('button')]
      .find((b) => b.textContent?.includes('Adicionar ao carrinho'));
    expect(botao?.disabled).toBe(true);
  });

  it('mostra e envia o formulario apenas para comprador elegivel', async () => {
    vitrine.detalhar.mockReturnValue(of(produto(9, { mediaAvaliacoes: 4.5, quantidadeAvaliacoes: 2 })));
    reviews.elegibilidade.mockReturnValue(of({ podeAvaliar: true, jaAvaliou: false, pedidoId: 33 }));
    const loja = await abrir('/loja/produto/9');
    expect(texto()).toContain('Conte como foi sua experiência');
    expect(texto()).toContain('2');
    loja.notaAvaliacao.set(5); loja.comentarioAvaliacao.set('Mistura fácil');
    loja.enviarAvaliacao(9);
    expect(reviews.criar).toHaveBeenCalledWith(9, 33, 5, 'Mistura fácil');
    expect(loja.mensagemAvaliacao()).toContain('aparece após moderação');
  });

  it('produto inexistente mostra "nao encontrado"', async () => {
    vitrine.detalhar.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    const loja = await abrir('/loja/produto/404');
    expect(loja.loading()).toBe(false);
    expect(loja.error()).toBe('');
    expect(texto()).toContain('Produto não encontrado');
  });

  it('confere o carrinho no servidor e bloqueia a compra quando algo nao atende', async () => {
    const state = TestBed.inject(LojaState);
    state.cart.set([{ id: 1, quantity: 2 }, { id: 2, quantity: 1 }]);
    vitrine.validarCarrinho.mockReturnValue(of({
      valido: false, subtotal: 160,
      itens: [
        { produtoId: 1, quantidade: 2, produto: produto(1), atende: true, mensagem: null },
        { produtoId: 2, quantidade: 1, produto: produto(2, { disponibilidade: 'ESGOTADO', limiteCompra: 0 }), atende: false, mensagem: 'Produto esgotado.' },
      ],
    }));
    const loja = await abrir('/loja/carrinho');
    await new Promise((resolve) => setTimeout(resolve, 200));
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(vitrine.validarCarrinho).toHaveBeenCalledWith([{ produtoId: 1, quantidade: 2 }, { produtoId: 2, quantidade: 1 }]);
    expect(vitrine.listar).not.toHaveBeenCalled();
    expect(loja.cartInvalid()).toBe(true);
    expect(loja.total()).toBe(160);
    expect(texto()).toContain('Produto esgotado.');

    vitrine.validarCarrinho.mockReturnValue(of({
      valido: true, subtotal: 160,
      itens: [{ produtoId: 1, quantidade: 2, produto: produto(1), atende: true, mensagem: null }],
    }));
    state.remove(2);
    await new Promise((resolve) => setTimeout(resolve, 200));
    await harness.fixture.whenStable();
    expect(loja.cartInvalid()).toBe(false);
  });

  it('usa frete e prazo vindos da API no checkout', async () => {
    pedidos.opcoesEntrega.mockReturnValue(of([
      { tipo: 'NORMAL', nome: 'Normal', frete: 14.9, diasUteis: 7, prazoEstimado: '2026-12-17' },
      { tipo: 'RAPIDA', nome: 'Rápida', frete: 31.5, diasUteis: 2, prazoEstimado: '2026-12-10' },
    ]));
    TestBed.inject(LojaState).cart.set([{ id: 1, quantity: 1 }]);
    vitrine.validarCarrinho.mockReturnValue(of({
      valido: true, subtotal: 80,
      itens: [{ produtoId: 1, quantidade: 1, produto: produto(1), atende: true, mensagem: null }],
    }));
    const loja = await abrir('/loja/checkout');
    expect(pedidos.opcoesEntrega).toHaveBeenCalledTimes(1);
    loja.tipoEntrega.set('RAPIDA');
    expect(loja.frete()).toBe(31.5);
    harness.detectChanges();
    expect(texto()).toContain('Até 2 dias úteis');
  });

  it('nao finaliza o pedido sem as opcoes de entrega', async () => {
    pedidos.opcoesEntrega.mockReturnValue(throwError(() => new Error('offline')));
    const loja = await abrir('/loja/checkout');
    expect(loja.opcoesEntregaErro()).toBeTruthy();
    expect(loja.frete()).toBe(0);
    (loja as unknown as { finalizarPedido(): void }).finalizarPedido();
    expect(pedidos.criar).not.toHaveBeenCalled();
  });

  it('favorito fora de venda mostra Indisponivel e permite remover', async () => {
    const state = TestBed.inject(LojaState);
    state.favorites.set([1, 9]);
    vitrine.listar.mockReturnValue(of(pagina([produto(1), produto(9, { vendavel: false, limiteCompra: 0, disponibilidade: 'INDISPONIVEL' })])));
    await abrir('/loja/favoritos');
    expect(texto()).toContain('Indisponível');
    const remover = harness.routeNativeElement!.querySelector('[aria-label="Remover Whey 9 900g dos favoritos"]') as HTMLButtonElement;
    expect(remover.textContent?.trim()).toBe('Remover');
    remover.click();
    expect(state.favorites()).toEqual([1]);
  });

  it('item fora de venda no carrinho mostra Indisponivel e Remover, sem quantidade', async () => {
    const state = TestBed.inject(LojaState);
    state.cart.set([{ id: 9, quantity: 1 }]);
    vitrine.validarCarrinho.mockReturnValue(of({
      valido: false, subtotal: 0,
      itens: [{ produtoId: 9, quantidade: 1, produto: produto(9, { vendavel: false, limiteCompra: 0, disponibilidade: 'INDISPONIVEL' }), atende: false, mensagem: 'Produto indisponível no momento.' }],
    }));
    const loja = await abrir('/loja/carrinho');
    await new Promise((resolve) => setTimeout(resolve, 200));
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(texto()).toContain('Indisponível');
    expect(harness.routeNativeElement!.querySelector('[aria-label^="Aumentar quantidade"]')).toBeNull();
    expect(loja.cartInvalid()).toBe(true);
    const remover = [...harness.routeNativeElement!.querySelectorAll('button')].find((b) => b.textContent?.trim() === 'Remover do carrinho')!;
    remover.click();
    expect(state.cart()).toEqual([]);
  });

  it('pagina do produto sugere outros da categoria e mostra frete e prazo fixos', async () => {
    pedidos.opcoesEntrega.mockReturnValue(of([{ tipo: 'NORMAL', nome: 'Normal', frete: 14.9, diasUteis: 7, prazoEstimado: '2026-12-18' }]));
    vitrine.detalhar.mockReturnValue(of(produto(1)));
    vitrine.listar.mockImplementation((consulta: { marca?: number }) => of(consulta.marca
      ? pagina([produto(1), produto(2)])
      : pagina([produto(1), produto(2), produto(3, { marca: { id: 8, nome: 'Marca Y' } })])));
    const loja = await abrir('/loja/produto/1');
    expect(loja.sugestoes().map((p) => p.id)).toEqual([3]);
    expect(texto()).toContain('Outras opções de Concentrado');
    expect(texto()).toMatch(/Normal.*14[.,]90.*18[/]12[/]2026/);
    expect(texto()).toContain('iguais para qualquer CEP');
    expect(texto()).not.toContain('ainda indisponíveis');
  });
});
