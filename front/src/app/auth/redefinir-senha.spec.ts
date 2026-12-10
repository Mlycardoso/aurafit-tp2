import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { RedefinirSenha } from './redefinir-senha';
import { AuthService } from './auth.service';

const TOKEN = 'a'.repeat(40) + 'B_-';
const SENHA = 'Senha nova bem longa 2026';

describe('RedefinirSenha', () => {
  const auth = { redefinirSenha: vi.fn() };

  beforeEach(() => {
    auth.redefinirSenha.mockReset();
    TestBed.configureTestingModule({
      imports: [RedefinirSenha],
      providers: [provideRouter([]), { provide: AuthService, useValue: auth }],
    });
  });

  afterEach(() => history.replaceState(null, '', '/'));

  function abrir(hash: string): RedefinirSenha {
    history.replaceState(null, '', '/redefinir-senha' + hash);
    const fixture = TestBed.createComponent(RedefinirSenha);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('le o token do fragmento e o apaga da barra de endereco', () => {
    const tela = abrir('#token=' + TOKEN);
    expect(tela.linkValido()).toBe(true);
    expect(window.location.hash).toBe('');
    expect(window.location.href).not.toContain(TOKEN);
  });

  it('link sem token ou com token malformado mostra a opcao de pedir outro', () => {
    expect(abrir('').linkValido()).toBe(false);
    expect(abrir('#token=curto').linkValido()).toBe(false);
  });

  it('exige senhas iguais e com o tamanho minimo', () => {
    const tela = abrir('#token=' + TOKEN);
    tela.form.setValue({ senha: 'curta', confirmacaoSenha: 'curta' });
    tela.submit();
    expect(tela.erro('senha')).toContain('10');
    tela.form.setValue({ senha: SENHA, confirmacaoSenha: SENHA + 'x' });
    tela.submit();
    expect(tela.erro('confirmacaoSenha')).toBe('As senhas não coincidem.');
    expect(auth.redefinirSenha).not.toHaveBeenCalled();
  });

  it('envia o token e a senha e volta ao login com aviso', () => {
    auth.redefinirSenha.mockReturnValue(of(undefined));
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const tela = abrir('#token=' + TOKEN);
    tela.form.setValue({ senha: SENHA, confirmacaoSenha: SENHA });
    tela.submit();
    expect(auth.redefinirSenha).toHaveBeenCalledWith(TOKEN, SENHA);
    expect(navegar).toHaveBeenCalledWith(['/login'], { queryParams: { senhaRedefinida: 1 } });
  });

  it('token recusado pela API (usado ou expirado) troca para a tela de link invalido', () => {
    auth.redefinirSenha.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { errors: [{ field: 'token', message: 'Este link de redefinição é inválido ou expirou. Peça um novo.' }] },
    })));
    const tela = abrir('#token=' + TOKEN);
    tela.form.setValue({ senha: SENHA, confirmacaoSenha: SENHA });
    tela.submit();
    expect(tela.linkValido()).toBe(false);
  });

  it('falha do servico mantem o formulario e avisa que o link continua valendo', () => {
    auth.redefinirSenha.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 502 })));
    const tela = abrir('#token=' + TOKEN);
    tela.form.setValue({ senha: SENHA, confirmacaoSenha: SENHA });
    tela.submit();
    expect(tela.linkValido()).toBe(true);
    expect(tela.error()).toContain('o link continua valendo');
    expect(tela.busy()).toBe(false);
  });
});
