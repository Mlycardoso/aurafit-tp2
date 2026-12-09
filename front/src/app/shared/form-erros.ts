import { HttpErrorResponse } from '@angular/common/http';

/**
 * Erros por campo do problem+json da API ({ errors: [{ field, message }] }).
 * `apelidos` traduz o nome do campo da API para o controle do formulario (ex.: telefones -> telefone).
 */
export function errosPorCampo(error: unknown, apelidos: Record<string, string> = {}): Record<string, string> {
  if (!(error instanceof HttpErrorResponse)) return {};
  const lista: { field?: string; message?: string }[] = error.error?.errors ?? [];
  const erros: Record<string, string> = {};
  for (const { field, message } of lista) {
    if (!field || !message) continue;
    const campo = apelidos[field] ?? field;
    erros[campo] ??= message;
  }
  return erros;
}

/** Leva o foco ao primeiro campo invalido do formulario (ou ao alerta, se nao houver campo). */
export function focarPrimeiroInvalido(form: HTMLElement | null, alerta?: HTMLElement | null): void {
  const campo = form?.querySelector<HTMLElement>('input.ng-invalid, select.ng-invalid, textarea.ng-invalid, [aria-invalid="true"]');
  (campo ?? alerta)?.focus();
}
