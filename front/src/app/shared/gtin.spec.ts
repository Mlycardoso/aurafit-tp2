import { FormControl } from '@angular/forms';
import { gtinValido, gtinValidator } from './gtin';

describe('GTIN', () => {
  it('aceita EAN-8, UPC-A, EAN-13 e GTIN-14 com dígito correto', () => {
    for (const g of ['96385074', '036000291452', '2000000000008', '12000000000005']) expect(gtinValido(g)).toBe(true);
  });

  it('recusa dígito errado, tamanho inválido e letras', () => {
    for (const g of ['2000000000009', '12345', '12345678901', '123456789012345', '20000000000O8']) expect(gtinValido(g)).toBe(false);
  });

  it('validator aceita vazio e separa formato de verificador', () => {
    expect(gtinValidator(new FormControl(''))).toBeNull();
    expect(gtinValidator(new FormControl('123'))).toEqual({ gtinFormato: true });
    expect(gtinValidator(new FormControl('2000000000009'))).toEqual({ gtinVerificador: true });
    expect(gtinValidator(new FormControl('2000000000008'))).toBeNull();
  });
});
