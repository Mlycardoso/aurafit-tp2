import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, catchError, map, switchMap, tap } from 'rxjs';
import { Pedido, PedidoService, rotuloStatus } from '../pedidos/pedido.service';

/** Lista paginada dos pedidos do cliente; a página fica na URL (?pagina=, começando em 1). */
@Component({
  standalone: true, imports: [DatePipe, CurrencyPipe, RouterLink], templateUrl: './meus-pedidos.html', styleUrl: './pedidos-cliente.scss',
})
export class MeusPedidos {
  protected readonly rotulo = rotuloStatus;
  static readonly POR_PAGINA = 10;
  private readonly service = inject(PedidoService);
  private readonly route = inject(ActivatedRoute);
  readonly pedidos = signal<Pedido[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly pagina = signal(1);
  readonly totalPaginas = signal(0);
  readonly total = signal(0);

  constructor() {
    this.route.queryParamMap.pipe(
      map((p) => Math.max(1, Number(p.get('pagina')) || 1)),
      tap((pagina) => { this.pagina.set(pagina); this.loading.set(true); this.error.set(''); }),
      switchMap((pagina) => this.service.meus(pagina - 1, MeusPedidos.POR_PAGINA).pipe(
        catchError(() => { this.error.set('Não foi possível carregar seus pedidos.'); this.loading.set(false); return EMPTY; }),
      )),
      takeUntilDestroyed(),
    ).subscribe((r) => {
      this.pedidos.set(r.items); this.totalPaginas.set(r.totalPages); this.total.set(r.totalItems); this.loading.set(false);
    });
  }

  quantidadeItens(pedido: Pedido): number {
    return pedido.itens.reduce((soma, item) => soma + item.quantidade, 0);
  }
}
