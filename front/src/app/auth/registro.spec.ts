import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Registro } from './registro';
import { AuthService } from './auth.service';

describe('Registro', () => {
  const auth = { registrar: vi.fn(), consultarCep: vi.fn() };
  const SE = { cep: '01001000', logradouro: 'Praça da Sé', bairro: 'Sé', municipio: 'São Paulo', uf: 'SP' };

  beforeEach(() => {
    auth.registrar.mockReset().mockReturnValue(of({}));
    auth.consultarCep.mockReset().mockReturnValue(of(SE));
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [provideRouter([{ path: 'loja', children: [] }]), { provide: AuthService, useValue: auth }],
    });
  });

  function preencher(registro: Registro, senha: string, confirmacao = senha, cep = '01001000') {
    registro.form.patchValue({
      nome: 'Cliente Teste', email: 'cliente@exemplo.test', senha, confirmacaoSenha: confirmacao,
      telefone: '63999999999', cep, numero: '10',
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
    expect(registro.erro('senha')).toContain('de 10 a 128');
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

  it('cep valido preenche logradouro, bairro e cidade', () => {
    const fixture = TestBed.createComponent(Registro);
    const registro = fixture.componentInstance;
    registro.form.controls.cep.setValue('01001000');
    fixture.detectChanges();
    expect(auth.consultarCep).toHaveBeenCalledWith('01001000');
    expect(registro.form.controls.logradouro.value).toBe('Praça da Sé');
    expect(registro.form.controls.bairro.value).toBe('Sé');
    expect(fixture.nativeElement.querySelector('#cep-status').textContent).toContain('São Paulo / SP');
  });

  it('cep inexistente avisa, limpa o endereco e bloqueia o envio', () => {
    auth.consultarCep.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 400 })));
    const registro = TestBed.createComponent(Registro).componentInstance;
    preencher(registro, '1234567890', '1234567890', '99999999');
    registro.form.patchValue({ logradouro: 'Rua digitada', bairro: 'Centro' });
    registro.submit();
    expect(registro.cepErro()).toBe('CEP não encontrado. Confira os números.');
    expect(auth.registrar).not.toHaveBeenCalled();
  });

  it('cep indisponivel permite tentar de novo', () => {
    auth.consultarCep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })));
    const registro = TestBed.createComponent(Registro).componentInstance;
    registro.form.controls.cep.setValue('01001000');
    expect(registro.cepErro()).toContain('Não foi possível confirmar o CEP agora');
    registro.consultarCep();
    expect(registro.cepConfirmado()).toBe('01001000');
  });

  it('ao enviar com o cep ainda nao confirmado consulta de novo e mantem os dados', () => {
    auth.consultarCep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })));
    const registro = TestBed.createComponent(Registro).componentInstance;
    preencher(registro, '1234567890');
    expect(registro.cepErro()).toContain('Não foi possível confirmar o CEP agora');
    registro.form.patchValue({ logradouro: 'Rua digitada', bairro: 'Bairro digitado' });
    registro.submit();
    expect(auth.consultarCep).toHaveBeenCalledTimes(2);
    expect(auth.registrar).toHaveBeenCalledTimes(1);
    expect(auth.registrar.mock.calls[0][0].cliente.logradouro).toBe('Rua digitada');
    expect(registro.form.controls.nome.value).toBe('Cliente Teste');
  });

  it('cadastro com 503 mostra a mensagem da API, mantem os dados e oferece tentar novamente', () => {
    auth.registrar.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503, error: { detail: 'Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.' } })));
    const fixture = TestBed.createComponent(Registro);
    const registro = fixture.componentInstance;
    preencher(registro, '1234567890');
    registro.submit();
    fixture.detectChanges();
    expect(registro.error()).toBe('Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.');
    expect(registro.form.controls.email.value).toBe('cliente@exemplo.test');
    expect(registro.form.controls.senha.value).toBe('1234567890');
    const botao = [...fixture.nativeElement.querySelectorAll('.alert button')].find((b: HTMLButtonElement) => b.textContent.includes('Tentar novamente')) as HTMLButtonElement;
    expect(botao).toBeTruthy();
    botao.click();
    expect(auth.registrar).toHaveBeenCalledTimes(2);
    expect(registro.error()).toBe('');
  });

  it('consulta de CEP com 429 usa a mensagem de indisponibilidade e mantem os campos', () => {
    auth.consultarCep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 429 })));
    const fixture = TestBed.createComponent(Registro);
    const registro = fixture.componentInstance;
    registro.form.controls.cep.setValue('01001000');
    registro.form.patchValue({ logradouro: 'Rua digitada', bairro: 'Centro' });
    expect(registro.cepErro()).toContain('Seus dados foram mantidos');
    expect(registro.form.controls.logradouro.value).toBe('Rua digitada');
  });

  it('mostra no campo o erro devolvido pela API', () => {
    auth.registrar.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { errors: [{ field: 'telefones', message: 'Telefone inválido.' }] },
    })));
    const fixture = TestBed.createComponent(Registro);
    const registro = fixture.componentInstance;
    preencher(registro, '1234567890');
    registro.submit();
    fixture.detectChanges();
    expect(registro.error()).toBe('Corrija os campos destacados.');
    const telefone = fixture.nativeElement.querySelector('#telefone') as HTMLInputElement;
    expect(telefone.getAttribute('aria-invalid')).toBe('true');
    expect(fixture.nativeElement.querySelector('#telefone-erro').textContent).toContain('Telefone inválido.');
  });
});
