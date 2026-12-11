import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AdminPedidoDetalhe } from './admin-pedido-detalhe';
import { Pedido, PedidoService } from '../pedidos/pedido.service';
import { PagamentoService } from '../pedidos/pagamento.service';

describe('AdminPedidoDetalhe', () => {
  const pedido = (extra: Partial<Pedido> = {}): Pedido => ({
    id: 7, dataHora: '2026-01-10T12:00:00-03:00', status: 'PENDENTE', dataEnvio: null, tipoEntrega: 'RAPIDA', frete: 29.9,
    prazoEntrega: '2000-01-01', nomeCliente: 'Cliente Teste', cep: '77000000', logradouro: 'Rua A', numero: '10', complemento: 'Casa 2',
    bairro: 'Centro', municipio: 'Palmas', estado: 'TO', total: 129.9,
    itens: [{ produtoId: 1, nomeProduto: 'Whey Teste', sku: 'W-1', quantidade: 2, precoUnitario: 50 }],
    ...extra,
  });
  let service: Record<'buscar' | 'marcarEnviado', ReturnType<typeof vi.fn>>;
  let pagamentos: Record<'situacao' | 'reembolsar', ReturnType<typeof vi.fn>>;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    service = {
      buscar: vi.fn().mockReturnValue(of(pedido())),
      marcarEnviado: vi.fn().mockReturnValue(of(pedido({ status: 'ENVIADO', dataEnvio: '2026-01-11T09:30:00-03:00' }))),
    };
    pagamentos = {
      situacao: vi.fn().mockReturnValue(of({ pedidoId: 7, statusPedido: 'PAGO', total: 129.9, reservaExpiraEm: null,
        tentativasRestantes: 0, demonstracao: true, pagamento: null })),
      reembolsar: vi.fn().mockReturnValue(of({ pedidoId: 7, statusPedido: 'CANCELADO', total: 129.9, reservaExpiraEm: null,
        tentativasRestantes: 0, demonstracao: true, pagamento: null })),
    };
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'admin/pedidos/:id', component: AdminPedidoDetalhe }]),
        { provide: PedidoService, useValue: service }, { provide: PagamentoService, useValue: pagamentos }],
    });
    harness = await RouterTestingHarness.create();
  });

  async function abrir(url = '/admin/pedidos/7') {
    await harness.navigateByUrl(url, AdminPedidoDetalhe);
    await harness.fixture.whenStable();
    harness.detectChanges();
    return harness.routeNativeElement as HTMLElement;
  }
  async function estabilizar() { await harness.fixture.whenStable(); harness.detectChanges(); }

  it('mostra itens com subtotal, frete, total, endereco e atraso', async () => {
    const el = await abrir();
    const texto = el.textContent!.replace(/\s+/g, ' ');
    expect(service.buscar).toHaveBeenCalledWith(7);
    expect(texto).toContain('Pedido #7');
    expect(texto).toContain('W-1');
    expect(texto).toMatch(/Subtotal\s*R\$\s*100[.,]00/);
    expect(texto).toMatch(/Frete \(rápida\)\s*R\$\s*29[.,]90/);
    expect(texto).toMatch(/Total\s*R\$\s*129[.,]90/);
    expect(texto).toContain('Rua A, 10, Casa 2');
    expect(texto).toContain('CEP 77000-000');
    expect(texto).toContain('Atrasado');
    expect(texto).toContain('nenhuma cobrança');
  });

  it('marca como enviado apos confirmar e mostra a data na linha do tempo', async () => {
    const el = await abrir();
    [...el.querySelectorAll('.header-actions button')].find((b) => b.textContent?.includes('Marcar'))!.dispatchEvent(new Event('click'));
    await estabilizar();
    expect(service.marcarEnviado).not.toHaveBeenCalled();
    [...el.querySelectorAll('dialog button')].find((b) => b.textContent?.includes('Marcar como enviado'))!.dispatchEvent(new Event('click'));
    await estabilizar();
    expect(service.marcarEnviado).toHaveBeenCalledWith(7);
    const texto = el.textContent!;
    expect(texto).toContain('11/01/2026 09:30');
    expect(texto).not.toContain('Atrasado');
    expect(el.querySelector('.header-actions')?.textContent).not.toContain('Marcar');
  });

  it('envio antigo sem data mostra aviso na linha do tempo', async () => {
    service.buscar.mockReturnValue(of(pedido({ status: 'ENVIADO', dataEnvio: null })));
    const el = await abrir();
    expect(el.textContent).toContain('Data não registrada');
  });

  it('404 mostra pedido nao encontrado', async () => {
    service.buscar.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    const el = await abrir('/admin/pedidos/999');
    expect(el.textContent).toContain('Pedido não encontrado');
  });

  it('pede confirmação antes de reembolsar pedido pago', async () => {
    service.buscar.mockReturnValue(of(pedido({ status: 'PAGO' })));
    const el = await abrir();
    el.querySelector<HTMLButtonElement>('.header-actions button:last-child')!.click();
    await estabilizar();
    expect(pagamentos.reembolsar).not.toHaveBeenCalled();
    [...el.querySelectorAll<HTMLButtonElement>('dialog button')].find((b) => b.textContent?.includes('Reembolsar'))!.click();
    await estabilizar();
    expect(pagamentos.reembolsar).toHaveBeenCalledWith(7);
    expect(el.textContent).toContain('Reembolso confirmado pelo gateway');
  });
});
