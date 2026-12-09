import { FormControl, FormGroup } from '@angular/forms';
import { forcaSenha, senhasIguais } from './senha-forca';

describe('forcaSenha', () => {
  it('abaixo de 10 caracteres e sempre muito fraca e diz quanto falta', () => {
    const r = forcaSenha('Ab1!xyz');
    expect(r.nivel).toBe(0);
    expect(r.dica).toContain('Faltam 3');
  });

  it('10 caracteres so de letras e fraca', () => {
    expect(forcaSenha('casaverdes').nivel).toBe(1);
    expect(forcaSenha('abcdefghij').nivel).toBe(0);
  });

  it('frase longa e variada e forte', () => {
    expect(forcaSenha('Meu whey de Morango 2026!').nivel).toBe(4);
  });

  it('sequencias comuns perdem pontos', () => {
    expect(forcaSenha('Senha123456!').nivel).toBeLessThanOrEqual(1);
    expect(forcaSenha('aaaaaaaaaaaa').nivel).toBe(0);
  });
});

describe('senhasIguais', () => {
  it('marca a confirmacao diferente e limpa quando corrige', () => {
    const grupo = new FormGroup({ senha: new FormControl('1234567890'), confirmacao: new FormControl('123') },
      { validators: senhasIguais('senha', 'confirmacao') });
    expect(grupo.get('confirmacao')?.hasError('diferente')).toBe(true);
    grupo.get('confirmacao')?.setValue('1234567890');
    expect(grupo.get('confirmacao')?.errors).toBeNull();
  });
});
