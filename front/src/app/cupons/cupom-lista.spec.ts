import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localePt from '@angular/common/locales/pt';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { Cupom } from './cupom.model';
import { CupomService } from './cupom.service';
import { CupomLista, dataBr } from './cupom-lista';

describe('CupomLista', () => {
  const pct: Cupom = { id: 1, codigo: 'BEMVINDO10', descricao: 'Primeira compra', tipo: 'PERCENTUAL', valor: 10, valorMinimo: null,
    validoDe: '2026-12-01', validoAte: '2026-12-31', limiteTotal: 100, limitePorCliente: 1, ativo: true,
    usosReservados: 2, usosConfirmados: 5, situacao: 'VALENDO' };
  const fixo: Cupom = { id: 2, codigo: 'MENOS20', descricao: null, tipo: 'VALOR_FIXO', valor: 20, valorMinimo: 150,
    validoDe: null, validoAte: null, limiteTotal: null, limitePorCliente: null, ativo: false,
    usosReservados: 0, usosConfirmados: 0, situacao: 'INATIVO' };
  let service: Record<'listar' | 'criar' | 'alterar' | 'excluir', ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    service = {
      listar: vi.fn().mockReturnValue(of([pct, fixo])),
      criar: vi.fn().mockReturnValue(of({ ...fixo, id: 3 })),
      alterar: vi.fn().mockReturnValue(of(pct)),
      excluir: vi.fn().mockReturnValue(of(undefined)),
    };
    registerLocaleData(localePt);
    TestBed.configureTestingModule({ providers: [{ provide: CupomService, useValue: service }, { provide: LOCALE_ID, useValue: 'pt-BR' }] });
  });

  async function abrir() {
    const fixture = TestBed.createComponent(CupomLista);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }
  const botao = (el: HTMLElement, texto: string) =>
    [...el.querySelectorAll('button')].find((b) => (b.textContent?.trim() ?? '').startsWith(texto) || b.getAttribute('aria-label') === texto)!;
  function digitar(el: HTMLElement, id: string, valor: string) {
    const campo = el.querySelector<HTMLInputElement | HTMLSelectElement>('#' + id)!;
    campo.value = valor;
    campo.dispatchEvent(new Event(campo.tagName === 'SELECT' ? 'change' : 'input'));
  }
  const texto = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim() ?? '';

  it('formata data sem depender do fuso', () => {
    expect(dataBr('2026-12-01')).toBe('01/12/2026');
    expect(dataBr(null)).toBe('');
  });

  it('lista desconto, validade, usos e situação; cupom usado não pode ser excluído', async () => {
    const { el } = await abrir();
    const [l1, l2] = [...el.querySelectorAll('tbody tr')];
    expect(texto(l1)).toContain('BEMVINDO10 Primeira compra');
    expect(texto(l1)).toContain('10%');
    expect(texto(l1)).toContain('01/12/2026 a 31/12/2026');
    expect(texto(l1.querySelectorAll('td')[3])).toMatch(/^5 de 100 \+ 2 aguardando pagamento\s*1 por cliente$/);
    expect(texto(l2)).toMatch(/R\$\s20,00 a partir de R\$\s150,00/);
    expect(texto(l2)).toContain('Sem prazo');
    expect(texto(l2)).toContain('Inativo');
    expect(botao(el, 'Excluir cupom BEMVINDO10').disabled).toBe(true);
    expect(botao(el, 'Excluir cupom MENOS20').disabled).toBe(false);
  });

  it('cria cupom em maiúsculas e exige mínimo maior que o desconto em reais', async () => {
    const { fixture, el } = await abrir();
    botao(el, 'Novo cupom').click();
    fixture.detectChanges();
    digitar(el, 'codigo', ' natal20 ');
    digitar(el, 'tipo', 'VALOR_FIXO');
    digitar(el, 'valor', '20');
    digitar(el, 'valorMinimo', '20');
    botao(el, 'Salvar cupom').click();
    fixture.detectChanges();
    expect(service.criar).not.toHaveBeenCalled();
    expect(el.textContent).toContain('informe um valor mínimo de compra maior que o desconto');

    digitar(el, 'valorMinimo', '100');
    digitar(el, 'validoAte', '2026-12-25');
    botao(el, 'Salvar cupom').click();
    fixture.detectChanges();
    expect(service.criar).toHaveBeenCalledWith({ codigo: 'NATAL20', descricao: null, tipo: 'VALOR_FIXO', valor: 20, valorMinimo: 100,
      validoDe: null, validoAte: '2026-12-25', limiteTotal: null, limitePorCliente: 1, ativo: true });
    expect(el.textContent).toContain('Cupom criado.');
    expect(service.listar).toHaveBeenCalledTimes(2);
  });

  it('na edição de cupom usado o código fica travado e o 409 da API aparece', async () => {
    service.alterar.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409,
      error: { detail: 'Este cupom já foi usado em pedidos: o código não pode mudar.' } })));
    const { fixture, el } = await abrir();
    botao(el, 'Editar cupom BEMVINDO10').click();
    fixture.detectChanges();
    expect(el.querySelector<HTMLInputElement>('#codigo')!.readOnly).toBe(true);
    expect(el.querySelector<HTMLInputElement>('#validoDe')!.value).toBe('2026-12-01');
    botao(el, 'Salvar cupom').click();
    fixture.detectChanges();
    expect(service.alterar).toHaveBeenCalledWith(1, expect.objectContaining({ codigo: 'BEMVINDO10', valor: 10, limiteTotal: 100 }));
    expect(texto(el.querySelector('.form-panel [role="alert"]'))).toContain('o código não pode mudar');
  });

  it('exclui cupom sem uso depois de confirmar', async () => {
    const { fixture, el } = await abrir();
    botao(el, 'Excluir cupom MENOS20').click();
    fixture.detectChanges();
    expect(service.excluir).not.toHaveBeenCalled();
    [...el.querySelectorAll('dialog button')].find((b) => b.textContent?.trim() === 'Excluir')!.dispatchEvent(new Event('click'));
    fixture.detectChanges();
    expect(service.excluir).toHaveBeenCalledWith(2);
    expect(el.textContent).toContain('Cupom excluído.');
  });
});
