import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subscription, finalize } from 'rxjs';
import { AuthService, MUITAS_TENTATIVAS } from '../auth/auth.service';
import { SENHA_MAXIMA, SENHA_MINIMA, forcaSenha, senhasIguais } from '../auth/senha-forca';
import { errosPorCampo, focarPrimeiroInvalido } from '../shared/form-erros';
import { CEP_INDISPONIVEL, erroConsultaCep } from '../shared/api-error';
import { ContaCliente, ContaService } from './conta.service';

const MENSAGENS: Record<string, string> = {
  nome: 'Informe seu nome completo.',
  telefone: 'Informe o telefone com DDD, só números (10 ou 11 dígitos).',
  cep: 'Informe o CEP com 8 dígitos.',
  logradouro: 'Informe o logradouro.',
  bairro: 'Informe o bairro.',
  numero: 'Informe o número (ou "s/n").',
  senhaAtual: 'Informe a senha atual.',
  novaSenha: `A senha precisa ter de ${SENHA_MINIMA} a ${SENHA_MAXIMA} caracteres.`,
  confirmacao: 'Confirme a nova senha.',
};

@Component({
  standalone: true, imports: [ReactiveFormsModule, RouterLink], templateUrl: './minha-conta.html', styleUrl: './minha-conta.scss',
})
export class MinhaConta {
  private readonly conta = inject(ContaService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly dadosRef = viewChild<ElementRef<HTMLFormElement>>('dadosRef');
  private readonly senhaRef = viewChild<ElementRef<HTMLFormElement>>('senhaRef');

  readonly carregando = signal(true);
  readonly erroCarga = signal('');
  readonly cadastro = signal<ContaCliente | null>(null);

  readonly dados = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    telefone: ['', [Validators.required, Validators.pattern(/^[0-9]{10,11}$/)]],
    cep: ['', [Validators.required, Validators.pattern(/^[0-9]{8}$/)]],
    logradouro: ['', [Validators.required, Validators.maxLength(160)]],
    bairro: ['', [Validators.required, Validators.maxLength(100)]],
    numero: ['', [Validators.required, Validators.maxLength(20)]],
    complemento: ['', Validators.maxLength(100)],
  });
  readonly salvando = signal(false);
  readonly dadosMsg = signal('');
  readonly dadosErro = signal('');
  readonly dadosErrosApi = signal<Record<string, string>>({});
  readonly cepConfirmado = signal('');
  readonly cidade = signal('');
  readonly consultandoCep = signal(false);
  /** 503 ao salvar (CEP não confirmado agora): o alerta oferece "Tentar novamente" sem perder o que foi digitado. */
  readonly podeTentarDeNovo = signal(false);
  readonly cepErro = signal('');
  private consultaCep?: Subscription;

  readonly senha = this.fb.nonNullable.group({
    senhaAtual: ['', Validators.required],
    novaSenha: ['', [Validators.required, Validators.minLength(SENHA_MINIMA), Validators.maxLength(SENHA_MAXIMA)]],
    confirmacao: ['', Validators.required],
  }, { validators: senhasIguais('novaSenha', 'confirmacao') });
  readonly senhaMinima = SENHA_MINIMA;
  readonly mostrarSenha = signal(false);
  readonly trocando = signal(false);
  readonly senhaMsg = signal('');
  readonly senhaErro = signal('');
  readonly senhaErrosApi = signal<Record<string, string>>({});
  private readonly novaSenha = toSignal(this.senha.controls.novaSenha.valueChanges, { initialValue: '' });
  readonly forca = computed(() => forcaSenha(this.novaSenha()));
  readonly exportando = signal(false);
  readonly dadosPessoaisMsg = signal('');
  readonly exclusaoAberta = signal(false);
  readonly exclusaoSenha = signal('');
  readonly excluindo = signal(false);
  readonly exclusaoErro = signal('');

  baixarDados(): void {
    if (this.exportando()) return;
    this.exportando.set(true); this.dadosPessoaisMsg.set('');
    this.conta.exportar().pipe(finalize(() => this.exportando.set(false))).subscribe({
      next: (response) => {
        const blob = response.body ?? new Blob(); const url = URL.createObjectURL(blob);
        const link = document.createElement('a'); link.href = url; link.download = 'aurafit-dados-pessoais.json'; link.click(); URL.revokeObjectURL(url);
        this.dadosPessoaisMsg.set('Arquivo com seus dados baixado.');
      }, error: () => this.dadosPessoaisMsg.set('Não foi possível baixar seus dados agora. Tente novamente.'),
    });
  }

  excluirConta(): void {
    if (!this.exclusaoSenha() || this.excluindo()) return;
    this.excluindo.set(true); this.exclusaoErro.set('');
    this.conta.excluir(this.exclusaoSenha()).pipe(finalize(() => this.excluindo.set(false))).subscribe({
      next: () => { this.auth.limparSessao(); void this.router.navigate(['/loja/conta-excluida']); },
      error: (e) => this.exclusaoErro.set(e.status === 409 ? (e.error?.detail ?? 'Há um pedido aguardando pagamento ou envio.')
        : e.status === 400 && e.error?.errors?.some((x: {field?: string}) => x.field === 'senhaAtual') ? 'A senha atual está incorreta.'
        : 'Não foi possível excluir a conta agora. Tente novamente mais tarde.'),
    });
  }

  constructor() {
    this.dados.controls.cep.valueChanges.pipe(takeUntilDestroyed()).subscribe((cep) => {
      this.consultaCep?.unsubscribe();
      this.consultandoCep.set(false); this.cepErro.set('');
      if (cep === this.cepConfirmado()) return;
      this.cepConfirmado.set(''); this.cidade.set('');
      this.dados.patchValue({ logradouro: '', bairro: '' }, { emitEvent: false });
      if (this.dados.controls.cep.valid) this.consultarCep();
    });
    this.dados.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => { this.dadosMsg.set(''); this.dadosErrosApi.set({}); });
    this.senha.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => { this.senhaMsg.set(''); this.senhaErrosApi.set({}); });
    this.carregar();
  }

  carregar(): void {
    this.carregando.set(true); this.erroCarga.set('');
    this.conta.dados().subscribe({
      next: (c) => { this.preencher(c); this.carregando.set(false); },
      error: () => { this.erroCarga.set('Não foi possível carregar seus dados. Tente novamente.'); this.carregando.set(false); },
    });
  }

  private preencher(c: ContaCliente): void {
    this.cadastro.set(c);
    this.cepConfirmado.set(c.cep);
    this.cidade.set(`${c.municipio.nome} / ${c.municipio.estado.sigla}`);
    this.dados.reset({ nome: c.nome, telefone: c.telefone, cep: c.cep, logradouro: c.logradouro, bairro: c.bairro,
      numero: c.numero, complemento: c.complemento ?? '' }, { emitEvent: false });
  }

  /** Confirma o CEP na API; `depois` roda só se confirmar (usado para continuar o salvamento). */
  consultarCep(depois?: () => void): void {
    const cep = this.dados.controls.cep.value;
    this.consultaCep?.unsubscribe();
    this.consultandoCep.set(true); this.cepErro.set('');
    this.consultaCep = this.auth.consultarCep(cep).subscribe({
      next: (e) => {
        // Não sobrescreve o que o cliente já digitou (ex.: nova tentativa depois do serviço de CEP voltar).
        const { logradouro, bairro } = this.dados.getRawValue();
        this.dados.patchValue({ logradouro: logradouro || e.logradouro, bairro: bairro || e.bairro }, { emitEvent: false });
        this.cidade.set(`${e.municipio} / ${e.uf}`);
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

  erroDados(campo: string): string {
    const daApi = this.dadosErrosApi()[campo];
    if (daApi) return daApi;
    const c = this.dados.get(campo);
    return c?.touched && c.invalid ? (MENSAGENS[campo] ?? 'Campo inválido.') : '';
  }

  erroSenha(campo: string): string {
    const daApi = this.senhaErrosApi()[campo];
    if (daApi) return daApi;
    const c = this.senha.get(campo);
    if (!c?.touched || c.valid) return '';
    if (campo === 'confirmacao' && c.hasError('diferente')) return 'As senhas não coincidem.';
    return MENSAGENS[campo] ?? 'Campo inválido.';
  }

  salvarDados(): void {
    this.dados.markAllAsTouched();
    if (this.salvando()) return;
    if (this.dados.invalid) { setTimeout(() => focarPrimeiroInvalido(this.dadosRef()?.nativeElement ?? null)); return; }
    if (this.cepConfirmado() !== this.dados.controls.cep.value) {
      // Tenta confirmar de novo (o serviço de CEP pode ter voltado); os dados digitados ficam no formulário.
      if (this.consultandoCep()) { this.cepErro.set('Aguarde a confirmação do CEP para salvar.'); return; }
      this.consultarCep(() => this.salvarDados());
      return;
    }
    const v = this.dados.getRawValue();
    this.salvando.set(true); this.dadosErro.set(''); this.dadosMsg.set(''); this.podeTentarDeNovo.set(false);
    this.conta.atualizar({ nome: v.nome.trim(), telefone: v.telefone, cep: v.cep, logradouro: v.logradouro.trim(),
      bairro: v.bairro.trim(), numero: v.numero.trim(), complemento: v.complemento.trim() || null })
      .pipe(finalize(() => this.salvando.set(false))).subscribe({
        next: (c) => {
          this.preencher(c);
          this.dadosMsg.set('Dados salvos. Os próximos pedidos usam este endereço.');
          this.auth.carregarUsuario().subscribe({ error: () => undefined });
        },
        error: (e) => {
          const porCampo = errosPorCampo(e, { telefones: 'telefone' });
          this.dadosErrosApi.set(porCampo);
          const cepIndisponivel = e.status === 503 || e.status === 429;
          this.podeTentarDeNovo.set(cepIndisponivel);
          this.dadosErro.set(cepIndisponivel ? (e.error?.detail ?? CEP_INDISPONIVEL)
            : Object.keys(porCampo).length ? 'Corrija os campos destacados.' : 'Não foi possível salvar agora. Tente novamente.');
          setTimeout(() => focarPrimeiroInvalido(this.dadosRef()?.nativeElement ?? null));
        },
      });
  }

  trocarSenha(): void {
    this.senha.markAllAsTouched();
    if (this.trocando()) return;
    if (this.senha.invalid) { setTimeout(() => focarPrimeiroInvalido(this.senhaRef()?.nativeElement ?? null)); return; }
    const v = this.senha.getRawValue();
    this.trocando.set(true); this.senhaErro.set(''); this.senhaMsg.set('');
    this.conta.trocarSenha(v.senhaAtual, v.novaSenha).pipe(finalize(() => this.trocando.set(false))).subscribe({
      next: () => {
        this.senha.reset({ senhaAtual: '', novaSenha: '', confirmacao: '' }, { emitEvent: false });
        this.senhaMsg.set('Senha alterada. Encerramos as outras sessões da sua conta e enviamos um aviso por e-mail.');
      },
      error: (e) => {
        const porCampo = errosPorCampo(e);
        this.senhaErrosApi.set(porCampo);
        this.senhaErro.set(e.status === 429 ? MUITAS_TENTATIVAS
          : Object.keys(porCampo).length ? 'Corrija os campos destacados.'
          : 'Não foi possível alterar a senha agora. Tente novamente.');
        setTimeout(() => focarPrimeiroInvalido(this.senhaRef()?.nativeElement ?? null));
      },
    });
  }
}
