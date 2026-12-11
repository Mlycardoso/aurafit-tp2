import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subscription, map, of, switchMap } from 'rxjs';

import { getApiError } from '../../shared/api-error';
import { avisoInativacao } from '../../shared/inativacao';
import { Marca } from '../marca.model';
import { MarcaService } from '../marca.service';

@Component({
  selector: 'app-marca-lista',
  imports: [RouterLink],
  templateUrl: './marca-lista.html',
})
export class MarcaLista {
  private readonly service = inject(MarcaService);

  protected readonly items = signal<Marca[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly situacao = signal<'todas' | 'ativas' | 'inativas'>('todas');
  protected readonly visiveis = computed(() => {
    const situacao = this.situacao();
    return situacao === 'todas' ? this.items() : this.items().filter((item) => item.ativo === (situacao === 'ativas'));
  });
  protected readonly alterando = signal<number | null>(null);
  private request?: Subscription;
  private filtro = '';

  constructor() {
    this.load();
  }

  ngOnDestroy(): void { this.request?.unsubscribe(); }

  protected load(nome = this.filtro): void {
    this.filtro = nome;
    this.request?.unsubscribe();
    this.loading.set(true);
    this.error.set('');
    this.request = this.service.findAll(nome).subscribe({
      next: (items) => {
        this.items.set(items);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(getApiError(error));
        this.loading.set(false);
      },
    });
  }

  protected mudarSituacao(valor: string): void {
    this.situacao.set(valor === 'ativas' || valor === 'inativas' ? valor : 'todas');
  }

  /** Inativa (com aviso de quantos produtos saem da loja) ou reativa, preservando produtos e vínculos. */
  protected alternarSituacao(item: Marca): void {
    if (this.alterando() !== null) return;
    const confirmado = item.ativo
      ? this.service.produtosAVenda(item.id).pipe(map((quantidade) => confirm(avisoInativacao('marca', item.nome, quantidade))))
      : of(true);
    this.alterando.set(item.id);
    this.error.set('');
    confirmado.pipe(
      switchMap((ok) => ok
        ? this.service.update(item.id, { nome: item.nome, descricao: item.descricao, ativo: !item.ativo }).pipe(map(() => true))
        : of(false)),
    ).subscribe({
      next: (mudou) => {
        this.alterando.set(null);
        if (mudou) this.load();
      },
      error: (error) => {
        this.error.set(getApiError(error));
        this.alterando.set(null);
      },
    });
  }

  protected remove(item: Marca): void {
    if (!confirm(`Excluir a marca "${item.nome}"?`)) return;
    this.service.delete(item.id).subscribe({
      next: () => this.load(),
      error: (error) => this.error.set(getApiError(error)),
    });
  }
}
