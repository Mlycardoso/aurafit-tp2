import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PagamentoService } from './pagamento.service';

describe('PagamentoService', () => {
  let service: PagamentoService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(PagamentoService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envia so token, bandeira e ultimos digitos do cartao', () => {
    service.pagar(7, { metodo: 'CARTAO', cartao: { token: 'tok-teste', bandeira: 'visa', ultimosDigitos: '1234', parcelas: 1 } } as never).subscribe();
    const req = http.expectOne((r) => r.url.endsWith('/pedidos/7/pagamentos'));
    expect(req.request.method).toBe('POST');
    expect(JSON.stringify(req.request.body)).not.toMatch(/numero|cvv|validade/i);
    req.flush({});
  });

  it('verifica e cancela pelo pedido', () => {
    service.verificar(3).subscribe();
    http.expectOne((r) => r.url.endsWith('/pedidos/3/pagamento/verificar')).flush({});
    service.cancelar(3).subscribe();
    http.expectOne((r) => r.url.endsWith('/pedidos/3/cancelar')).flush({});
  });
});
