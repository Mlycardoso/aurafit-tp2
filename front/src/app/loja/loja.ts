import { Component, computed, effect, inject, signal, untracked, DestroyRef } from '@angular/core';
import { CurrencyPipe, DatePipe, DecimalPipe, TitleCasePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Params, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Subject, catchError, debounceTime, distinctUntilChanged, EMPTY, finalize, forkJoin, of, switchMap, tap, timeout } from 'rxjs';
import { flavor, LojaState, MAX_QUANTIDADE, podeComprar, ShopProduct, weight } from './loja-state';
import { API_BASE_URL, AuthService } from '../auth/auth.service';
import { OpcaoEntrega, Pedido, PedidoService, TipoEntrega } from '../pedidos/pedido.service';
import { CarrinhoValidado, ConsultaVitrine, CotacaoFrete, CupomValidado, FiltrosVitrine, ItemValidado, Ordem, VitrineService } from './vitrine.service';
import { PagamentoPedido } from './pagamento-pedido';
import { calcularRaioX, RaioXProduto } from './raio-x';
import { SelecaoComparador } from './ferramentas';
import { getApiError } from '../shared/api-error';
import { AdminBarra } from './admin-barra';
import { ProdutoSugestoes } from './produto-sugestoes';
import { TabelaNutricional } from './tabela-nutricional';
import { ComposicaoProduto } from './composicao-produto';
import { CookieBanner } from './cookie-banner';
import { CookiesService } from './cookies.service';
import { SeoService } from '../seo/seo.service';
import { AvaliacoesService, PaginaAvaliacoes } from './avaliacoes.service';

export const PAGE_SIZE = 12;
const ORDENS: Ordem[] = ['nome', 'menor-preco', 'maior-preco', 'custo-beneficio'];

export interface CartRow {
  id: number;
  quantity: number;
  product?: ShopProduct;
  /** Resultado da última validação no servidor para esta quantidade (undefined enquanto confere). */
  item?: ItemValidado;
}

function idPositivo(valor: string | null): number | null {
  const numero = Number(valor);
  return valor && Number.isSafeInteger(numero) && numero > 0 ? numero : null;
}

@Component({
  selector: 'app-loja',
  imports: [RouterLink, FormsModule, CurrencyPipe, DatePipe, DecimalPipe, TitleCasePipe, AdminBarra, ProdutoSugestoes, TabelaNutricional, ComposicaoProduto, PagamentoPedido, RaioXProduto, CookieBanner],
  templateUrl: './loja.html',
  styleUrl: './loja.scss',
})
export class Loja {
  readonly state = inject(LojaState);
  readonly auth = inject(AuthService);
  readonly cookies = inject(CookiesService);
  private readonly seo = inject(SeoService);
  private readonly reviews = inject(AvaliacoesService);
  private readonly pedidos = inject(PedidoService);
  private readonly vitrine = inject(VitrineService);
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  // Dados vindos da API
  readonly products = signal<ShopProduct[]>([]);
  readonly totalItems = signal(0);
  readonly pages = signal(1);
  readonly filtros = signal<FiltrosVitrine | null>(null);
  readonly selected = signal<ShopProduct | null>(null);
  readonly variantOptions = signal<ShopProduct[]>([]);
  /** Outros produtos à venda da mesma categoria (fora as variantes do seletor), na página do produto. */
  readonly sugestoes = signal<ShopProduct[]>([]);
  readonly carrinho = signal<CarrinhoValidado | null>(null);
  readonly validandoCarrinho = signal(false);
  readonly carrinhoErro = signal('');
  readonly loading = signal(true);
  readonly error = signal('');
  readonly imagensIndisponiveis = signal<number[]>([]);
  readonly avaliacoes = signal<PaginaAvaliacoes | null>(null);
  readonly elegivelAvaliacao = signal(false);
  readonly pedidoElegivelAvaliacao = signal<number | null>(null);
  readonly notaAvaliacao = signal(5);
  readonly comentarioAvaliacao = signal('');
  readonly enviandoAvaliacao = signal(false);
  readonly mensagemAvaliacao = signal('');

  // Estado da vitrine, lido da URL (?busca=&categoria=&marca=&sabor=&peso=&precoMax=&ordenar=&pagina=)
  readonly query = signal('');
  readonly searchText = signal('');
  readonly category = signal<number | null>(null);
  readonly brand = signal<number | null>(null);
  readonly taste = signal('');
  readonly size = signal<number | null>(null);
  readonly maxPrice = signal<number | null>(null);
  readonly priceDraft = signal<number | null>(null);
  readonly sort = signal<Ordem>('nome');
  readonly page = signal(1);

  readonly filtersOpen = signal(false);
  readonly quantity = signal(1);
  readonly cepBusy = signal(false);
  readonly cepError = signal('');
  readonly address = signal('');
  cep = '';
  readonly flavor = flavor;
  /** Preco por grama de proteina do card (Raio-X), ou null sem tabela nutricional. */
  custoProteina(p: ShopProduct): number | null {
    return calcularRaioX(p.preco, p.pesoGramas, p.nutricao)?.precoPorGramaProteina ?? null;
  }
  protected readonly comparar = inject(SelecaoComparador);
  /** Destaque do hero: o vendavel com menor preco por grama de proteina na pagina (ou o primeiro vendavel). */
  readonly destaque = computed(() => {
    const vendaveis = this.products().filter((p) => p.vendavel);
    const comCusto = vendaveis
      .map((p) => ({ p, c: this.custoProteina(p) }))
      .filter((x): x is { p: ShopProduct; c: number } => x.c !== null)
      .sort((a, b) => a.c - b.c);
    return comCusto[0]?.p ?? vendaveis[0] ?? null;
  });
  /** Classe da faixa de cor do sabor (tokens da proposta). */
  saborClasse(p: ShopProduct): string {
    const s = (flavor(p) ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
    for (const k of ['chocolate', 'baunilha', 'morango', 'cookies', 'doce de leite']) if (s.includes(k)) return k.replaceAll(' ', '-');
    return 'sem-sabor';
  }
  readonly weight = weight;
  readonly podeComprar = podeComprar;
  readonly view = signal('catalog');
  readonly productId = signal(0);
  readonly tipoEntrega = signal<TipoEntrega>('NORMAL');
  readonly finalizando = signal(false);
  readonly pedidoError = signal('');
  readonly pedidoCriado = signal<Pedido | null>(null);
  /** Frete e prazo vêm da API (GET /pedidos/opcoes-entrega); sem eles o pedido não é finalizado. */
  readonly opcoesEntrega = signal<OpcaoEntrega[]>([]);
  readonly opcoesEntregaErro = signal('');
  readonly frete = computed(() => this.opcoesEntrega().find((o) => o.tipo === this.tipoEntrega())?.frete ?? 0);
  /** Cotacao pelo CEP do cadastro (UF + peso): o valor mostrado e o mesmo que o pedido vai cobrar. */
  readonly cotacao = signal<CotacaoFrete | null>(null);
  readonly cupomTexto = signal('');
  readonly cupom = signal<CupomValidado | null>(null);
  readonly cupomErro = signal('');
  readonly validandoCupom = signal(false);
  readonly desconto = computed(() => this.cupom()?.desconto ?? 0);
  readonly totalComFrete = computed(() => this.total() - this.desconto() + this.frete());
  readonly enderecoEntrega = computed(() => {
    const c = this.auth.usuario()?.cliente;
    return c ? `${c.logradouro}, ${c.numero}${c.complemento ? ' · ' + c.complemento : ''} · ${c.bairro} · ${c.municipio.nome}/${c.municipio.estado.sigla} · CEP ${c.cep}` : '';
  });

  readonly types = computed(() => this.filtros()?.categorias ?? []);
  readonly brands = computed(() => this.filtros()?.marcas ?? []);
  readonly flavors = computed(() => this.filtros()?.sabores ?? []);
  readonly sizes = computed(() => this.filtros()?.pesos ?? []);
  readonly ceiling = computed(() => Math.max(100, Math.ceil((this.filtros()?.precoMax ?? 0) / 50) * 50));
  readonly priceShown = computed(() => this.priceDraft() ?? this.maxPrice() ?? this.ceiling());
  readonly categoryName = computed(() => this.types().find((t) => t.id === this.category())?.nome ?? '');
  readonly variants = computed(() => {
    const p = this.selected();
    if (!p) return [];
    const opcoes = this.variantOptions().filter((v) => (v.marca?.id ?? null) === (p.marca?.id ?? null));
    return opcoes.some((v) => v.id === p.id) ? opcoes : [p, ...opcoes];
  });

  /** Linhas do carrinho com o resultado da validação no servidor (preço, disponibilidade, limite). */
  readonly rows = computed<CartRow[]>(() => {
    const validacao = this.carrinho();
    return this.state.cart().map((row) => {
      const item = validacao?.itens.find((i) => i.produtoId === row.id);
      return {
        ...row,
        product: item?.produto ?? undefined,
        item: item && item.quantidade === row.quantity ? item : undefined,
      };
    });
  });
  readonly total = computed(() =>
    this.rows().reduce((sum, row) => sum + (row.item?.atende && row.product ? row.product.preco * row.quantity : 0), 0),
  );
  readonly cartInvalid = computed(
    () => !this.rows().length || this.validandoCarrinho() || this.rows().some((row) => !row.item?.atende),
  );

  private readonly reload = signal(0);
  private readonly buscaDigitada = new Subject<string>();
  private readonly consulta = computed<ConsultaVitrine | null>(() => {
    this.reload();
    const view = this.view();
    if (view !== 'catalog' && view !== 'favorites') return null;
    return {
      q: this.query() || undefined,
      categoria: this.category(),
      marca: this.brand(),
      sabor: this.taste() || undefined,
      peso: this.size(),
      precoMax: this.maxPrice(),
      ordenar: this.sort(),
      ids: view === 'favorites' ? this.state.favorites().slice(0, 100) : undefined,
      page: this.page() - 1,
      pageSize: PAGE_SIZE,
    };
  });
  private readonly detalhe = computed(() => (this.reload(), this.view() === 'detail' ? this.productId() : 0));
  private readonly carrinhoParaValidar = computed(() =>
    this.view() === 'cart' || this.view() === 'checkout' ? this.state.cart() : null,
  );

  constructor() {
    inject(DestroyRef).onDestroy(() => this.seo.limpar());
    // No checkout, mudar o carrinho recalcula o frete (peso) e o cupom (subtotal).
    let carrinhoAnterior = '';
    effect(() => {
      const chave = JSON.stringify(this.state.cart());
      if (this.view() !== 'checkout' || this.pedidoCriado()) return;
      untracked(() => {
        if (carrinhoAnterior && carrinhoAnterior !== chave) {
          this.carregarOpcoesEntrega();
          if (this.cupom()) { this.cupomTexto.set(this.cupom()!.codigo); this.aplicarCupom(); }
        }
        carrinhoAnterior = chave;
      });
    });
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => this.lerUrl(params));
    this.route.url.pipe(takeUntilDestroyed()).subscribe((segments) => {
      const path = segments.map((s) => s.path).join('/');
      this.view.set(
        path.includes('produto/')
          ? 'detail'
          : path.endsWith('carrinho')
            ? 'cart'
            : path.endsWith('checkout')
              ? 'checkout'
              : path.endsWith('favoritos')
                ? 'favorites'
                : 'catalog',
      );
      if (this.view() === 'catalog') this.seo.vitrine();
      else if (this.view() !== 'detail') this.seo.limpar();
      this.productId.set(Number(this.route.snapshot.paramMap.get('id')) || 0);
      this.quantity.set(1);
      if (!['catalog', 'favorites', 'detail'].includes(this.view())) this.loading.set(false);
      if (this.view() === 'checkout' || (this.view() === 'detail' && !this.opcoesEntrega().length)) this.carregarOpcoesEntrega();
      window.scrollTo?.({ top: 0, behavior: 'instant' });
    });

    // O filtro de marcas depende do tipo escolhido (a API devolve só as marcas daquele tipo).
    toObservable(this.category).pipe(
      distinctUntilChanged(),
      switchMap((categoria) => this.vitrine.filtros(categoria).pipe(timeout(20000), catchError(() => of(null)))),
      takeUntilDestroyed(),
    ).subscribe((filtros) => {
      this.filtros.set(filtros);
      const marca = this.brand();
      if (filtros && marca !== null && !filtros.marcas.some((m) => m.id === marca)) this.navegar({ marca: null, pagina: null });
    });

    this.buscaDigitada.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe((termo) => this.navegar({ busca: termo.trim() || null, pagina: null }));

    toObservable(this.consulta).pipe(
      switchMap((consulta) => {
        if (!consulta) return EMPTY;
        if (consulta.ids && !consulta.ids.length) {
          this.mostrarPagina([], 0, 0);
          return EMPTY;
        }
        this.loading.set(true);
        this.error.set('');
        return this.vitrine.listar(consulta).pipe(
          timeout(20000),
          tap((resposta) => {
            if (!resposta.items.length && resposta.totalPages > 0 && consulta.page! >= resposta.totalPages) {
              this.navegar({ pagina: resposta.totalPages > 1 ? resposta.totalPages : null });
              return;
            }
            this.mostrarPagina(resposta.items, resposta.totalItems, resposta.totalPages);
          }),
          catchError(() => this.falhou('Não conseguimos carregar os produtos. Tente novamente.')),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe();

    toObservable(this.detalhe).pipe(
      switchMap((id) => {
        if (!id) return EMPTY;
        this.loading.set(true);
        this.error.set('');
        this.selected.set(null);
        this.seo.limpar();
        this.variantOptions.set([]);
        this.sugestoes.set([]);
        return this.vitrine.detalhar(id).pipe(
          timeout(20000),
          tap((produto) => { this.selected.set(produto); this.loading.set(false); this.seo.produto(produto); this.carregarAvaliacoes(produto.id); }),
          switchMap((produto) => forkJoin({
            variantes: this.vitrine.listar({ categoria: produto.categoria.id, marca: produto.marca?.id, pageSize: 100 }),
            categoria: this.vitrine.listar({ categoria: produto.categoria.id, ordenar: 'nome', pageSize: 12 }),
          }).pipe(catchError(() => EMPTY))),
          tap(({ variantes, categoria }) => {
            this.variantOptions.set(variantes.items);
            const noSeletor = new Set([this.productId(), ...variantes.items.map((v) => v.id)]);
            this.sugestoes.set(categoria.items.filter((p) => !noSeletor.has(p.id)).slice(0, 4));
          }),
          catchError((erro: unknown) => erro instanceof HttpErrorResponse && erro.status === 404
            ? (this.loading.set(false), EMPTY)
            : this.falhou('Não conseguimos carregar este produto. Tente novamente.')),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe();

    toObservable(this.carrinhoParaValidar).pipe(
      debounceTime(150),
      switchMap((cart) => {
        this.carrinhoErro.set('');
        if (!cart) return EMPTY;
        if (!cart.length) {
          this.carrinho.set({ itens: [], valido: false, subtotal: 0 });
          return EMPTY;
        }
        this.validandoCarrinho.set(true);
        return this.vitrine.validarCarrinho(cart.map((row) => ({ produtoId: row.id, quantidade: row.quantity }))).pipe(
          timeout(20000),
          tap((resultado) => this.carrinho.set(resultado)),
          catchError(() => {
            this.carrinhoErro.set('Não conseguimos conferir a disponibilidade do carrinho. Tente novamente.');
            return EMPTY;
          }),
          finalize(() => this.validandoCarrinho.set(false)),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe();
  }

  carregarAvaliacoes(id: number, page = 0): void {
    this.reviews.listar(id, page, 10).subscribe({
      next: (res) => this.avaliacoes.set(res), error: () => this.avaliacoes.set({ items: [], page: 0, pageSize: 10, totalItems: 0, totalPages: 0 }),
    });
    this.reviews.elegibilidade(id).subscribe({
      next: (r) => { this.elegivelAvaliacao.set(r.podeAvaliar); this.pedidoElegivelAvaliacao.set(r.pedidoId); }, error: () => { this.elegivelAvaliacao.set(false); this.pedidoElegivelAvaliacao.set(null); },
    });
  }
  enviarAvaliacao(id: number): void {
    if (this.notaAvaliacao() < 1 || this.notaAvaliacao() > 5 || !this.comentarioAvaliacao().trim() || this.comentarioAvaliacao().length > 1000) {
      this.mensagemAvaliacao.set('Escolha uma nota de 1 a 5 e escreva um comentário de até 1.000 caracteres.'); return;
    }
    this.enviandoAvaliacao.set(true); this.mensagemAvaliacao.set('');
    const pedidoId = this.pedidoElegivelAvaliacao();
    if (!pedidoId) { this.enviandoAvaliacao.set(false); this.mensagemAvaliacao.set('Não encontramos um pedido enviado deste produto.'); return; }
    this.reviews.criar(id, pedidoId, this.notaAvaliacao(), this.comentarioAvaliacao().trim()).subscribe({
          next: () => { this.enviandoAvaliacao.set(false); this.elegivelAvaliacao.set(false); this.mensagemAvaliacao.set('Sua avaliação foi enviada e aparece após moderação.'); },
          error: () => { this.enviandoAvaliacao.set(false); this.mensagemAvaliacao.set('Não foi possível enviar a avaliação. Tente novamente.'); },
        });
  }

  private lerUrl(params: ParamMap): void {
    const busca = params.get('busca') || '';
    this.query.set(busca);
    this.searchText.set(busca);
    this.category.set(idPositivo(params.get('categoria')));
    this.brand.set(idPositivo(params.get('marca')));
    this.taste.set(params.get('sabor') || '');
    this.size.set(idPositivo(params.get('peso')));
    this.maxPrice.set(idPositivo(params.get('precoMax')));
    this.priceDraft.set(null);
    const ordem = params.get('ordenar') as Ordem;
    this.sort.set(ORDENS.includes(ordem) ? ordem : 'nome');
    this.page.set(idPositivo(params.get('pagina')) ?? 1);
  }

  private mostrarPagina(items: ShopProduct[], totalItems: number, totalPages: number): void {
    this.products.set(items);
    this.totalItems.set(totalItems);
    this.pages.set(Math.max(1, totalPages));
    this.loading.set(false);
  }

  private falhou(mensagem: string) {
    this.error.set(mensagem);
    this.loading.set(false);
    return EMPTY;
  }

  /** Atualiza a URL; fora da vitrine (produto, carrinho), volta para o catálogo com o filtro. */
  private navegar(patch: Params): void {
    const naVitrine = this.view() === 'catalog' || this.view() === 'favorites';
    void this.router.navigate(naVitrine ? [] : ['/loja'], {
      relativeTo: naVitrine ? this.route : undefined,
      queryParams: patch,
      queryParamsHandling: naVitrine ? 'merge' : undefined,
      replaceUrl: naVitrine && 'busca' in patch,
    });
  }

  protected sair(): void { this.auth.logout().subscribe(() => this.router.navigate(['/loja'])); }
  protected finalizarPedido(): void {
    if (this.finalizando() || this.cartInvalid() || !this.opcoesEntrega().length) return;
    this.finalizando.set(true); this.pedidoError.set('');
    this.pedidos.criar(this.tipoEntrega(), this.itensCarrinho(), this.cupom()?.codigo)
      .pipe(finalize(() => this.finalizando.set(false)))
      .subscribe({
        next: order => { this.pedidoCriado.set(order); this.state.clearCart(); },
        error: error => {
          this.pedidoError.set(error.status === 422 ? getApiError(error) : 'Não foi possível finalizar o pedido. Tente novamente.');
          if (error.status === 422) this.reload.update((n) => n + 1);
        },
      });
  }

  private itensCarrinho() { return this.state.cart().map((item) => ({ produtoId: item.id, quantidade: item.quantity })); }

  protected aplicarCupom(): void {
    const codigo = this.cupomTexto().trim();
    if (!codigo || this.validandoCupom()) return;
    this.validandoCupom.set(true); this.cupomErro.set('');
    this.vitrine.validarCupom(codigo, this.itensCarrinho()).pipe(finalize(() => this.validandoCupom.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (c) => this.cupom.set(c), error: (e) => { this.cupom.set(null); this.cupomErro.set(getApiError(e)); } });
  }

  protected removerCupom(): void { this.cupom.set(null); this.cupomTexto.set(''); this.cupomErro.set(''); }

  load(): void {
    this.reload.update((n) => n + 1);
  }
  carregarOpcoesEntrega(): void {
    this.opcoesEntregaErro.set('');
    const cep = this.auth.usuario()?.cliente?.cep;
    if (this.view() === 'checkout' && cep && this.state.cart().length) {
      this.vitrine.cotarFrete(cep, this.itensCarrinho()).pipe(timeout(15000), takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (c) => {
          this.cotacao.set(c);
          this.opcoesEntrega.set(c.opcoes);
          if (!c.opcoes.some((o) => o.tipo === this.tipoEntrega()) && c.opcoes.length) this.tipoEntrega.set(c.opcoes[0].tipo);
        },
        error: (e) => this.opcoesEntregaErro.set(e.status === 422 ? getApiError(e) : 'Não conseguimos calcular o frete agora. Tente novamente.'),
      });
      return;
    }
    this.pedidos.opcoesEntrega().pipe(timeout(15000), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (opcoes) => this.opcoesEntrega.set(opcoes),
      error: () => this.opcoesEntregaErro.set('Não conseguimos carregar as opções de entrega. Tente novamente.'),
    });
  }
  search(value: string): void {
    this.searchText.set(value);
    this.buscaDigitada.next(value);
  }
  setFilter(patch: Params): void {
    this.navegar({ ...patch, pagina: null });
  }
  chooseCategory(id: number | null): void {
    this.navegar({ categoria: id, pagina: null });
    document.getElementById('catalogo')?.scrollIntoView({ behavior: 'auto' });
  }
  applyPrice(): void {
    const valor = this.priceDraft();
    if (valor === null) return;
    this.setFilter({ precoMax: valor >= this.ceiling() ? null : Math.max(1, Math.round(valor)) });
  }
  goToPage(page: number): void {
    if (page < 1 || page > this.pages()) return;
    this.navegar({ pagina: page > 1 ? page : null });
    document.getElementById('catalogo')?.scrollIntoView({ behavior: 'auto' });
  }
  clear(): void {
    this.searchText.set('');
    this.navegar({ busca: null, categoria: null, marca: null, sabor: null, peso: null, precoMax: null, pagina: null });
  }
  disponibilidade(p: ShopProduct): string {
    switch (p.disponibilidade) {
      case 'DISPONIVEL': return 'Em estoque';
      case 'ULTIMAS_UNIDADES': return 'Últimas unidades';
      case 'ESGOTADO': return 'Esgotado';
      default: return 'Indisponível';
    }
  }
  limite(p: ShopProduct): number {
    return Math.min(p.limiteCompra, MAX_QUANTIDADE);
  }
  image(p: ShopProduct): string {
    return this.temImagem(p) ? p.imagemUrl! : '/whey-pouch.png';
  }

  temImagem(p: ShopProduct): boolean {
    return !!p.imagemUrl && !this.imagensIndisponiveis().includes(p.id);
  }

  imagemFalhou(p: ShopProduct): void {
    if (!this.imagensIndisponiveis().includes(p.id))
      this.imagensIndisponiveis.update(ids => [...ids, p.id]);
  }
  selectVariant(id: number): void {
    void this.router.navigate(['/loja/produto', id]);
  }
  scrollTo(id: string, event: Event): void {
    event.preventDefault();
    document.getElementById(id)?.scrollIntoView({ behavior: 'auto' });
    document.getElementById(id)?.focus({ preventScroll: true });
  }
  lookupCep(): void {
    const cep = this.cep.replace(/\D/g, '');
    this.address.set('');
    this.cepError.set('');
    if (!/^\d{8}$/.test(cep)) {
      this.cepError.set('Informe um CEP com 8 dígitos.');
      return;
    }
    this.cepBusy.set(true);
    this.http
      .get<{ logradouro: string; bairro: string; municipio: string; uf: string }>(
        `${API_BASE_URL}/clientes/cep/${cep}`,
      )
      .pipe(timeout(15000), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          if (this.cep.replace(/\D/g, '') === cep)
            this.address.set(
              [result.logradouro, result.bairro, result.municipio, result.uf]
                .filter(Boolean)
                .join(', '),
            );
          this.cepBusy.set(false);
        },
        error: () => {
          this.cepError.set(
            'Não foi possível consultar o CEP. Confira o número e tente novamente.',
          );
          this.cepBusy.set(false);
        },
      });
  }
}
