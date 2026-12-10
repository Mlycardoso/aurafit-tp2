import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { MinhaConta } from './minha-conta';
import { ContaService } from './conta.service';
import { AuthService } from '../auth/auth.service';

describe('MinhaConta', () => {
  const cadastro = {
    id: 7, nome: 'Cliente Teste', email: 'cliente@exemplo.test', telefone: '63999999999', cep: '01001000',
    logradouro: 'Praça da Sé', bairro: 'Sé', numero: '10', complemento: null,
    municipio: { nome: 'São Paulo', estado: { sigla: 'SP' } },
  };
  const conta = { dados: vi.fn(), atualizar: vi.fn(), trocarSenha: vi.fn() };
  const auth = { consultarCep: vi.fn(), carregarUsuario: vi.fn() };

  beforeEach(() => {
    conta.dados.mockReset().mockReturnValue(of(cadastro));
    conta.atualizar.mockReset().mockImplementation((p) => of({ ...cadastro, ...p }));
    conta.trocarSenha.mockReset().mockReturnValue(of(undefined));
    auth.consultarCep.mockReset().mockReturnValue(of({ cep: '20040002', logradouro: 'Rua da Assembleia', bairro: 'Centro', municipio: 'Rio de Janeiro', uf: 'RJ' }));
    auth.carregarUsuario.mockReset().mockReturnValue(of({}));
    TestBed.configureTestingModule({
      imports: [MinhaConta],
      providers: [provideRouter([]), { provide: ContaService, useValue: conta }, { provide: AuthService, useValue: auth }],
    });
  });

  it('carrega os dados sem consultar o cep de novo e salva sem enviar e-mail', () => {
    const fixture = TestBed.createComponent(MinhaConta);
    const tela = fixture.componentInstance;
    fixture.detectChanges();
    expect(auth.consultarCep).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('cliente@exemplo.test');
    expect(fixture.nativeElement.textContent).not.toContain('ainda não está disponível');
    tela.dados.patchValue({ numero: '200' });
    tela.salvarDados();
    const payload = conta.atualizar.mock.calls[0][0];
    expect(payload.numero).toBe('200');
    expect(payload).not.toHaveProperty('email');
    expect(tela.dadosMsg()).toContain('Dados salvos');
    expect(auth.carregarUsuario).toHaveBeenCalled();
  });

  it('cep novo preenche o endereco antes de salvar', () => {
    const tela = TestBed.createComponent(MinhaConta).componentInstance;
    tela.dados.controls.cep.setValue('20040002');
    expect(tela.dados.controls.logradouro.value).toBe('Rua da Assembleia');
    expect(tela.cidade()).toBe('Rio de Janeiro / RJ');
    tela.salvarDados();
    expect(conta.atualizar.mock.calls[0][0].cep).toBe('20040002');
  });

  it('salvar com 503 mostra a mensagem da API, mantem os dados e oferece tentar novamente', () => {
    conta.atualizar.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503, error: { detail: 'Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.' } })));
    const fixture = TestBed.createComponent(MinhaConta);
    const tela = fixture.componentInstance;
    fixture.detectChanges();
    tela.dados.patchValue({ numero: '321' });
    tela.salvarDados();
    fixture.detectChanges();
    expect(tela.dadosErro()).toBe('Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.');
    expect(tela.dados.controls.numero.value).toBe('321');
    const botao = [...fixture.nativeElement.querySelectorAll('.alert button')].find((b: HTMLButtonElement) => b.textContent.includes('Tentar novamente')) as HTMLButtonElement;
    botao.click();
    expect(conta.atualizar).toHaveBeenCalledTimes(2);
    expect(conta.atualizar.mock.calls[1][0].numero).toBe('321');
    expect(tela.dadosMsg()).toContain('Dados salvos');
  });

  it('cep fora do ar avisa com a mensagem da API e salvar consulta de novo', () => {
    auth.consultarCep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503, error: { detail: 'Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.' } })));
    const tela = TestBed.createComponent(MinhaConta).componentInstance;
    tela.dados.controls.cep.setValue('20040002');
    tela.dados.patchValue({ logradouro: 'Rua digitada', bairro: 'Centro' });
    expect(tela.cepErro()).toBe('Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.');
    tela.salvarDados();
    expect(auth.consultarCep).toHaveBeenCalledTimes(2);
    expect(conta.atualizar).toHaveBeenCalledTimes(1);
    expect(conta.atualizar.mock.calls[0][0].logradouro).toBe('Rua digitada');
  });

  it('senha atual incorreta aparece no campo', () => {
    conta.trocarSenha.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { errors: [{ field: 'senhaAtual', message: 'Senha atual incorreta.' }] },
    })));
    const tela = TestBed.createComponent(MinhaConta).componentInstance;
    tela.senha.setValue({ senhaAtual: 'errada-123', novaSenha: 'Nova senha 2026!', confirmacao: 'Nova senha 2026!' });
    tela.trocarSenha();
    expect(tela.erroSenha('senhaAtual')).toBe('Senha atual incorreta.');
  });

  it('nao envia nova senha curta ou diferente da confirmacao e limpa o formulario ao trocar', () => {
    const tela = TestBed.createComponent(MinhaConta).componentInstance;
    tela.senha.setValue({ senhaAtual: 'Senha atual 1', novaSenha: 'curta', confirmacao: 'curta' });
    tela.trocarSenha();
    tela.senha.setValue({ senhaAtual: 'Senha atual 1', novaSenha: 'Nova senha 2026!', confirmacao: 'outra coisa' });
    tela.trocarSenha();
    expect(conta.trocarSenha).not.toHaveBeenCalled();
    tela.senha.setValue({ senhaAtual: 'Senha atual 1', novaSenha: 'Nova senha 2026!', confirmacao: 'Nova senha 2026!' });
    tela.trocarSenha();
    expect(conta.trocarSenha).toHaveBeenCalledWith('Senha atual 1', 'Nova senha 2026!');
    expect(tela.senha.getRawValue().novaSenha).toBe('');
    expect(tela.senhaMsg()).toContain('Senha alterada');
  });
});
