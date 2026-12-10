import { Component, ElementRef, effect, input, output, viewChild } from '@angular/core';

let sequencia = 0;

/**
 * Confirmacao acessivel no lugar de confirm(): <dialog> modal nativo (foco preso no dialogo, Esc cancela,
 * foco volta ao botao que abriu). O foco inicial vai para "Cancelar", a opcao segura.
 */
@Component({
  selector: 'app-confirmacao',
  template: `
    <dialog #dialogo class="confirmacao" [attr.aria-labelledby]="id + '-titulo'" [attr.aria-describedby]="id + '-texto'"
      (cancel)="$event.preventDefault(); cancelar.emit()">
      <h2 [id]="id + '-titulo'">{{ titulo() }}</h2>
      <p [id]="id + '-texto'">{{ mensagem() }}</p>
      <div class="acoes">
        <button type="button" class="btn btn-secondary" (click)="cancelar.emit()">{{ textoCancelar() }}</button>
        <button type="button" class="btn btn-primary" [disabled]="ocupado()" (click)="confirmar.emit()">
          {{ ocupado() ? 'Aguarde...' : textoConfirmar() }}</button>
      </div>
    </dialog>`,
  styles: `
    .confirmacao { max-width: min(440px, calc(100vw - 32px)); padding: 24px; border: 0; border-radius: 10px;
      box-shadow: 0 18px 50px #14192240; color: #20242d; }
    .confirmacao::backdrop { background: #14192266; }
    h2 { margin: 0 0 10px; font-size: 18px; }
    p { margin: 0 0 22px; color: #49515f; line-height: 1.5; }
    .acoes { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 10px; }
  `,
})
export class Confirmacao {
  readonly aberto = input(false);
  readonly titulo = input.required<string>();
  readonly mensagem = input.required<string>();
  readonly textoConfirmar = input('Confirmar');
  readonly textoCancelar = input('Cancelar');
  readonly ocupado = input(false);
  readonly confirmar = output<void>();
  readonly cancelar = output<void>();
  protected readonly id = 'confirmacao-' + ++sequencia;
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  constructor() {
    effect(() => {
      const el = this.dialogo().nativeElement;
      if (this.aberto() && !el.open) {
        // jsdom (testes) nao implementa showModal.
        if (typeof el.showModal === 'function') el.showModal(); else el.setAttribute('open', '');
      } else if (!this.aberto() && el.open) {
        if (typeof el.close === 'function') el.close(); else el.removeAttribute('open');
      }
    });
  }
}
