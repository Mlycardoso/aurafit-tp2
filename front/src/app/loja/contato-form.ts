import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { API_BASE_URL } from '../auth/auth.service';

/** Formulario de contato: POST /contato. A API valida e entrega ao e-mail do admin pela fila. */
@Component({
  selector: 'app-contato-form',
  standalone: true,
  imports: [ReactiveFormsModule],
  template: `
    @if (enviado()) {
      <div class="notice" role="status" tabindex="-1">Mensagem enviada. Obrigada pelo contato! Vamos responder no e-mail informado.</div>
      <button type="button" class="text-action" (click)="enviado.set(false)">Enviar outra mensagem</button>
    } @else {
      <form [formGroup]="form" (ngSubmit)="enviar()" novalidate>
        <div class="campo"><label for="c-nome">Nome</label><input id="c-nome" formControlName="nome" autocomplete="name" maxlength="80" [attr.aria-invalid]="invalido('nome')" />
          @if (invalido('nome')) { <small class="erro">Informe seu nome (2 a 80 caracteres).</small> }</div>
        <div class="campo"><label for="c-email">E-mail</label><input id="c-email" type="email" formControlName="email" autocomplete="email" maxlength="120" [attr.aria-invalid]="invalido('email')" />
          @if (invalido('email')) { <small class="erro">Informe um e-mail válido.</small> }</div>
        <div class="campo"><label for="c-assunto">Assunto</label><input id="c-assunto" formControlName="assunto" maxlength="120" [attr.aria-invalid]="invalido('assunto')" />
          @if (invalido('assunto')) { <small class="erro">Informe o assunto (3 a 120 caracteres).</small> }</div>
        <div class="campo"><label for="c-mensagem">Mensagem</label><textarea id="c-mensagem" rows="6" formControlName="mensagem" maxlength="2000" [attr.aria-invalid]="invalido('mensagem')"></textarea>
          @if (invalido('mensagem')) { <small class="erro">Escreva a mensagem (10 a 2000 caracteres).</small> }</div>
        @if (erro()) { <p class="erro" role="alert">{{ erro() }}</p> }
        <button class="primary" type="submit" [disabled]="enviando()">{{ enviando() ? 'Enviando...' : 'Enviar mensagem' }}</button>
      </form>
    }`,
  styles: [`
    form { display: grid; gap: 14px; }
    .campo { display: grid; gap: 6px; }
    label { font-size: 13px; font-weight: 700; }
    input, textarea { min-height: 46px; padding: 10px 12px; border: 1px solid var(--borda-controle, #78847d); border-radius: var(--raio-1, 6px); font: inherit; }
    .erro { color: var(--erro, #a01d38); font-size: 12px; margin: 0; }
    .primary { min-height: 48px; border: 0; border-radius: var(--raio-1, 6px); background: var(--primaria, #bc2457); color: #fff; font-weight: 750; cursor: pointer; }
    .primary:disabled { opacity: .6; cursor: wait; }
    .notice { padding: 12px 14px; border: 1px solid var(--menta-forte, #a8cdbb); border-radius: var(--raio-1, 6px); background: #f0f7f3; color: var(--sucesso, #235b45); }
    .text-action { border: 0; background: none; color: var(--primaria, #bc2457); font-weight: 700; cursor: pointer; min-height: 44px; }
  `],
})
export class ContatoForm {
  private readonly http = inject(HttpClient);
  readonly form = inject(FormBuilder).nonNullable.group({
    nome: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(80)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(120)]],
    assunto: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(120)]],
    mensagem: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(2000)]],
  });
  readonly enviando = signal(false);
  readonly enviado = signal(false);
  readonly erro = signal('');

  invalido(campo: keyof typeof this.form.controls): true | null {
    const c = this.form.controls[campo];
    return c.touched && c.invalid ? true : null;
  }

  enviar(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.enviando()) return;
    this.enviando.set(true);
    this.erro.set('');
    this.http.post(`${API_BASE_URL}/contato`, this.form.getRawValue()).subscribe({
      next: () => { this.enviando.set(false); this.enviado.set(true); this.form.reset(); },
      error: (e: HttpErrorResponse) => {
        this.enviando.set(false);
        this.erro.set(e.status === 429 ? 'Muitas mensagens em pouco tempo. Aguarde um minuto e tente de novo.'
          : e.status === 400 ? 'Confira os campos e tente de novo.' : 'Não foi possível enviar agora. Tente de novo em instantes.');
      },
    });
  }
}
