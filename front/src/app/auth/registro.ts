import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';
import { SENHA_MAXIMA, SENHA_MINIMA, forcaSenha, senhasIguais } from './senha-forca';

@Component({ standalone: true, imports: [ReactiveFormsModule, RouterLink], templateUrl: './registro.html', styleUrl: './auth-page.scss' })
export class Registro {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly form = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    senha: ['', [Validators.required, Validators.minLength(SENHA_MINIMA), Validators.maxLength(SENHA_MAXIMA)]],
    confirmacaoSenha: ['', Validators.required],
    telefone: ['', [Validators.required, Validators.pattern(/^[0-9]{10,11}$/)]],
    cep: ['', [Validators.required, Validators.pattern(/^[0-9]{8}$/)]],
    logradouro: ['', Validators.required], bairro: ['', Validators.required], numero: ['', Validators.required], complemento: [''],
  }, { validators: senhasIguais('senha', 'confirmacaoSenha') });
  readonly senhaMinima = SENHA_MINIMA;
  readonly showPassword = signal(false);
  private readonly senha = toSignal(this.form.controls.senha.valueChanges, { initialValue: '' });
  readonly forca = computed(() => forcaSenha(this.senha()));

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) return;
    this.busy.set(true); this.error.set('');
    const value = this.form.getRawValue();
    const payload = { senha: value.senha, cliente: { nome: value.nome.trim(), email: value.email.trim(), telefone: value.telefone,
      cep: value.cep, logradouro: value.logradouro.trim(), bairro: value.bairro.trim(), numero: value.numero.trim(),
      complemento: value.complemento || null, telefones: [value.telefone], ativo: true } };
    this.auth.registrar(payload).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => void this.router.navigate(['/loja']),
      error: error => this.error.set(error.status === 409 ? 'Este e-mail já possui uma conta.' : error.status === 429 ? MUITAS_TENTATIVAS : error.status === 0 ? 'Não foi possível conectar à loja. Tente novamente.' : 'Confira os dados informados e tente novamente.'),
    });
  }
}
