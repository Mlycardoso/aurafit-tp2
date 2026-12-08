import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { ProdutoLista } from './produto-lista';

describe('ProdutoLista', () => {
  let http: HttpTestingController;
  const vazio = { items: [], page: 0, pageSize: 5, totalItems: 0, totalPages: 0 };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ProdutoLista],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('filtra por situacao no servidor e volta para a primeira pagina', async () => {
    const fixture = TestBed.createComponent(ProdutoLista);
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    const primeira = http.expectOne((req) => req.url.endsWith('/produtos'));
    expect(primeira.request.params.has('situacao')).toBe(false);
    primeira.flush(vazio);
    fixture.detectChanges();

    const select = fixture.nativeElement.querySelector('.toolbar-filter select') as HTMLSelectElement;
    select.value = 'inativos';
    select.dispatchEvent(new Event('change'));
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    const filtrada = http.expectOne((req) => req.url.endsWith('/produtos'));
    expect(filtrada.request.params.get('situacao')).toBe('inativos');
    expect(filtrada.request.params.get('page')).toBe('0');
    filtrada.flush(vazio);
  });
});
