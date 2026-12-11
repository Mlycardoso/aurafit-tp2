import { DOCUMENT } from '@angular/common';
import { Injectable, computed, inject, signal } from '@angular/core';

export type EscolhaCookies = 'todos' | 'essenciais';
const CHAVE = 'aurafit.cookies.v1';

@Injectable({ providedIn: 'root' })
export class CookiesService {
  private readonly document = inject(DOCUMENT);
  private readonly escolhaAtual = signal<EscolhaCookies | null>(this.ler());
  readonly escolha = this.escolhaAtual.asReadonly();
  readonly mostrarAviso = computed(() => this.escolhaAtual() === null);
  readonly permiteNaoEssenciais = computed(() => this.escolhaAtual() === 'todos');

  aceitarTodos(): void { this.salvar('todos'); }
  recusarNaoEssenciais(): void { this.salvar('essenciais'); }
  reabrirPreferencias(): void { this.escolhaAtual.set(null); }

  private salvar(escolha: EscolhaCookies): void {
    try { this.document.defaultView?.localStorage.setItem(CHAVE, escolha); } catch { /* a escolha segue ativa durante esta sessao */ }
    this.escolhaAtual.set(escolha);
  }

  private ler(): EscolhaCookies | null {
    try {
      const valor = this.document.defaultView?.localStorage.getItem(CHAVE);
      return valor === 'todos' || valor === 'essenciais' ? valor : null;
    } catch { return null; }
  }
}
