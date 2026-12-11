import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AdminPedidos } from './admin-pedidos';
import { Pedido, PedidoService, estaAtrasado, hojeNaLoja } from '../pedidos/pedido.service';

describe('AdminPedidos', () => {
  const pedido = (id: number, extra: Partial<Pedido> = {}): Pedido => ({
    id, dataHora: '2026-01-10T12:00:00-03:00', status: 'PENDENTE', dataEnvio: null, tipoEntrega: 'NORMAL', frete: 14.9,
    prazoEntrega: '2999-01-01', nomeCliente: 'Cliente Teste ' + id, cep: '77000000', logradouro: 'Rua A', numero: '1',
    bairro: 'Centro', municipio: 'Palmas', estado: 'TO', total: 114.9,
    itens: [{ produtoId: 1, nomeProduto: 'Whey Teste', sku: 'W-1', quantidade: 2, precoUnitario: 50 },
      { produtoId: 2, nomeProduto: 'Whey Dois', sku: 'W-2', quantidade: 1, precoUnitario: 0.1 }],
    ...extra,
  });
  let service: Record<'listar' | 'resumo' | 'marcarEnviado', ReturnType<typeof vi.fn>>;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    service = {
      listar: vi.fn().mockReturnValue(of({ items: [pedido(1), pedido(2, { prazoEntrega: '2000-01-01' })], page: 0, pageSize: 10, totalPages: 3, totalItems: 25 })),
      resumo: vi.fn().mockReturnValue(of({ pendentes: 4, atrasados: 1, enviadosHoje: 2 })),
      marcarEnviado: vi.fn().mockReturnValue(of(pedido(1, { status: 'ENVIADO', dataEnvio: '2026-01-11T10:00:00-03:00' }))),
    };
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'admin/pedidos', component: AdminPedidos }]), { provide: PedidoService, useValue: service }],
    });
    harness = await RouterTestingHarness.create();
  });
  afterEach(() => vi.restoreAllMocks());

  async function abrir(url: string) {
    await harness.navigateByUrl(url, AdminPedidos);
    await harness.fixture.whenStable();
    harness.detectChanges();
    return harness.routeNativeElement as HTMLElement;
  }
  async function estabilizar() { await harness.fixture.whenStable(); harness.detectChanges(); }
  const botao = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto))!;

  it('le filtros, ordem e pagina da URL e envia para a API', async () => {
    await abrir('/admin/pedidos?status=PENDENTE&busca=ana&de=2026-01-01&ate=2026-01-31&tipo=RAPIDA&atrasados=1&ordenar=total&direcao=asc&pagina=2&tamanho=20');
    expect(service.listar).toHaveBeenLastCalledWith({ status: 'PENDENTE', nome: 'ana', de: '2026-01-01', ate: '2026-01-31',
      tipoEntrega: 'RAPIDA', atrasados: true, sort: 'total', dir: 'asc', page: 1, pageSize: 20 });
  });

  it('ignora valores fora da lista na URL', async () => {
    await abrir('/admin/pedidos?status=PAGO_PELA_METADE&tipo=DRONE&de=10/01/2026&ordenar=senha&direcao=x&pagina=-1&tamanho=1000');
    expect(service.listar).toHaveBeenLastCalledWith(expect.objectContaining({ status: '', tipoEntrega: '', de: '', sort: 'dataHora',
      dir: 'desc', page: 0, pageSize: 10 }));
  });

  it('mostra contadores, subtotal por linha e selo de atrasado', async () => {
    const el = await abrir('/admin/pedidos');
    const texto = el.textContent ?? '';
    expect(el.querySelector('.contadores')?.textContent).toMatch(/4\s*A enviar.*1\s*Atrasados.*2\s*Enviados hoje/s);
    expect(texto).toContain('Whey Teste + 1 produto(s)');
    expect(texto).toContain('3 unidade(s)');
    expect(el.querySelectorAll('.badge.late').length).toBe(1);
    expect(texto).toContain('25 pedido(s)');
  });

  it('contador de atrasados aplica o filtro na URL', async () => {
    const el = await abrir('/admin/pedidos?status=ENVIADO');
    botao(el, '1').click();
    await estabilizar();
    const url = TestBed.inject(Router).url;
    expect(url).toContain('atrasados=1');
    expect(url).not.toContain('status=');
  });

  it('ordena pelo cabecalho com aria-sort', async () => {
    const el = await abrir('/admin/pedidos');
    const th = (nome: string) => [...el.querySelectorAll('th')].find((t) => t.textContent?.includes(nome))!;
    expect(th('Data').getAttribute('aria-sort')).toBe('descending');
    (th('Entrega').querySelector('button') as HTMLButtonElement).click();
    await estabilizar();
    expect(TestBed.inject(Router).url).toContain('ordenar=prazoEntrega');
    expect(th('Entrega').getAttribute('aria-sort')).toBe('ascending');
    expect(th('Data').getAttribute('aria-sort')).toBeNull();
  });

  it('marca como enviado so depois de confirmar no dialogo', async () => {
    const el = await abrir('/admin/pedidos');
    botao(el, 'Marcar enviado').click();
    await estabilizar();
    const dialogo = el.querySelector('dialog')!;
    expect(dialogo.open || dialogo.hasAttribute('open')).toBe(true);
    expect(dialogo.textContent).toContain('pedido #1 de Cliente Teste 1');
    expect(service.marcarEnviado).not.toHaveBeenCalled();
    botao(dialogo as unknown as HTMLElement, 'Cancelar').click();
    await estabilizar();
    expect(dialogo.hasAttribute('open')).toBe(false);
    expect(service.marcarEnviado).not.toHaveBeenCalled();

    botao(el, 'Marcar enviado').click();
    await estabilizar();
    [...dialogo.querySelectorAll('button')].find((b) => b.textContent?.includes('Marcar como enviado'))!.click();
    await estabilizar();
    expect(service.marcarEnviado).toHaveBeenCalledWith(1);
    expect(el.textContent).toContain('Pedido #1 marcado como enviado.');
    expect(service.resumo).toHaveBeenCalledTimes(2);
  });

  it('mostra a mensagem da API quando outro admin ja marcou (409)', async () => {
    service.marcarEnviado.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409,
      error: { detail: 'Este pedido já foi marcado como enviado.' } })));
    const el = await abrir('/admin/pedidos');
    botao(el, 'Marcar enviado').click();
    await estabilizar();
    [...el.querySelectorAll('dialog button')].find((b) => b.textContent?.includes('Marcar como enviado'))!.dispatchEvent(new Event('click'));
    await estabilizar();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Este pedido já foi marcado como enviado.');
    expect(service.listar).toHaveBeenCalledTimes(2);
  });
});

describe('regras de data dos pedidos', () => {
  it('hoje usa o fuso de Sao Paulo', () => {
    // 02h de 10/01 em UTC ainda e 09/01 em Sao Paulo.
    expect(hojeNaLoja(new Date('2026-01-10T02:00:00Z'))).toBe('2026-01-09');
  });
  it('atrasado e pendente com prazo antes de hoje', () => {
    expect(estaAtrasado({ status: 'PENDENTE', prazoEntrega: '2026-01-08' }, '2026-01-09')).toBe(true);
    expect(estaAtrasado({ status: 'PENDENTE', prazoEntrega: '2026-01-09' }, '2026-01-09')).toBe(false);
    expect(estaAtrasado({ status: 'ENVIADO', prazoEntrega: '2026-01-01' }, '2026-01-09')).toBe(false);
    // Fase 2.6: pago conta como a enviar; aguardando pagamento e encerrados nao.
    expect(estaAtrasado({ status: 'PAGO', prazoEntrega: '2026-01-08' }, '2026-01-09')).toBe(true);
    expect(estaAtrasado({ status: 'AGUARDANDO_PAGAMENTO', prazoEntrega: '2026-01-08' }, '2026-01-09')).toBe(false);
    expect(estaAtrasado({ status: 'EXPIRADO', prazoEntrega: '2026-01-08' }, '2026-01-09')).toBe(false);
  });
});
