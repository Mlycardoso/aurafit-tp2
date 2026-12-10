import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';
import { SENHA_MAXIMA, SENHA_MINIMA, forcaSenha, senhasIguais } from './senha-forca';
import { focarPrimeiroInvalido } from '../shared/form-erros';

/** Formato do token gerado pela API (32 bytes em Base64 URL). */
const TOKEN = /^[A-Za-z0-9_-]{43}$/;

/**
 * Nova senha a partir do link do e-mail (/redefinir-senha#token=...). O token vem no fragmento,
 * que o navegador não envia ao servidor; ao abrir a página ele é guardado em memória e apagado da barra
 * de endereço e do histórico.
 */
@Component({ standalone: true, imports: [ReactiveFormsModule, RouterLink], templateUrl: './redefinir-senha.html', styleUrl: './auth-page.scss' })
export class RedefinirSenha implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly formRef = viewChild<ElementRef<HTMLFormElement>>('formRef');
  private readonly alertaRef = viewChild<ElementRef<HTMLElement>>('alertaRef');
  private token = '';
  readonly linkValido = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly showPassword = signal(false);
  readonly senhaMinima = SENHA_MINIMA;
  readonly form = this.fb.nonNullable.group({
    senha: ['', [Validators.required, Validators.minLength(SENHA_MINIMA), Validators.maxLength(SENHA_MAXIMA)]],
    confirmacaoSenha: ['', Validators.required],
  }, { validators: senhasIguais('senha', 'confirmacaoSenha') });
  private readonly senha = toSignal(this.form.controls.senha.valueChanges, { initialValue: '' });
  readonly forca = computed(() => forcaSenha(this.senha()));

  ngOnInit(): void {
    const fragmento = new URLSearchParams(window.location.hash.replace(/^#/, ''));
    this.token = fragmento.get('token') ?? '';
    this.linkValido.set(TOKEN.test(this.token));
    if (window.location.hash) {
      history.replaceState(history.state, '', window.location.pathname + window.location.search);
    }
  }

  erro(campo: 'senha' | 'confirmacaoSenha'): string {
    const controle = this.form.controls[campo];
    if (!controle.touched || controle.valid) return '';
    if (campo === 'confirmacaoSenha') return controle.hasError('diferente') ? 'As senhas não coincidem.' : 'Confirme a senha.';
    return `A senha precisa ter de ${SENHA_MINIMA} a ${SENHA_MAXIMA} caracteres.`;
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.busy()) return;
    if (this.form.invalid) { setTimeout(() => focarPrimeiroInvalido(this.formRef()?.nativeElement ?? null)); return; }
    this.busy.set(true); this.error.set('');
    this.auth.redefinirSenha(this.token, this.form.getRawValue().senha).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => void this.router.navigate(['/login'], { queryParams: { senhaRedefinida: 1 } }),
      error: (error) => {
        const campos: string[] = (error.error?.errors ?? []).map((e: { field?: string }) => e.field);
        if (error.status === 400 && campos.includes('token')) { this.linkValido.set(false); return; }
        this.error.set(error.status === 429 ? MUITAS_TENTATIVAS
          : error.status === 400 ? `A senha precisa ter de ${SENHA_MINIMA} a ${SENHA_MAXIMA} caracteres.`
          : error.status === 0 ? 'Não foi possível conectar à loja. Confira sua conexão e tente novamente.'
          : 'Não foi possível alterar a senha agora. Tente novamente em instantes; o link continua valendo até expirar.');
        setTimeout(() => this.alertaRef()?.nativeElement.focus());
      },
    });
  }
}
