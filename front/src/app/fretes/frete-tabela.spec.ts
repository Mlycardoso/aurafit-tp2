import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localePt from '@angular/common/locales/pt';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { FaixaFrete } from './frete.model';
import { FreteService } from './frete.service';
import { FreteTabela } from './frete-tabela';

describe('FreteTabela', () => {
  const nacional: FaixaFrete = { id: 1, uf: null, pesoMinG: 0, pesoMaxG: 1000000, tipoEntrega: 'NORMAL', valor: 14.9, diasUteis: 7, ativo: true };
  const sp: FaixaFrete = { id: 2, uf: 'SP', pesoMinG: 0, pesoMaxG: 1000, tipoEntrega: 'RAPIDA', valor: 9.9, diasUteis: 1, ativo: false };
  let service: Record<'tabela' | 'config' | 'criar' | 'alterar' | 'excluir' | 'salvarConfig', ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    service = {
      tabela: vi.fn().mockReturnValue(of({ faixas: [nacional, sp], avisos: ['2 produtos ativos estão sem peso e não podem ser vendidos. Cadastre o peso em Produtos.'], produtosSemPeso: 2 })),
      config: vi.fn().mockReturnValue(of({ gratisAPartirDe: null, gratisTipoEntrega: 'NORMAL' })),
      criar: vi.fn().mockReturnValue(of({ ...sp, id: 3 })),
      alterar: vi.fn().mockReturnValue(of(sp)),
      excluir: vi.fn().mockReturnValue(of(undefined)),
      salvarConfig: vi.fn().mockImplementation((c) => of(c)),
    };
    registerLocaleData(localePt);
    TestBed.configureTestingModule({ providers: [provideRouter([]), { provide: FreteService, useValue: service },
      { provide: LOCALE_ID, useValue: 'pt-BR' }] });
  });

  async function abrir() {
    const fixture = TestBed.createComponent(FreteTabela);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }
  const botao = (el: HTMLElement, texto: string) =>
    [...el.querySelectorAll('button')].find((b) => (b.textContent?.trim() ?? '').startsWith(texto) || b.getAttribute('aria-label')?.startsWith(texto))!;
  function digitar(el: HTMLElement, id: string, valor: string) {
    const campo = el.querySelector<HTMLInputElement | HTMLSelectElement>('#' + id)!;
    campo.value = valor;
    campo.dispatchEvent(new Event(campo.tagName === 'SELECT' ? 'change' : 'input'));
  }

  it('mostra as faixas, a região nacional e os avisos com link para Produtos', async () => {
    const { el } = await abrir();
    const linhas = [...el.querySelectorAll('tbody tr')].map((tr) =>
      [...tr.querySelectorAll('td')].map((td) => td.textContent?.replace(/\s+/g, ' ').trim()).slice(0, 6));
    expect(linhas[0]).toEqual(['Todo o Brasil', 'Normal', '0 g a 1.000.000 g', expect.stringMatching(/^R\$\s14,90$/), '7 dias úteis', 'Ativa']);
    expect(linhas[1]).toEqual(['SP', 'Rápida', '0 g a 1.000 g', expect.stringMatching(/^R\$\s9,90$/), '1 dia útil', 'Inativa']);
    expect(el.querySelector('.avisos-frete')?.textContent).toContain('sem peso');
    expect(el.querySelector('.avisos-frete a')?.getAttribute('href')).toBe('/admin/produtos');
  });

  it('cria faixa nacional mandando uf null e recarrega a tabela', async () => {
    const { fixture, el } = await abrir();
    botao(el, 'Nova faixa').click();
    fixture.detectChanges();
    digitar(el, 'tipoEntrega', 'RAPIDA');
    digitar(el, 'pesoMinG', '0');
    digitar(el, 'pesoMaxG', '5000');
    digitar(el, 'valor', '19.9');
    digitar(el, 'diasUteis', '3');
    botao(el, 'Salvar faixa').click();
    fixture.detectChanges();
    expect(service.criar).toHaveBeenCalledWith({ uf: null, tipoEntrega: 'RAPIDA', pesoMinG: 0, pesoMaxG: 5000, valor: 19.9, diasUteis: 3, ativo: true });
    expect(service.tabela).toHaveBeenCalledTimes(2);
    expect(el.textContent).toContain('Faixa de frete criada.');
    expect(el.querySelector('#pesoMaxG')).toBeNull();
  });

  it('não envia peso final menor que o inicial e mostra a sobreposição recusada pela API', async () => {
    const { fixture, el } = await abrir();
    botao(el, 'Editar faixa Rápida de SP').click();
    fixture.detectChanges();
    expect((el.querySelector('#uf') as HTMLSelectElement).value).toBe('SP');
    digitar(el, 'pesoMinG', '2000');
    botao(el, 'Salvar faixa').click();
    fixture.detectChanges();
    expect(service.alterar).not.toHaveBeenCalled();
    expect(el.textContent).toContain('O peso final deve ser maior ou igual ao peso inicial.');

    service.alterar.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409,
      error: { detail: 'Já existe uma faixa ativa de 0 g a 500 g para a entrega Rápida em SP.' } })));
    digitar(el, 'pesoMinG', '0');
    botao(el, 'Salvar faixa').click();
    fixture.detectChanges();
    expect(service.alterar).toHaveBeenCalledWith(2, expect.objectContaining({ uf: 'SP', pesoMinG: 0, pesoMaxG: 1000, ativo: false }));
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Já existe uma faixa ativa');
    expect(el.querySelector('#pesoMaxG')).not.toBeNull();
  });

  it('exclui só depois de confirmar', async () => {
    const { fixture, el } = await abrir();
    botao(el, 'Excluir faixa Normal de Todo o Brasil').click();
    fixture.detectChanges();
    expect(service.excluir).not.toHaveBeenCalled();
    expect(el.querySelector('dialog')?.textContent).toContain('Pedidos já feitos não mudam');
    [...el.querySelectorAll('dialog button')].find((b) => b.textContent?.trim() === 'Excluir')!.dispatchEvent(new Event('click'));
    fixture.detectChanges();
    expect(service.excluir).toHaveBeenCalledWith(1);
    expect(el.textContent).toContain('Faixa de frete excluída.');
  });

  it('liga o frete grátis só com valor e desliga mandando null', async () => {
    const { fixture, el } = await abrir();
    const ligar = el.querySelector<HTMLInputElement>('#gratisLigado')!;
    ligar.click();
    fixture.detectChanges();
    botao(el, 'Salvar frete grátis').click();
    fixture.detectChanges();
    expect(service.salvarConfig).not.toHaveBeenCalled();
    expect(el.textContent).toContain('Informe o valor mínimo dos produtos para o frete grátis.');

    digitar(el, 'gratisAPartirDe', '299.9');
    digitar(el, 'gratisTipoEntrega', 'RAPIDA');
    botao(el, 'Salvar frete grátis').click();
    fixture.detectChanges();
    expect(service.salvarConfig).toHaveBeenLastCalledWith({ gratisAPartirDe: 299.9, gratisTipoEntrega: 'RAPIDA' });

    el.querySelector<HTMLInputElement>('#gratisLigado')!.click();
    fixture.detectChanges();
    botao(el, 'Salvar frete grátis').click();
    fixture.detectChanges();
    expect(service.salvarConfig).toHaveBeenLastCalledWith({ gratisAPartirDe: null, gratisTipoEntrega: 'RAPIDA' });
    expect(el.textContent).toContain('Frete grátis desligado.');
  });

  it('falha na carga não mostra formulários e permite tentar de novo', async () => {
    service.tabela.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })));
    const { fixture, el } = await abrir();
    expect(el.querySelector('#gratisLigado')).toBeNull();
    expect(botao(el, 'Nova faixa')).toBeUndefined();
    botao(el, 'Tentar de novo').click();
    fixture.detectChanges();
    expect(el.querySelectorAll('tbody tr').length).toBe(2);
  });
});
