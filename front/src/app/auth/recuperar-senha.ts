import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';
import { focarPrimeiroInvalido } from '../shared/form-erros';

/** Pede o link de redefinição. A resposta é sempre a mesma, exista ou não uma conta com o e-mail. */
@Component({ standalone: true, imports: [ReactiveFormsModule, RouterLink], templateUrl: './recuperar-senha.html', styleUrl: './auth-page.scss' })
export class RecuperarSenha {
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly formRef = viewChild<ElementRef<HTMLFormElement>>('formRef');
  private readonly alertaRef = viewChild<ElementRef<HTMLElement>>('alertaRef');
  private readonly avisoRef = viewChild<ElementRef<HTMLElement>>('avisoRef');
  readonly busy = signal(false);
  readonly error = signal('');
  /** E-mail para o qual o link foi pedido (mostra a confirmação). */
  readonly enviadoPara = signal('');
  readonly form = this.fb.nonNullable.group({ email: ['', [Validators.required, Validators.email, Validators.maxLength(160)]] });

  submit(): void {
    this.form.markAllAsTouched();
    if (this.busy()) return;
    if (this.form.invalid) { setTimeout(() => focarPrimeiroInvalido(this.formRef()?.nativeElement ?? null)); return; }
    this.busy.set(true); this.error.set('');
    const email = this.form.getRawValue().email.trim();
    this.auth.recuperarSenha(email).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => { this.enviadoPara.set(email); setTimeout(() => this.avisoRef()?.nativeElement.focus()); },
      error: (error) => {
        this.error.set(error.status === 429 ? MUITAS_TENTATIVAS
          : error.status === 0 ? 'Não foi possível conectar à loja. Confira sua conexão e tente novamente.'
          : error.status === 400 ? 'Informe um e-mail válido.'
          : 'Não foi possível enviar o link agora. Tente novamente em instantes.');
        setTimeout(() => this.alertaRef()?.nativeElement.focus());
      },
    });
  }

  /** Volta ao formulário para pedir de novo ou corrigir o e-mail. */
  pedirNovamente(): void { this.enviadoPara.set(''); }
}
