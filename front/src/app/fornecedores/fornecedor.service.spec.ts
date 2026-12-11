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

  it('envia so os filtros preenchidos', () => {
    service.listar({ q: ' Ana Maria ', uf: '', municipio: '  ', situacao: 'ativos', sort: 'produtos', dir: 'desc', page: 1, pageSize: 20 }).subscribe();
    const request = http.expectOne((r) => r.url.endsWith('/fornecedores'));
    const p = request.request.params;
    expect([p.get('q'), p.get('situacao'), p.get('sort'), p.get('dir'), p.get('page'), p.get('pageSize')])
      .toEqual(['Ana Maria', 'ativos', 'produtos', 'desc', '1', '20']);
    expect(p.has('uf')).toBe(false);
    expect(p.has('municipio')).toBe(false);
    request.flush({ items: [], page: 1, pageSize: 20, totalItems: 0, totalPages: 0 });
  });
  it('carrega todas as opcoes de 100 em 100', () => {
    let total = 0;
    service.listarOpcoes().subscribe((itens) => (total = itens.length));
    const primeira = http.expectOne((r) => r.params.get('page') === '0');
    expect(primeira.request.params.get('pageSize')).toBe('100');
    primeira.flush({ items: [{ id: 1 }], page: 0, pageSize: 100, totalItems: 2, totalPages: 2 });
    http.expectOne((r) => r.params.get('page') === '1').flush({ items: [{ id: 2 }], page: 1, pageSize: 100, totalItems: 2, totalPages: 2 });
    expect(total).toBe(2);
  });
  it('inativa e reativa pela API', () => {
    service.inativar(7).subscribe();
    const inativar = http.expectOne('http://localhost:8080/fornecedores/7/inativar');
    expect(inativar.request.method).toBe('PATCH');
    inativar.flush(null, { status: 204, statusText: 'No Content' });
    service.reativar(7).subscribe();
    const reativar = http.expectOne('http://localhost:8080/fornecedores/7/reativar');
    expect(reativar.request.method).toBe('PATCH');
    reativar.flush(null, { status: 204, statusText: 'No Content' });
  });
});
