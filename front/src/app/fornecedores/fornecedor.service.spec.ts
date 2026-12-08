import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { FornecedorService } from './fornecedor.service';

describe('FornecedorService', () => {
  let service: FornecedorService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(FornecedorService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('envia filtro e pagina para a rota de nome', () => {
    service.listar(' Ana Maria ', 1).subscribe();
    const request = http.expectOne(r => r.url.endsWith('/fornecedores/nome/Ana%20Maria'));
    expect(request.request.params.get('page')).toBe('1');
    request.flush({items: [], page: 1, pageSize: 10, totalItems: 0, totalPages: 0});
  });
  it('lista todos quando o filtro esta vazio', () => {
    service.listar(' ', 0).subscribe();
    const request = http.expectOne(r => r.url.endsWith('/fornecedores'));
    request.flush({items: [], page: 0, pageSize: 10, totalItems: 0, totalPages: 0});
  });
  it('inativa o fornecedor pela API', () => {
    service.inativar(7).subscribe();
    const request = http.expectOne('http://localhost:8080/fornecedores/7/inativar');
    expect(request.request.method).toBe('PATCH');
    request.flush(null, {status: 204, statusText: 'No Content'});
  });
});
