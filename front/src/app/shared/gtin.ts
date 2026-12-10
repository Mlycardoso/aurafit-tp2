import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** GTIN (EAN-8, UPC-A, EAN-13, GTIN-14): formato e dígito verificador. O back-end repete a verificação. */
export function gtinValido(gtin: string): boolean {
  if (!/^(\d{8}|\d{12,14})$/.test(gtin)) return false;
  let soma = 0;
  for (let i = gtin.length - 2, peso = 3; i >= 0; i--, peso = 4 - peso) soma += Number(gtin[i]) * peso;
  return (10 - (soma % 10)) % 10 === Number(gtin[gtin.length - 1]);
}

/** Campo vazio é aceito (GTIN opcional). Erros: `gtinFormato` ou `gtinVerificador`. */
export const gtinValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const valor = String(control.value ?? '').trim();
  if (!valor) return null;
  if (!/^(\d{8}|\d{12,14})$/.test(valor)) return { gtinFormato: true };
  return gtinValido(valor) ? null : { gtinVerificador: true };
};
