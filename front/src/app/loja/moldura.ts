import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { LojaState } from './loja-state';
import { SelecaoComparador } from './ferramentas';
import { CookieBanner } from './cookie-banner';
import { CookiesService } from './cookies.service';

/**
 * Cabecalho e rodape da loja para as paginas que nao sao a vitrine (calculadora, comparador,
 * conta, pedidos e institucionais). Usa as mesmas classes do loja.scss, para ficar igual a vitrine.
 */
@Component({
  selector: 'app-moldura-loja',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, CookieBanner],
  styleUrl: './loja.scss',
  template: `
    <div class="shop">
      <a class="skip" href="#conteudo">Ir para o conteúdo</a>
      <div class="announcement">Um universo de sabores. Só whey protein.</div>
      <header class="store-header">
        <a class="store-brand" routerLink="/loja" aria-label="AuraFit, início"
          ><img src="/logo-aurafit.png" alt="" /><span>AuraFit<small>WHEY, DO SEU JEITO.</small></span></a
        >
        <form class="store-search" role="search" (submit)="$event.preventDefault(); buscar(busca.value)"
          ><img src="/icons/search.svg" alt="" /><input #busca aria-label="Buscar whey" placeholder="Qual whey combina com você?" maxlength="80" type="search"
        /></form>
        <div class="header-actions">
          @if (auth.isAuthenticated()) {
            <a class="icon-btn" [routerLink]="auth.roles().includes('CLIENTE') ? '/loja/conta' : '/admin'" title="Conta"
              ><img src="/icons/user-round.svg" alt="" /><span>Conta</span></a
            >
            @if (auth.roles().includes('CLIENTE')) { <a class="text-link" routerLink="/loja/meus-pedidos">Meus pedidos</a> }
            <button type="button" class="account-action" (click)="sair()">Sair</button>
          } @else {
            <a class="icon-btn" routerLink="/login" title="Entrar na conta"><img src="/icons/user-round.svg" alt="" /><span>Conta</span></a>
          }
          <a class="icon-btn" routerLink="/loja/favoritos" title="Favoritos"><img src="/icons/heart.svg" alt="" /><span>Favoritos</span></a>
          <a class="icon-btn cart-link" routerLink="/loja/carrinho" title="Carrinho"
            [attr.aria-label]="'Carrinho, ' + state.count() + (state.count() === 1 ? ' item' : ' itens')"
            ><img src="/icons/shopping-bag.svg" alt="" /><span>Carrinho</span>@if (state.count()) {<b class="badge">{{ state.count() }}</b>}</a
          >
        </div>
      </header>
      <nav class="types" aria-label="Seções da loja">
        <a class="tool-link" routerLink="/loja">Todos os wheys</a>
        <a class="tool-link" routerLink="/loja/calculadora" routerLinkActive="chosen">Calculadora</a>
        <a class="tool-link" routerLink="/loja/comparar" routerLinkActive="chosen">Comparador@if (comparar.ids().length) { ({{ comparar.ids().length }}) }</a>
      </nav>
      <div id="conteudo" tabindex="-1"><router-outlet /></div>
      <footer>
        <div>
          <a class="footer-brand" routerLink="/loja">AuraFit<span>.</span></a>
          <p>Whey protein, do seu jeito.</p>
          <button class="cookie-pref" type="button" (click)="cookies.reabrirPreferencias()">Preferências de cookies</button>
        </div>
        <div>
          <strong>Explore</strong><a routerLink="/loja">Todos os wheys</a><a routerLink="/loja/favoritos">Seus favoritos</a><a routerLink="/loja/carrinho">Seu carrinho</a>
        </div>
        <nav aria-label="Ajuda">
          <strong>Ajuda</strong><a routerLink="/loja/faq">Perguntas frequentes</a><a routerLink="/loja/trocas">Trocas e devoluções</a><a routerLink="/loja/contato">Contato</a><a routerLink="/loja/termos">Termos de uso</a><a routerLink="/loja/privacidade">Privacidade</a>
        </nav>
        <div>
          <strong>Essencialmente whey.</strong>
          <p>Uma loja inteiramente dedicada<br />ao seu próximo scoop.</p>
        </div>
        <small class="footer-bottom">AuraFit · Imagens de embalagens sem foto cadastrada são ilustrativas.</small>
      </footer>
      <app-cookie-banner />
    </div>
  `,
})
export class MolduraLoja {
  protected readonly auth = inject(AuthService);
  protected readonly state = inject(LojaState);
  protected readonly comparar = inject(SelecaoComparador);
  protected readonly cookies = inject(CookiesService);
  private readonly router = inject(Router);

  protected buscar(texto: string): void {
    const busca = texto.trim();
    this.router.navigate(['/loja'], { queryParams: busca ? { busca } : {} });
  }

  protected sair(): void {
    this.auth.logout().subscribe(() => this.router.navigate(['/loja']));
  }
}
