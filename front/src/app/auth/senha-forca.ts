import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Mesmo limite do back-end (AuthDTOs.RegistroRequest). */
export const SENHA_MINIMA = 10;
export const SENHA_MAXIMA = 128;

export interface ForcaSenha {
  /** 0 a 4; serve só de orientação, o bloqueio é o tamanho mínimo. */
  nivel: 0 | 1 | 2 | 3 | 4;
  rotulo: string;
  dica: string;
}

const ROTULOS = ['Muito fraca', 'Fraca', 'Razoável', 'Boa', 'Forte'] as const;
const COMUNS = ['123456', 'abcdef', 'qwerty', 'senha', 'password', 'aurafit', '000000', '111111'];

export function forcaSenha(senha: string): ForcaSenha {
  if (!senha) return { nivel: 0, rotulo: ROTULOS[0], dica: `Use pelo menos ${SENHA_MINIMA} caracteres.` };
  if (senha.length < SENHA_MINIMA) {
    return { nivel: 0, rotulo: ROTULOS[0], dica: `Faltam ${SENHA_MINIMA - senha.length} caracteres para o mínimo de ${SENHA_MINIMA}.` };
  }
  const tipos = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^A-Za-z0-9]/].filter((r) => r.test(senha)).length;
  let pontos = 1;
  if (senha.length >= 14) pontos++;
  if (senha.length >= 20) pontos++;
  if (tipos >= 3) pontos++;
  else if (tipos === 2) pontos += 0.5;
  const minuscula = senha.toLowerCase();
  if (COMUNS.some((c) => minuscula.includes(c)) || /^(.)\1+$/.test(senha)) pontos -= 2;
  const nivel = Math.max(0, Math.min(4, Math.floor(pontos))) as ForcaSenha['nivel'];
  const dica = nivel >= 3
    ? 'Boa escolha. Não reutilize esta senha em outros sites.'
    : 'Deixe mais longa (uma frase funciona bem) ou misture letras, números e símbolos. Evite sequências como 123456.';
  return { nivel, rotulo: ROTULOS[nivel], dica };
}

/** Validador do grupo: confirmação igual à senha. Erro no controle de confirmação. */
export function senhasIguais(campoSenha: string, campoConfirmacao: string): ValidatorFn {
  return (grupo: AbstractControl): ValidationErrors | null => {
    const confirmacao = grupo.get(campoConfirmacao);
    if (!confirmacao) return null;
    const diferente = !!confirmacao.value && confirmacao.value !== grupo.get(campoSenha)?.value;
    const erros = { ...(confirmacao.errors ?? {}) };
    if (diferente) erros['diferente'] = true;
    else delete erros['diferente'];
    confirmacao.setErrors(Object.keys(erros).length ? erros : null);
    return null;
  };
}
