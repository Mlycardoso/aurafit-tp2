import { DocumentoPipe } from '../shared/documento-mask';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { Fornecedor, FiltrosFornecedor, FornecedorService, OrdemFornecedor, SituacaoFornecedor } from './fornecedor.service';
import { getApiError } from '../shared/api-error';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, Observable, Subject, catchError, debounceTime, distinctUntilChanged, map, switchMap } from 'rxjs';

const UFS = ['AC', 'AL', 'AM', 'AP', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MG', 'MS', 'MT', 'PA', 'PB', 'PE', 'PI',
  'PR', 'RJ', 'RN', 'RO', 'RR', 'RS', 'SC', 'SE', 'SP', 'TO'];
const ORDENS: OrdemFornecedor[] = ['nome', 'cnpj', 'municipio', 'uf', 'situacao', 'produtos'];
export const TAMANHOS = [10, 20, 50];

/** Estado da lista lido da URL: ?busca=&uf=&municipio=&situacao=&ordenar=&direcao=&pagina=&tamanho= */
interface Consulta extends Required<Pick<FiltrosFornecedor, 'q' | 'uf' | 'municipio' | 'situacao' | 'sort' | 'dir'>> {
  pagina: number; tamanho: number;
}

@Component({
  imports: [RouterLink, DocumentoPipe],
  template: `
    <section class="page-header"><div><p class="eyebrow">Compras</p><h1>Fornecedores</h1></div>
      <a class="btn btn-primary" routerLink="/admin/fornecedores/novo"><img src="icons/plus.svg" alt="" />Novo fornecedor</a>
    </section>
    @if (error()) { <div class="alert error" role="alert">{{error()}}</div> }
    <section class="toolbar supplier-filters">
      <div class="search-box">
        <img src="icons/search.svg" alt="" />
        <input #busca type="search" aria-label="Buscar fornecedor por razão social ou CNPJ" placeholder="Razão social ou CNPJ"
          [value]="consulta().q" (input)="digitado.next(busca.value)" (keyup.enter)="aplicar({ q: busca.value })" />
      </div>
      <label class="toolbar-filter">UF
        <select #uf [value]="consulta().uf" (change)="aplicar({ uf: uf.value })">
          <option value="">Todas</option>
          @for (sigla of ufs; track sigla) { <option [value]="sigla" [selected]="sigla === consulta().uf">{{sigla}}</option> }
        </select>
      </label>
      <label class="toolbar-filter">Município
        <input #municipio class="filter-input" type="search" [value]="consulta().municipio" placeholder="Qualquer"
          (keyup.enter)="aplicar({ municipio: municipio.value })" (change)="aplicar({ municipio: municipio.value })" />
      </label>
      <label class="toolbar-filter">Situação
        <select #situacao [value]="consulta().situacao" (change)="aplicar({ situacao: $any(situacao.value) })">
          <option value="todos">Todos</option><option value="ativos">Ativos</option><option value="inativos">Inativos</option>
        </select>
      </label>
      <span class="result-count" aria-live="polite">{{total()}} registro(s)</span>
    </section>
    <section class="data-panel">
    @if (loading()) { <div class="loading-state">Carregando fornecedores...</div> }
    @else {
      <table><thead><tr>
        <th [attr.aria-sort]="ariaSort('nome')"><button class="sort-header" type="button" (click)="ordenar('nome')">Razão social{{seta('nome')}}</button></th>
        <th [attr.aria-sort]="ariaSort('cnpj')"><button class="sort-header" type="button" (click)="ordenar('cnpj')">CNPJ{{seta('cnpj')}}</button></th>
        <th>Contato</th>
        <th [attr.aria-sort]="ariaSort('municipio')"><button class="sort-header" type="button" (click)="ordenar('municipio')">Município{{seta('municipio')}}</button></th>
        <th [attr.aria-sort]="ariaSort('uf')"><button class="sort-header" type="button" (click)="ordenar('uf')">UF{{seta('uf')}}</button></th>
        <th [attr.aria-sort]="ariaSort('produtos')"><button class="sort-header" type="button" (click)="ordenar('produtos')">Produtos{{seta('produtos')}}</button></th>
        <th [attr.aria-sort]="ariaSort('situacao')"><button class="sort-header" type="button" (click)="ordenar('situacao')">Situação{{seta('situacao')}}</button></th>
        <th>Ações</th>
      </tr></thead><tbody>
      @for (c of items(); track c.id) { <tr>
        <td class="entity-name">{{c.nome}}</td><td class="nowrap">{{c.cnpj | documento: 'cnpj'}}</td>
        <td>{{c.email}}<br /><small>{{c.telefone}}</small></td>
        <td>{{c.municipio.nome}}</td><td class="nowrap">{{c.municipio.estado.sigla}}</td>
        <td>{{c.quantidadeProdutos ?? 0}}</td>
        <td><span class="badge" [class.active]="c.ativo !== false" [class.inactive]="c.ativo === false">{{c.ativo === false ? 'Inativo' : 'Ativo'}}</span></td>
        <td><div class="actions"><a class="icon-button" [routerLink]="['/admin/fornecedores/editar', c.id]" title="Editar fornecedor"><img src="icons/pencil.svg" alt="Editar" /></a>
          <button class="btn btn-secondary" type="button" [disabled]="alterando() !== null" (click)="alternar(c)"
            [attr.aria-label]="(c.ativo === false ? 'Reativar ' : 'Inativar ') + c.nome">{{c.ativo === false ? 'Reativar' : 'Inativar'}}</button></div></td>
      </tr> }
      </tbody></table>
      @if (!items().length) { <div class="empty-state">Nenhum fornecedor encontrado.</div> }
    }</section>
    <nav class="pagination" aria-label="Páginas de fornecedores">
      <label class="toolbar-filter">Por página
        <select #tamanho [value]="'' + consulta().tamanho" (change)="aplicar({ tamanho: +tamanho.value })">
          @for (t of tamanhos; track t) { <option [value]="'' + t" [selected]="t === consulta().tamanho">{{t}}</option> }
        </select>
      </label>
      <button class="btn btn-secondary" [disabled]="loading() || consulta().pagina <= 1" (click)="irPara(consulta().pagina - 1)">Anterior</button>
      <span>Página {{consulta().pagina}} de {{pages() || 1}}</span>
      <button class="btn btn-secondary" [disabled]="loading() || consulta().pagina >= pages()" (click)="irPara(consulta().pagina + 1)">Próxima</button>
    </nav>`,
  styles: `
    .supplier-filters { flex-wrap: wrap; gap: 12px; }
    .filter-input { border: 1px solid #d9dde4; border-radius: 6px; height: 42px; padding: 0 12px; width: 150px; }
    .sort-header { background: none; border: 0; color: inherit; cursor: pointer; font: inherit; padding: 0; text-align: left; text-transform: inherit; letter-spacing: inherit; }
    .sort-header:focus-visible { outline: 2px solid #e8336f; outline-offset: 2px; }
    td small { color: #687181; }
    th, .badge, .actions .btn, .nowrap { white-space: nowrap; overflow-wrap: normal; word-break: normal; }
    .pagination { flex-wrap: wrap; row-gap: 8px; }
  `,
})
export class FornecedorLista {
  private service = inject(FornecedorService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  protected readonly ufs = UFS;
  protected readonly tamanhos = TAMANHOS;
  protected items = signal<Fornecedor[]>([]);
  protected loading = signal(false); protected error = signal('');
  protected pages = signal(0); protected total = signal(0);
  protected consulta = signal<Consulta>(lerConsulta(null));
  protected alterando = signal<number | null>(null);
  protected digitado = new Subject<string>();
  private recarregar = new Subject<void>();

  constructor() {
    this.digitado.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe((q) => this.aplicar({ q }));
    this.route.queryParamMap.pipe(
      map((params) => lerConsulta(params)),
      switchMap((consulta) => { this.consulta.set(consulta); return this.buscar(consulta); }),
      takeUntilDestroyed(),
    ).subscribe();
    this.recarregar.pipe(switchMap(() => this.buscar(this.consulta())), takeUntilDestroyed()).subscribe();
  }

  private buscar(c: Consulta): Observable<unknown> {
    this.loading.set(true); this.error.set('');
    return this.service.listar({ q: c.q, uf: c.uf, municipio: c.municipio, situacao: c.situacao, sort: c.sort, dir: c.dir,
      page: c.pagina - 1, pageSize: c.tamanho }).pipe(
      map((r) => {
        this.items.set(r.items); this.pages.set(r.totalPages); this.total.set(r.totalItems); this.loading.set(false);
        return r;
      }),
      catchError((e) => { this.error.set(getApiError(e)); this.loading.set(false); return EMPTY; }),
    );
  }

  /** Muda filtros na URL; filtro novo volta para a primeira página. */
  protected aplicar(mudanca: Partial<Consulta>) {
    const c = { ...this.consulta(), ...mudanca, pagina: 'pagina' in mudanca ? mudanca.pagina! : 1 };
    void this.router.navigate([], { relativeTo: this.route, queryParams: {
      busca: c.q.trim() || null, uf: c.uf || null, municipio: c.municipio.trim() || null,
      situacao: c.situacao === 'todos' ? null : c.situacao, ordenar: c.sort === 'nome' ? null : c.sort,
      direcao: c.dir === 'asc' ? null : c.dir, pagina: c.pagina > 1 ? c.pagina : null, tamanho: c.tamanho === 10 ? null : c.tamanho,
    } });
  }
  protected irPara(pagina: number) { this.aplicar({ pagina }); }
  protected ordenar(coluna: OrdemFornecedor) {
    const atual = this.consulta();
    this.aplicar({ sort: coluna, dir: atual.sort === coluna && atual.dir === 'asc' ? 'desc' : 'asc' });
  }
  protected ariaSort(coluna: OrdemFornecedor): string | null {
    const c = this.consulta();
    return c.sort === coluna ? (c.dir === 'asc' ? 'ascending' : 'descending') : null;
  }
  protected seta(coluna: OrdemFornecedor): string {
    const c = this.consulta();
    return c.sort !== coluna ? '' : c.dir === 'asc' ? ' ↑' : ' ↓';
  }

  protected alternar(fornecedor: Fornecedor) {
    if (this.alterando() !== null) return;
    const inativar = fornecedor.ativo !== false;
    if (inativar && !confirm('Inativar o fornecedor "' + fornecedor.nome + '"? Os vínculos com produtos são mantidos e você pode reativá-lo depois.')) return;
    this.alterando.set(fornecedor.id);
    (inativar ? this.service.inativar(fornecedor.id) : this.service.reativar(fornecedor.id)).subscribe({
      next: () => { this.alterando.set(null); this.recarregar.next(); },
      error: (e) => { this.alterando.set(null); this.error.set(getApiError(e)); },
    });
  }
}

function lerConsulta(params: ParamMap | null): Consulta {
  const texto = (chave: string) => params?.get(chave) ?? '';
  const numero = (chave: string) => Number(params?.get(chave));
  const situacao = texto('situacao') as SituacaoFornecedor;
  const sort = texto('ordenar') as OrdemFornecedor;
  const uf = texto('uf').toUpperCase();
  const pagina = numero('pagina');
  const tamanho = numero('tamanho');
  return {
    q: texto('busca'), uf: UFS.includes(uf) ? uf : '', municipio: texto('municipio'),
    situacao: situacao === 'ativos' || situacao === 'inativos' ? situacao : 'todos',
    sort: ORDENS.includes(sort) ? sort : 'nome', dir: texto('direcao') === 'desc' ? 'desc' : 'asc',
    pagina: Number.isInteger(pagina) && pagina > 0 ? pagina : 1,
    tamanho: TAMANHOS.includes(tamanho) ? tamanho : 10,
  };
}
