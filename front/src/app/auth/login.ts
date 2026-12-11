import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';
import { focarPrimeiroInvalido } from '../shared/form-erros';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './auth-page.scss',
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  readonly busy = signal(false);
  readonly error = signal('');
  private readonly formRef = viewChild<ElementRef<HTMLFormElement>>('formRef');
  private readonly alertaRef = viewChild<ElementRef<HTMLElement>>('alertaRef');
  readonly showPassword = signal(false);
  /** Chegou aqui depois de redefinir a senha pelo link do e-mail. */
  readonly senhaRedefinida = this.route.snapshot.queryParamMap.has('senhaRedefinida');
  readonly form = this.fb.nonNullable.group({ email: ['', [Validators.required, Validators.email]], senha: ['', Validators.required] });

  submit(): void {
    this.form.markAllAsTouched();
    if (this.busy()) return;
    if (this.form.invalid) { setTimeout(() => focarPrimeiroInvalido(this.formRef()?.nativeElement ?? null)); return; }
    this.busy.set(true); this.error.set('');
    const { email, senha } = this.form.getRawValue();
    this.auth.login(email.trim(), senha).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: user => {
        const target = this.route.snapshot.queryParamMap.get('returnUrl');
        const safeTarget = target?.startsWith('/') && !target.startsWith('//') ? target : null;
        void this.router.navigateByUrl(safeTarget ?? (user.roles.includes('ADMIN') ? '/admin' : '/loja'));
      },
      error: error => {
        this.error.set(error.status === 401 ? 'E-mail ou senha inválidos.' : error.status === 429 ? MUITAS_TENTATIVAS : error.status === 0 ? 'Não foi possível conectar à loja. Confira sua conexão e tente novamente.' : 'Não foi possível entrar agora. Tente novamente.');
        setTimeout(() => this.alertaRef()?.nativeElement.focus());
      },
    });
  }
}
