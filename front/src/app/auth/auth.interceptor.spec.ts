import { TestBed } from '@angular/core/testing';
import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { throwError } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { API_BASE_URL, AuthService } from './auth.service';

describe('authInterceptor', () => {
  const auth = { accessToken: vi.fn(() => 'token-antigo'), refresh: vi.fn(), limparSessao: vi.fn() };
  const router = { navigate: vi.fn(), url: '/loja/meus-pedidos' };
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    auth.refresh.mockReset(); auth.limparSessao.mockReset(); router.navigate.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(),
        { provide: AuthService, useValue: auth }, { provide: Router, useValue: router },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  function chamarComErro401(): { erro?: HttpErrorResponse } {
    const resultado: { erro?: HttpErrorResponse } = {};
    http.get(`${API_BASE_URL}/pedidos/meus`).subscribe({ error: (e) => (resultado.erro = e) });
    backend.expectOne(`${API_BASE_URL}/pedidos/meus`).flush(null, { status: 401, statusText: 'Unauthorized' });
    return resultado;
  }

  it('limite de renovacoes (429) nao encerra a sessao', () => {
    auth.refresh.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 429 })));
    const resultado = chamarComErro401();
    expect(resultado.erro?.status).toBe(429);
    expect(auth.limparSessao).not.toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('refresh recusado (401) encerra a sessao e leva ao login', () => {
    auth.refresh.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    chamarComErro401();
    expect(auth.limparSessao).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/loja/meus-pedidos' } });
  });
});
