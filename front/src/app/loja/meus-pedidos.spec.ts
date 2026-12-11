import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { MeusPedidos } from './meus-pedidos';
import { MeuPedido } from './meu-pedido';
import { Pedido, PedidoService } from '../pedidos/pedido.service';

const pedido = (id: number): Pedido => ({
  id, dataHora: '2026-12-09T10:00:00-03:00', status: 'PENDENTE', tipoEntrega: 'NORMAL', frete: 14.9,
  prazoEntrega: '2026-12-18', nomeCliente: 'Cliente Teste', cep: '01001000', logradouro: 'Praça da Sé', numero: '10',
  complemento: 'Apto 3', bairro: 'Sé', municipio: 'São Paulo', estado: 'SP', total: 214.9,
  itens: [
    { produtoId: 1, nomeProduto: 'Whey Teste', sku: 'WT-1', quantidade: 2, precoUnitario: 80 },
    { produtoId: 2, nomeProduto: 'Whey Dois', sku: null, quantidade: 1, precoUnitario: 40 },
  ],
});

describe('Meus pedidos', () => {
  const service = { meus: vi.fn(), buscar: vi.fn() };
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    service.meus.mockReset().mockReturnValue(of({ items: [pedido(3)], page: 1, pageSize: 10, totalItems: 11, totalPages: 2 }));
    service.buscar.mockReset().mockReturnValue(of(pedido(3)));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'loja/meus-pedidos/:id', component: MeuPedido },
          { path: 'loja/meus-pedidos', component: MeusPedidos },
        ]),
        { provide: PedidoService, useValue: service },
      ],
    });
    harness = await RouterTestingHarness.create();
  });

  const texto = () => harness.routeNativeElement?.textContent ?? '';

  it('le a pagina da URL e pede a pagina certa a API', async () => {
    await harness.navigateByUrl('/loja/meus-pedidos?pagina=2');
    expect(service.meus).toHaveBeenCalledWith(1, 10);
    expect(texto()).toContain('Página 2 de 2');
    expect(texto()).toContain('11 pedidos');
    expect(texto()).toContain('3 itens');
  });

  it('pagina invalida volta para a primeira', async () => {
    await harness.navigateByUrl('/loja/meus-pedidos?pagina=abc');
    expect(service.meus).toHaveBeenCalledWith(0, 10);
  });

  it('detalhe mostra subtotal por item, frete e total do pedido', async () => {
    await harness.navigateByUrl('/loja/meus-pedidos/3');
    expect(service.buscar).toHaveBeenCalledWith(3);
    const t = texto().replace(/\s+/g, ' ');
    expect(t).toContain('Pedido #3');
    expect(t).toMatch(/160[.,]00/);
    expect(t).toContain('Subtotal');
    expect(t).toMatch(/Subtotal\s*R\$\s*200[.,]00/);
    expect(t).toMatch(/14[.,]90/);
    expect(t).toMatch(/Total\s*R\$\s*214[.,]90/);
    expect(t).toContain('Praça da Sé, 10, Apto 3');
    expect(t).toContain('SKU WT-1');
  });

  it('mostra o status da Fase 2.6 e o desconto do cupom', async () => {
    service.meus.mockReturnValue(of({ items: [{ ...pedido(4), status: 'AGUARDANDO_PAGAMENTO' }], page: 0, pageSize: 10, totalItems: 1, totalPages: 1 }));
    await harness.navigateByUrl('/loja/meus-pedidos');
    expect(texto()).toContain('Aguardando pagamento');
    service.buscar.mockReturnValue(of({ ...pedido(4), status: 'EXPIRADO', subtotal: 200, desconto: 20, cupomCodigo: 'TESTE10', total: 194.9 }));
    await harness.navigateByUrl('/loja/meus-pedidos/4');
    const t = texto().replace(/\s+/g, ' ');
    expect(t).toContain('Expirado');
    expect(t).toMatch(/Desconto \(cupom TESTE10\)\s*−\s*R\$\s*20[.,]00/);
    expect(t).toContain('Este pedido não será enviado.');
  });

  it('pedido de outro cliente aparece como nao encontrado', async () => {
    service.buscar.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    await harness.navigateByUrl('/loja/meus-pedidos/99');
    expect(texto()).toContain('Pedido não encontrado.');
  });
});
