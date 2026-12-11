import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { EMPTY, Observable, Subject, catchError, debounceTime, distinctUntilChanged, map, switchMap } from 'rxjs';
import {
  OrdemPedido, Pedido, PedidoService, ResumoPedidos, StatusPedido, TipoEntrega, estaAtrasado, hojeNaLoja, podeSerEnviado, rotuloStatus, encerrado, STATUS_PEDIDO_LISTA,
} from '../pedidos/pedido.service';
import { getApiError } from '../shared/api-error';
import { Confirmacao } from '../shared/confirmacao';

const ORDENS: OrdemPedido[] = ['dataHora', 'prazoEntrega', 'total', 'nomeCliente'];
export const TAMANHOS = [10, 20, 50];
const DATA = /^\d{4}-\d{2}-\d{2}$/;

/** Estado da lista lido da URL: ?status=&busca=&de=&ate=&tipo=&atrasados=1&ordenar=&direcao=&pagina=&tamanho= */
export interface ConsultaPedidos {
  status: StatusPedido | ''; busca: string; de: string; ate: string; tipo: TipoEntrega | ''; atrasados: boolean;
  ordenar: OrdemPedido; direcao: 'asc' | 'desc'; pagina: number; tamanho: number;
}

@Component({
  standalone: true, imports: [CurrencyPipe, DatePipe, RouterLink, Confirmacao],
  templateUrl: './admin-pedidos.html', styleUrl: './admin-pedidos.scss',
})
export class AdminPedidos {
  protected readonly rotulo = rotuloStatus;
  protected readonly enviavel = podeSerEnviado;
  protected readonly fechado = encerrado;
  protected readonly statusLista = STATUS_PEDIDO_LISTA;
  private readonly service = inject(PedidoService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  protected readonly tamanhos = TAMANHOS;
  protected readonly pedidos = signal<Pedido[]>([]);
  protected readonly resumo = signal<ResumoPedidos | null>(null);
  protected readonly consulta = signal<ConsultaPedidos>(lerConsulta(null));
  protected readonly total = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly loading = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');
  /** Pedido aguardando confirmação de envio no diálogo. */
  protected readonly paraEnviar = signal<Pedido | null>(null);
  protected readonly enviando = signal(false);
  protected readonly digitado = new Subject<string>();
  private readonly recarregar = new Subject<void>();
  protected hoje = hojeNaLoja();

  constructor() {
    this.digitado.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe((busca) => this.aplicar({ busca }));
    this.route.queryParamMap.pipe(
      map((params) => lerConsulta(params)),
      switchMap((c) => { this.consulta.set(c); return this.buscar(c); }),
      takeUntilDestroyed(),
    ).subscribe();
    this.recarregar.pipe(switchMap(() => this.buscar(this.consulta())), takeUntilDestroyed()).subscribe();
    this.carregarResumo();
  }

  private buscar(c: ConsultaPedidos): Observable<unknown> {
    this.loading.set(true); this.error.set(''); this.hoje = hojeNaLoja();
    return this.service.listar({
      status: c.status, nome: c.busca, de: c.de, ate: c.ate, tipoEntrega: c.tipo, atrasados: c.atrasados,
      sort: c.ordenar, dir: c.direcao, page: c.pagina - 1, pageSize: c.tamanho,
    }).pipe(
      map((r) => {
        this.pedidos.set(r.items); this.total.set(r.totalItems); this.totalPages.set(r.totalPages); this.loading.set(false);
        return r;
      }),
      catchError((e) => { this.error.set(getApiError(e)); this.loading.set(false); return EMPTY; }),
    );
  }

  private carregarResumo(): void {
    this.service.resumo().subscribe({ next: (r) => this.resumo.set(r), error: () => this.resumo.set(null) });
  }

  /** Muda filtros na URL; filtro novo volta para a primeira página. */
  protected aplicar(mudanca: Partial<ConsultaPedidos>): void {
    const c = { ...this.consulta(), ...mudanca, pagina: 'pagina' in mudanca ? mudanca.pagina! : 1 };
    void this.router.navigate([], { relativeTo: this.route, queryParams: {
      status: c.status || null, busca: c.busca.trim() || null, de: c.de || null, ate: c.ate || null, tipo: c.tipo || null,
      atrasados: c.atrasados ? 1 : null, ordenar: c.ordenar === 'dataHora' ? null : c.ordenar,
      direcao: c.direcao === 'desc' ? null : c.direcao, pagina: c.pagina > 1 ? c.pagina : null,
      tamanho: c.tamanho === 10 ? null : c.tamanho,
    } });
  }
  protected limpar(): void {
    void this.router.navigate([], { relativeTo: this.route, queryParams: {} });
  }
  protected temFiltro(): boolean {
    const c = this.consulta();
    return !!(c.status || c.busca || c.de || c.ate || c.tipo || c.atrasados);
  }
  protected irPara(pagina: number): void { this.aplicar({ pagina }); }
  protected ordenar(coluna: OrdemPedido): void {
    const atual = this.consulta();
    const direcao = atual.ordenar === coluna ? (atual.direcao === 'asc' ? 'desc' : 'asc') : coluna === 'dataHora' ? 'desc' : 'asc';
    this.aplicar({ ordenar: coluna, direcao });
  }
  protected ariaSort(coluna: OrdemPedido): string | null {
    const c = this.consulta();
    return c.ordenar === coluna ? (c.direcao === 'asc' ? 'ascending' : 'descending') : null;
  }
  protected seta(coluna: OrdemPedido): string {
    const c = this.consulta();
    return c.ordenar !== coluna ? '' : c.direcao === 'asc' ? ' ↑' : ' ↓';
  }

  protected atrasado(p: Pedido): boolean { return estaAtrasado(p, this.hoje); }
  protected quantidade(p: Pedido): number { return p.itens.reduce((s, i) => s + i.quantidade, 0); }
  protected resumoItens(p: Pedido): string {
    const primeiro = p.itens[0]?.nomeProduto ?? '';
    return p.itens.length > 1 ? `${primeiro} + ${p.itens.length - 1} produto(s)` : primeiro;
  }

  protected pedirEnvio(p: Pedido): void { this.aviso.set(''); this.paraEnviar.set(p); }
  protected cancelarEnvio(): void { if (!this.enviando()) this.paraEnviar.set(null); }
  protected confirmarEnvio(): void {
    const pedido = this.paraEnviar();
    if (!pedido || this.enviando()) return;
    this.enviando.set(true);
    this.service.marcarEnviado(pedido.id).subscribe({
      next: (atualizado) => {
        this.pedidos.update((rows) => rows.map((row) => row.id === atualizado.id ? atualizado : row));
        this.aviso.set(`Pedido #${atualizado.id} marcado como enviado.`);
        this.fecharEAtualizar();
      },
      error: (e) => {
        // 409: outro admin já marcou; recarrega a lista (que limpa o erro) e então mostra a mensagem.
        this.fecharEAtualizar();
        this.recarregar.next();
        this.error.set(getApiError(e));
      },
    });
  }
  private fecharEAtualizar(): void {
    this.enviando.set(false); this.paraEnviar.set(null); this.carregarResumo();
  }
}

export function lerConsulta(params: ParamMap | null): ConsultaPedidos {
  const texto = (chave: string) => params?.get(chave) ?? '';
  const numero = (chave: string) => Number(params?.get(chave));
  const data = (chave: string) => DATA.test(texto(chave)) ? texto(chave) : '';
  const status = texto('status');
  const tipo = texto('tipo');
  const ordenar = texto('ordenar') as OrdemPedido;
  const pagina = numero('pagina');
  const tamanho = numero('tamanho');
  return {
    status: STATUS_PEDIDO_LISTA.includes(status as StatusPedido) ? status as StatusPedido : '',
    busca: texto('busca'), de: data('de'), ate: data('ate'),
    tipo: tipo === 'NORMAL' || tipo === 'RAPIDA' ? tipo : '',
    atrasados: texto('atrasados') === '1',
    ordenar: ORDENS.includes(ordenar) ? ordenar : 'dataHora',
    direcao: texto('direcao') === 'asc' ? 'asc' : 'desc',
    pagina: Number.isInteger(pagina) && pagina > 0 ? pagina : 1,
    tamanho: TAMANHOS.includes(tamanho) ? tamanho : 10,
  };
}
