import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, DestroyRef, ElementRef, computed, effect, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, interval } from 'rxjs';
import {
  CartaoTeste, ConfigPagamento, FormaPagamento, PagamentoService, PagarRequest, STATUS_PAGAMENTO, SituacaoPagamento,
} from '../pedidos/pagamento.service';
import { getApiError } from '../shared/api-error';

/** Script do Mercado Pago (SDK JS v2), so com o gateway real: serve so para tokenizar o cartao. */
const SDK_MP = 'https://sdk.mercadopago.com/js/v2';
declare global { interface Window { MercadoPago?: new (chave: string, opcoes?: object) => { bricks(): MpBricks } } }
interface MpBricks { create(tipo: string, container: string, opcoes: object): Promise<{ unmount(): void }> }

function carregarSdk(): Promise<void> {
  if (window.MercadoPago) return Promise.resolve();
  return new Promise((ok, falha) => {
    const s = document.createElement('script');
    s.src = SDK_MP; s.async = true;
    s.onload = () => ok(); s.onerror = () => falha(new Error('sdk'));
    document.head.appendChild(s);
  });
}

/**
 * Pagamento de um pedido aguardando pagamento: Pix (QR, copia-e-cola e "verificar"), cartao e boleto.
 * O status mostrado e sempre o que a API devolve do gateway. No modo demonstracao, so cartoes de teste.
 */
@Component({
  selector: 'app-pagamento-pedido',
  standalone: true,
  imports: [CurrencyPipe, DatePipe],
  templateUrl: './pagamento-pedido.html',
  styleUrl: './pagamento-pedido.scss',
})
export class PagamentoPedido {
  private readonly api = inject(PagamentoService);
  private readonly destroyRef = inject(DestroyRef);
  readonly pedidoId = input.required<number>();
  /** Avisa a tela quando o pedido sai de "aguardando pagamento" (pago, recusado, cancelado...). */
  readonly mudou = output<SituacaoPagamento>();

  protected readonly config = signal<ConfigPagamento | null>(null);
  protected readonly situacao = signal<SituacaoPagamento | null>(null);
  protected readonly forma = signal<FormaPagamento>('PIX');
  protected readonly enviando = signal(false);
  protected readonly erro = signal('');
  protected readonly copiado = signal(false);
  protected readonly cpf = signal('');
  protected readonly cartaoTeste = signal<CartaoTeste | null>(null);
  protected readonly titular = signal('APRO');
  protected readonly parcelas = signal(1);
  protected readonly brickPronto = signal(false);
  protected readonly rotulo = STATUS_PAGAMENTO;
  private readonly brick = viewChild<ElementRef<HTMLDivElement>>('brick');
  private brickInstancia: { unmount(): void } | null = null;
  /** QR do Pix: o Mercado Pago so manda na resposta da criacao (a API nao grava a imagem). */
  private readonly qr = signal<string | null>(null);

  protected readonly pagamento = computed(() => this.situacao()?.pagamento ?? null);
  protected readonly emAberto = computed(() => ['PROCESSANDO', 'PENDENTE'].includes(this.pagamento()?.status ?? ''));
  protected readonly aguardando = computed(() => this.situacao()?.statusPedido === 'AGUARDANDO_PAGAMENTO');
  protected readonly podePagar = computed(() => this.aguardando() && !this.emAberto() && (this.situacao()?.tentativasRestantes ?? 0) > 0);
  protected readonly qrImagem = computed(() => this.pagamento()?.pixQrBase64 ?? this.qr());
  protected readonly listaParcelas = computed(() => Array.from({ length: this.config()?.maxParcelas ?? 1 }, (_, i) => i + 1));

  constructor() {
    effect(() => { const id = this.pedidoId(); if (id) this.carregar(id); });
    // Pix e cartao em analise: consulta a cada 5 s enquanto estiver em aberto.
    interval(5000).pipe(takeUntilDestroyed()).subscribe(() => {
      if (this.emAberto() && !this.enviando()) this.verificar(true);
    });
    // Mercado Pago: monta o Card Payment Brick quando o cartao for escolhido.
    effect(() => {
      const cfg = this.config();
      if (this.forma() === 'CARTAO' && this.podePagar() && cfg && !cfg.demonstracao && cfg.publicKey && this.brick()) void this.montarBrick(cfg);
      else this.desmontarBrick();
    });
    this.destroyRef.onDestroy(() => this.desmontarBrick());
  }

  private carregar(id: number): void {
    this.api.config().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (c) => { this.config.set(c); this.cartaoTeste.set(c.cartoesTeste[0] ?? null); },
      error: (e) => this.erro.set(getApiError(e)),
    });
    this.api.situacao(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (s) => this.atualizar(s), error: (e) => this.erro.set(getApiError(e)),
    });
  }

  private atualizar(s: SituacaoPagamento): void {
    const antes = this.situacao()?.statusPedido;
    this.situacao.set(s);
    if (s.pagamento?.forma) this.forma.set(s.pagamento.forma);
    if (s.pagamento?.pixQrBase64) this.qr.set(s.pagamento.pixQrBase64);
    if (antes && antes !== s.statusPedido) this.mudou.emit(s);
  }

  protected pagar(extra: Partial<PagarRequest> = {}): void {
    if (this.enviando()) return;
    const forma = this.forma();
    let request: PagarRequest = { forma, ...extra };
    if (forma === 'BOLETO') {
      const cpf = this.cpf().replace(/\D/g, '');
      if (cpf && cpf.length !== 11) { this.erro.set('Informe os 11 números do CPF.'); return; }
      request = { forma, ...(cpf ? { cpf } : {}) };
    }
    if (forma === 'CARTAO' && !request.cartao) {
      const c = this.cartaoTeste();
      if (!c) return;
      // Demonstracao: o numero do cartao de teste fica no navegador; so bandeira e final vao para a API.
      request.cartao = { token: 'demo-' + crypto.randomUUID(), bandeira: c.bandeira, ultimos4: c.numero.replace(/\D/g, '').slice(-4),
        parcelas: this.parcelas(), titular: this.titular() };
    }
    this.enviando.set(true); this.erro.set('');
    this.api.pagar(this.pedidoId(), request).pipe(finalize(() => this.enviando.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (s) => this.atualizar(s), error: (e) => { this.erro.set(getApiError(e)); this.recarregar(); } });
  }

  protected verificar(silencioso = false): void {
    this.api.verificar(this.pedidoId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (s) => this.atualizar(s), error: (e) => { if (!silencioso) this.erro.set(getApiError(e)); },
    });
  }

  protected cancelar(): void {
    if (this.enviando()) return;
    this.enviando.set(true); this.erro.set('');
    this.api.cancelar(this.pedidoId()).pipe(finalize(() => this.enviando.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (s) => this.atualizar(s), error: (e) => { this.erro.set(getApiError(e)); this.recarregar(); } });
  }

  protected async copiar(texto: string): Promise<void> {
    try { await navigator.clipboard.writeText(texto); this.copiado.set(true); setTimeout(() => this.copiado.set(false), 2500); }
    catch { this.erro.set('Não foi possível copiar. Selecione o código e copie manualmente.'); }
  }

  protected escolherCartao(numero: string): void {
    this.cartaoTeste.set(this.config()?.cartoesTeste.find((c) => c.numero === numero) ?? null);
  }

  private recarregar(): void {
    this.api.situacao(this.pedidoId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: (s) => this.atualizar(s) });
  }

  private async montarBrick(cfg: ConfigPagamento): Promise<void> {
    if (this.brickInstancia) return;
    try {
      await carregarSdk();
      const mp = new window.MercadoPago!(cfg.publicKey!, { locale: 'pt-BR' });
      this.brickInstancia = await mp.bricks().create('cardPayment', 'cardPaymentBrick', {
        initialization: { amount: this.situacao()?.total ?? 0 },
        customization: { paymentMethods: { maxInstallments: cfg.maxParcelas }, visual: { style: { theme: 'default' } } },
        callbacks: {
          onReady: () => this.brickPronto.set(true),
          onError: () => this.erro.set('Não foi possível carregar o formulário do cartão. Tente de novo.'),
          // So o token, a bandeira, o final e as parcelas saem daqui; numero e CVV ficam com o Mercado Pago.
          onSubmit: (dados: { token: string; payment_method_id: string; installments: number },
            extra?: { lastFourDigits?: string }) => new Promise<void>((ok) => {
            this.pagar({ cartao: { token: dados.token, bandeira: dados.payment_method_id,
              ultimos4: extra?.lastFourDigits ?? '0000', parcelas: dados.installments } });
            ok();
          }),
        },
      });
    } catch {
      this.erro.set('Não foi possível carregar o pagamento com cartão. Use Pix ou boleto, ou tente de novo.');
    }
  }

  private desmontarBrick(): void {
    this.brickInstancia?.unmount(); this.brickInstancia = null; this.brickPronto.set(false);
  }
}
