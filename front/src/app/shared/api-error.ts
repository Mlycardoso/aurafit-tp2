import { HttpErrorResponse } from '@angular/common/http';

export function getApiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'Não foi possível conectar ao servidor. Verifique se o back-end está em execução.';
    if (error.status === 404) return 'Registro não encontrado. Volte à listagem e tente novamente.';
    const fieldError = error.error?.errors?.[0]?.message;
    return fieldError ?? error.error?.detail ?? 'Não foi possível concluir a operação.';
  }
  return 'Não foi possível concluir a operação.';
}

/** Texto padrão do 503 da consulta de CEP (a API manda o mesmo em `detail`). */
export const CEP_INDISPONIVEL = 'Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.';

/** Mensagem da consulta de CEP: 400 = não encontrado; 503 = serviço de CEP fora do ar (texto da API). */
export function erroConsultaCep(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 400) return 'CEP não encontrado. Confira os números.';
    if (error.status === 503) return error.error?.detail ?? CEP_INDISPONIVEL;
    if (error.status === 429) return CEP_INDISPONIVEL;
  }
  return 'Não foi possível consultar o CEP agora. Tente novamente.';
}
