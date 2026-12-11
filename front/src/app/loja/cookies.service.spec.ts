import { TestBed } from '@angular/core/testing';
import { CookiesService } from './cookies.service';
import { DOCUMENT } from '@angular/common';

describe('CookiesService', () => {
  const valores = new Map<string, string>();
  const storage = { getItem: (k: string) => valores.get(k) ?? null, setItem: (k: string, v: string) => valores.set(k, v), removeItem: (k: string) => valores.delete(k), clear: () => valores.clear() };
  beforeEach(() => { valores.clear(); TestBed.configureTestingModule({ providers: [{ provide: DOCUMENT, useValue: { defaultView: { localStorage: storage } } }] }); });

  it('salva escolha essencial e expõe a decisão aos recursos futuros', () => {
    const service = TestBed.inject(CookiesService);
    expect(service.mostrarAviso()).toBe(true);
    expect(service.permiteNaoEssenciais()).toBe(false);
    service.recusarNaoEssenciais();
    expect(storage.getItem('aurafit.cookies.v1')).toBe('essenciais');
    expect(service.escolha()).toBe('essenciais');
    expect(service.mostrarAviso()).toBe(false);
  });

  it('aceita todos e permite reabrir preferências', () => {
    const service = TestBed.inject(CookiesService);
    service.aceitarTodos();
    expect(service.permiteNaoEssenciais()).toBe(true);
    expect(service.mostrarAviso()).toBe(false);
    service.reabrirPreferencias();
    expect(service.mostrarAviso()).toBe(true);
  });
});
