import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subscription, finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from './auth.service';
import { SENHA_MAXIMA, SENHA_MINIMA, forcaSenha, senhasIguais } from './senha-forca';
import { errosPorCampo, focarPrimeiroInvalido } from '../shared/form-erros';
import { CEP_INDISPONIVEL, erroConsultaCep } from '../shared/api-error';

/** Mensagem do navegador para cada campo (a API repete a validação). */
const MENSAGENS: Record<string, string> = {
  nome: 'Informe seu nome completo.',
  email: 'Informe um e-mail válido.',
  senha: `A senha precisa ter de ${SENHA_MINIMA} a ${SENHA_MAXIMA} caracteres.`,
  confirmacaoSenha: 'Confirme a senha.',
  telefone: 'Informe o telefone com DDD, só números (10 ou 11 dígitos).',
  cep: 'Informe o CEP com 8 dígitos.',
  logradouro: 'Informe o logradouro.',
  bairro: 'Informe o bairro.',
  numero: 'Informe o número (ou "s/n").',
};

@Component({ standalone: true, imports: [ReactiveFormsModule, RouterLink], templateUrl: './registro.html', styleUrl: './auth-page.scss' })
export class Registro {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly formRef = viewChild<ElementRef<HTMLFormElement>>('formRef');
  private readonly alertaRef = viewChild<ElementRef<HTMLElement>>('alertaRef');
  readonly busy = signal(false);
  readonly error = signal('');
  /** Erros devolvidos pela API, por campo do formulário. */
  readonly errosApi = signal<Record<string, string>>({});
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

  /** CEP confirmado pela API; o cadastro só é enviado com o endereço confirmado. */
  readonly cepConfirmado = signal('');
  readonly cidade = signal('');
  readonly consultandoCep = signal(false);
  readonly cepErro = signal('');
  /** 503 ao salvar (CEP não confirmado agora): o alerta oferece "Tentar novamente" sem perder o que foi digitado. */
  readonly podeTentarDeNovo = signal(false);
  private consultaCep?: Subscription;

  constructor() {
    this.form.controls.cep.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      this.consultaCep?.unsubscribe();
      this.consultandoCep.set(false); this.cepConfirmado.set(''); this.cidade.set(''); this.cepErro.set('');
      this.form.patchValue({ logradouro: '', bairro: '' });
      if (this.form.controls.cep.valid) this.consultarCep();
    });
    // Ao editar um campo, o erro antigo da API daquele campo some.
    this.form.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      const erros = this.errosApi();
      const restantes = Object.fromEntries(Object.entries(erros).filter(([campo]) => !this.form.get(campo)?.dirty));
      if (Object.keys(restantes).length !== Object.keys(erros).length) this.errosApi.set(restantes);
    });
  }

  /** Confirma o CEP na API; `depois` roda só se confirmar (usado para continuar o envio). */
  consultarCep(depois?: () => void): void {
    const cep = this.form.controls.cep.value;
    this.consultaCep?.unsubscribe();
    this.consultandoCep.set(true); this.cepErro.set('');
    this.consultaCep = this.auth.consultarCep(cep).subscribe({
      next: (endereco) => {
        // Não sobrescreve o que o cliente já digitou (ex.: nova tentativa depois do serviço de CEP voltar).
        const { logradouro, bairro } = this.form.getRawValue();
        this.form.patchValue({ logradouro: logradouro || endereco.logradouro, bairro: bairro || endereco.bairro });
        this.cidade.set(`${endereco.municipio} / ${endereco.uf}`);
        this.cepConfirmado.set(cep);
        this.consultandoCep.set(false);
        depois?.();
      },
      error: (e) => {
        this.cepErro.set(erroConsultaCep(e));
        this.consultandoCep.set(false);
      },
    });
  }

  /** Mensagem do campo: a da API tem prioridade; a do navegador aparece depois de tocar no campo. */
  erro(campo: string): string {
    const daApi = this.errosApi()[campo];
    if (daApi) return daApi;
    const controle = this.form.get(campo);
    if (!controle?.touched || controle.valid) return '';
    if (campo === 'confirmacaoSenha' && controle.hasError('diferente')) return 'As senhas não coincidem.';
    return MENSAGENS[campo] ?? 'Campo inválido.';
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.busy()) return;
    if (this.form.invalid) {
      setTimeout(() => focarPrimeiroInvalido(this.formRef()?.nativeElement ?? null));
      return;
    }
    if (this.cepConfirmado() !== this.form.controls.cep.value) {
      // Tenta confirmar de novo (o serviço de CEP pode ter voltado); os dados digitados ficam no formulário.
      if (this.consultandoCep()) { this.cepErro.set('Aguarde a confirmação do CEP para continuar.'); return; }
      this.consultarCep(() => this.submit());
      if (!this.cepConfirmado()) setTimeout(() => document.getElementById('cep')?.focus());
      return;
    }
    this.busy.set(true); this.error.set(''); this.errosApi.set({}); this.podeTentarDeNovo.set(false);
    const value = this.form.getRawValue();
    const payload = { senha: value.senha, cliente: { nome: value.nome.trim(), email: value.email.trim(), telefone: value.telefone,
      cep: value.cep, logradouro: value.logradouro.trim(), bairro: value.bairro.trim(), numero: value.numero.trim(),
      complemento: value.complemento || null, telefones: [value.telefone], ativo: true } };
    this.auth.registrar(payload).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => void this.router.navigate(['/loja']),
      error: (error) => {
        const porCampo = errosPorCampo(error, { telefones: 'telefone' });
        this.errosApi.set(porCampo);
        const cepIndisponivel = error.status === 503 || (error.status === 429 && error.error?.title !== 'Muitas tentativas');
        this.podeTentarDeNovo.set(cepIndisponivel);
        this.error.set(error.status === 409 ? 'Este e-mail já possui uma conta.'
          : cepIndisponivel ? (error.error?.detail ?? CEP_INDISPONIVEL)
          : error.status === 429 ? MUITAS_TENTATIVAS
          : error.status === 0 ? 'Não foi possível conectar à loja. Tente novamente.'
          : Object.keys(porCampo).length ? 'Corrija os campos destacados.'
          : 'Confira os dados informados e tente novamente.');
        setTimeout(() => focarPrimeiroInvalido(this.formRef()?.nativeElement ?? null, this.alertaRef()?.nativeElement));
      },
    });
  }
}
