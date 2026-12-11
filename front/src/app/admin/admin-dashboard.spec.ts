import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AdminDashboard } from './admin-dashboard';
import { DashboardAdmin, DashboardService } from './dashboard.service';

describe('AdminDashboard', () => {
  let service: { buscar: ReturnType<typeof vi.fn> };
  const dados: DashboardAdmin = {
    pedidosHoje: 1, vendasHoje: 120, pedidosMes: 3, vendasMes: 360, ticketMedioMes: 120,
    aEnviar: 2, aguardandoPagamento: 1, canceladosOuExpiradosMes: 1,
    estoqueBaixo: [{ id: 2, nome: 'Whey Teste', sku: 'W-2', estoque: 4 }], semPeso: [],
    ultimosPedidos: [{ id: 9, dataHora: '2026-12-11T10:00:00-03:00', nomeCliente: 'Cliente Teste', status: 'PAGO', total: 120 }],
  };
  beforeEach(() => {
    service = { buscar: vi.fn().mockReturnValue(of(dados)) };
    TestBed.configureTestingModule({ imports: [AdminDashboard], providers: [provideRouter([]), { provide: DashboardService, useValue: service }] });
  });

  it('mostra indicadores, últimos pedidos e atalhos', () => {
    const fixture = TestBed.createComponent(AdminDashboard);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(service.buscar).toHaveBeenCalledOnce();
    expect(el.textContent).toContain('Vendas hoje');
    expect(el.textContent).toContain('Whey Teste');
    expect(el.querySelector('a[href="/admin/pedidos/9"]')?.textContent).toContain('Pedido #9');
    expect(el.querySelector('a[href="/admin/produtos/novo"]')?.textContent).toContain('Novo produto');
  });

  it('apresenta estado vazio e permite recuperar erro', () => {
    service.buscar.mockReturnValueOnce(of({ ...dados, ultimosPedidos: [], estoqueBaixo: [] }));
    const fixture = TestBed.createComponent(AdminDashboard);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Ainda não há pedidos.');
    service.buscar.mockReturnValueOnce(throwError(() => new Error('indisponível')));
    (fixture.componentInstance as unknown as { carregar(): void }).carregar();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Não foi possível carregar a visão geral');
  });
});
