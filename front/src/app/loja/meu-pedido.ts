import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, catchError, map, switchMap, tap } from 'rxjs';
import { Pedido, PedidoService, rotuloStatus } from '../pedidos/pedido.service';
import { PagamentoPedido } from './pagamento-pedido';

/** Detalhe de um pedido do cliente (GET /pedidos/{id}; pedido de outro cliente responde 404). */
@Component({
  standalone: true, imports: [DatePipe, CurrencyPipe, RouterLink, PagamentoPedido], templateUrl: './meu-pedido.html', styleUrl: './pedidos-cliente.scss',
})
export class MeuPedido {
  protected readonly rotulo = rotuloStatus;
  protected situacaoEntrega(status: Pedido['status']): string {
    if (status === 'ENVIADO') return 'Pedido enviado.';
    if (status === 'AGUARDANDO_PAGAMENTO') return 'Aguardando pagamento.';
    if (status === 'PAGO' || status === 'PENDENTE') return 'Aguardando envio.';
    return 'Este pedido não será enviado.';
  }
  private readonly service = inject(PedidoService);
  private readonly route = inject(ActivatedRoute);
  readonly pedido = signal<Pedido | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  /** Soma dos itens pelo preço guardado no pedido (snapshot), sem o frete. */
  readonly subtotal = computed(() => (this.pedido()?.itens ?? []).reduce((s, i) => s + i.quantidade * i.precoUnitario, 0));

  /** Recarrega o pedido depois que o pagamento muda de situacao. */
  protected recarregar(id: number): void {
    this.service.buscar(id).subscribe({ next: (p) => this.pedido.set(p), error: () => undefined });
  }

  constructor() {
    this.route.paramMap.pipe(
      map((p) => Number(p.get('id'))),
      tap(() => { this.loading.set(true); this.error.set(''); this.pedido.set(null); }),
      switchMap((id) => this.service.buscar(id).pipe(catchError((e: HttpErrorResponse) => {
        this.error.set(e.status === 404 ? 'Pedido não encontrado.' : 'Não foi possível carregar o pedido.');
        this.loading.set(false);
        return EMPTY;
      }))),
      takeUntilDestroyed(),
    ).subscribe((p) => { this.pedido.set(p); this.loading.set(false); });
  }
}
