import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/**
 * Faixa exibida só para ADMIN na loja: avisa que é a visão de administrador e volta ao painel.
 * Com `produtoId`, oferece também "Editar no painel". Clientes nunca veem esta faixa.
 */
@Component({
  selector: 'app-admin-barra',
  standalone: true,
  imports: [RouterLink],
  template: `
    @if (auth.isAdmin()) {
      <div class="barra" role="region" aria-label="Modo administrador">
        <span>Você está vendo a loja como administrador.</span>
        @if (produtoId()) { <a [routerLink]="['/admin/produtos/editar', produtoId()]">Editar no painel</a> }
        <a routerLink="/admin">Voltar ao painel</a>
      </div>
    }
  `,
  styles: [`
    .barra { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; gap: 6px 18px;
      padding: 8px 16px; background: #1f242d; color: #e6e9ee; font-size: 13px; }
    a { display: inline-flex; align-items: center; min-height: 32px; color: #ffb3cb; font-weight: 800; }
    a:focus-visible { outline: 3px solid #deeee7; outline-offset: 2px; }
  `],
})
export class AdminBarra {
  readonly auth = inject(AuthService);
  readonly produtoId = input<number | null>(null);
}
