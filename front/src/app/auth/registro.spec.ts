import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Registro } from './registro';
import { AuthService } from './auth.service';

describe('Registro', () => {
  const auth = { registrar: vi.fn(), consultarCep: vi.fn() };

  beforeEach(() => {
    auth.registrar.mockReset().mockReturnValue(of({}));
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [provideRouter([{ path: 'loja', children: [] }]), { provide: AuthService, useValue: auth }],
    });
  });

  function preencher(registro: Registro, senha: string, confirmacao = senha) {
    registro.form.patchValue({
      nome: 'Cliente Teste', email: 'cliente@exemplo.test', senha, confirmacaoSenha: confirmacao,
      telefone: '63999999999', cep: '01001000', logradouro: 'Praça da Sé', bairro: 'Sé', numero: '10',
    });
  }

  it('aceita senha de 10 caracteres e nao envia a confirmacao', () => {
    const registro = TestBed.createComponent(Registro).componentInstance;
    preencher(registro, '1234567890');
    registro.submit();
    expect(auth.registrar).toHaveBeenCalledTimes(1);
    const payload = auth.registrar.mock.calls[0][0];
    expect(payload.senha).toBe('1234567890');
    expect(JSON.stringify(payload)).not.toContain('confirmacao');
  });

  it('bloqueia senha com menos de 10 caracteres', () => {
    const registro = TestBed.createComponent(Registro).componentInstance;
    preencher(registro, '123456789');
    registro.submit();
    expect(auth.registrar).not.toHaveBeenCalled();
    expect(registro.forca().dica).toContain('Faltam 1');
  });

  it('bloqueia confirmacao diferente e mostra o aviso', () => {
    const fixture = TestBed.createComponent(Registro);
    const registro = fixture.componentInstance;
    preencher(registro, 'Meu whey de Morango 2026!', 'outra senha qualquer');
    registro.submit();
    fixture.detectChanges();
    expect(auth.registrar).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('As senhas não coincidem.');
    expect(fixture.nativeElement.textContent).toContain('Força: Forte.');
  });
});
