import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { throwError } from 'rxjs';
import { Login } from './login';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';

describe('Login', () => {
  const auth = { login: vi.fn() };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideRouter([]), { provide: AuthService, useValue: auth }],
    });
  });

  function entrar(status: number): Login {
    auth.login.mockReturnValue(throwError(() => new HttpErrorResponse({ status })));
    const login = TestBed.createComponent(Login).componentInstance;
    login.form.setValue({ email: 'cliente@exemplo.test', senha: 'qualquer-coisa' });
    login.submit();
    return login;
  }

  it('avisa para aguardar quando o limite de tentativas e atingido', () => {
    const login = entrar(429);
    expect(login.error()).toBe(MUITAS_TENTATIVAS);
    expect(login.busy()).toBe(false);
  });

  it('mantem a mensagem generica para credenciais invalidas', () => {
    expect(entrar(401).error()).toBe('E-mail ou senha inválidos.');
  });

  it("oferece o link de recuperacao de senha", () => {
    const fixture = TestBed.createComponent(Login);
    fixture.detectChanges();
    const link = (fixture.nativeElement as HTMLElement).querySelector("a[href=\"/recuperar-senha\"]");
    expect(link?.textContent).toContain("Esqueci minha senha");
  });
});
