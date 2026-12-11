import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { RecuperarSenha } from './recuperar-senha';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';

describe('RecuperarSenha', () => {
  const auth = { recuperarSenha: vi.fn() };

  beforeEach(() => {
    auth.recuperarSenha.mockReset();
    TestBed.configureTestingModule({
      imports: [RecuperarSenha],
      providers: [provideRouter([]), { provide: AuthService, useValue: auth }],
    });
  });

  it('nao envia e-mail invalido', () => {
    const tela = TestBed.createComponent(RecuperarSenha).componentInstance;
    tela.form.setValue({ email: 'nao-e-email' });
    tela.submit();
    expect(auth.recuperarSenha).not.toHaveBeenCalled();
  });

  it('mostra a mesma confirmacao para qualquer e-mail aceito', () => {
    auth.recuperarSenha.mockReturnValue(of(undefined));
    const fixture = TestBed.createComponent(RecuperarSenha);
    const tela = fixture.componentInstance;
    tela.form.setValue({ email: 'cliente@exemplo.test' });
    tela.submit();
    fixture.detectChanges();
    expect(auth.recuperarSenha).toHaveBeenCalledWith('cliente@exemplo.test');
    expect(tela.enviadoPara()).toBe('cliente@exemplo.test');
    const texto = fixture.nativeElement.textContent as string;
    expect(texto).toContain('Se houver uma conta de cliente');
    expect(texto).toContain('30 minutos');
    tela.pedirNovamente();
    expect(tela.enviadoPara()).toBe('');
  });

  it('avisa quando o limite de tentativas e atingido', () => {
    auth.recuperarSenha.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 429 })));
    const tela = TestBed.createComponent(RecuperarSenha).componentInstance;
    tela.form.setValue({ email: 'cliente@exemplo.test' });
    tela.submit();
    expect(tela.error()).toBe(MUITAS_TENTATIVAS);
    expect(tela.enviadoPara()).toBe('');
    expect(tela.busy()).toBe(false);
  });
});
