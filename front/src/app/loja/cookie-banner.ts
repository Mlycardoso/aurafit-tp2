import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CookiesService } from './cookies.service';

@Component({
  selector: 'app-cookie-banner',
  standalone: true,
  imports: [RouterLink],
  styleUrl: './cookie-banner.scss',
  template: `
    @if (cookies.mostrarAviso()) {
      <section class="cookies" role="region" aria-label="Preferências de cookies" tabindex="-1">
        <div class="texto">
          <strong>Preferências de cookies</strong>
          <p>Usamos apenas o necessário para a loja e o pagamento. Você pode aceitar ou recusar cookies não essenciais.</p>
          <a routerLink="/loja/privacidade">Leia a política de privacidade</a>
        </div>
        <div class="acoes">
          <button type="button" (click)="cookies.aceitarTodos()">Aceitar</button>
          <button type="button" (click)="cookies.recusarNaoEssenciais()">Recusar não essenciais</button>
        </div>
      </section>
    }
  `,
})
export class CookieBanner {
  protected readonly cookies = inject(CookiesService);
}
