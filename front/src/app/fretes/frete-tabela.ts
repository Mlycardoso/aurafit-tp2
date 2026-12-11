import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { TipoEntrega } from '../pedidos/pedido.service';
import { getApiError } from '../shared/api-error';
import { Confirmacao } from '../shared/confirmacao';
import { errosPorCampo, focarPrimeiroInvalido } from '../shared/form-erros';
import { FaixaFrete, FaixaFretePayload, PESO_MAXIMO_G, UFS } from './frete.model';
import { FreteService } from './frete.service';

export const NOMES_ENTREGA: Record<TipoEntrega, string> = { NORMAL: 'Normal', RAPIDA: 'Rápida' };

/** Tabela de frete por UF e faixa de peso, com o frete grátis (somente ADMIN). */
@Component({
  selector: 'app-frete-tabela',
  imports: [ReactiveFormsModule, RouterLink, CurrencyPipe, DecimalPipe, Confirmacao],
  templateUrl: './frete-tabela.html',
  styleUrl: './frete-tabela.scss',
})
export class FreteTabela {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(FreteService);

  protected readonly ufs = UFS;
  protected readonly nomesEntrega = NOMES_ENTREGA;
  protected readonly pesoMaximo = PESO_MAXIMO_G;

  protected readonly loading = signal(true);
  protected readonly loadFailed = signal(false);
  protected readonly error = signal('');
  protected readonly sucesso = signal('');
  protected readonly faixas = signal<FaixaFrete[]>([]);
  protected readonly avisos = signal<string[]>([]);
  protected readonly produtosSemPeso = signal(0);

  /** null = formulário fechado; 0 = nova faixa; > 0 = editando a faixa. */
  protected readonly editando = signal<number | null>(null);
  protected readonly salvando = signal(false);
  protected readonly errosFaixa = signal<Record<string, string>>({});
  protected readonly erroFaixa = signal('');
  protected readonly paraExcluir = signal<FaixaFrete | null>(null);
  protected readonly excluindo = signal(false);

  protected readonly salvandoConfig = signal(false);
  protected readonly erroConfig = signal('');

  private readonly formFaixaEl = viewChild<ElementRef<HTMLFormElement>>('formFaixaEl');

  protected readonly formFaixa = this.fb.nonNullable.group({
    uf: [''],
    tipoEntrega: this.fb.nonNullable.control<TipoEntrega>('NORMAL'),
    pesoMinG: this.fb.control<number | null>(0, [Validators.required, Validators.min(0), Validators.max(PESO_MAXIMO_G)]),
    pesoMaxG: this.fb.control<number | null>(null, [Validators.required, Validators.min(1), Validators.max(PESO_MAXIMO_G)]),
    valor: this.fb.control<number | null>(null, [Validators.required, Validators.min(0), Validators.max(9999.99)]),
    diasUteis: this.fb.control<number | null>(null, [Validators.required, Validators.min(1), Validators.max(60)]),
    ativo: [true],
  });

  protected readonly formConfig = this.fb.nonNullable.group({
    gratisLigado: [false],
    gratisAPartirDe: this.fb.control<number | null>(null, [Validators.min(0.01), Validators.max(999999.99)]),
    gratisTipoEntrega: this.fb.nonNullable.control<TipoEntrega>('NORMAL'),
  });

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({ tabela: this.service.tabela(), config: this.service.config() }).subscribe({
      next: ({ tabela, config }) => {
        this.aplicarTabela(tabela.faixas, tabela.avisos, tabela.produtosSemPeso);
        this.formConfig.reset({
          gratisLigado: config.gratisAPartirDe !== null,
          gratisAPartirDe: config.gratisAPartirDe,
          gratisTipoEntrega: config.gratisTipoEntrega,
        });
        this.loadFailed.set(false);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(getApiError(error));
        this.loadFailed.set(true);
        this.loading.set(false);
      },
    });
  }

  private recarregarTabela(): void {
    this.service.tabela().subscribe({
      next: (tabela) => this.aplicarTabela(tabela.faixas, tabela.avisos, tabela.produtosSemPeso),
      error: (error) => this.error.set(getApiError(error)),
    });
  }

  private aplicarTabela(faixas: FaixaFrete[], avisos: string[], semPeso: number): void {
    this.faixas.set(faixas);
    this.avisos.set(avisos);
    this.produtosSemPeso.set(semPeso);
  }

  protected regiao(faixa: Pick<FaixaFrete, 'uf'>): string {
    return faixa.uf ?? 'Todo o Brasil';
  }

  // ------------------------------------------------------------ faixas

  protected nova(): void {
    this.abrirFormulario(0, { uf: '', tipoEntrega: 'NORMAL', pesoMinG: 0, pesoMaxG: null, valor: null, diasUteis: null, ativo: true });
  }

  protected editar(faixa: FaixaFrete): void {
    this.abrirFormulario(faixa.id, { uf: faixa.uf ?? '', tipoEntrega: faixa.tipoEntrega, pesoMinG: faixa.pesoMinG,
      pesoMaxG: faixa.pesoMaxG, valor: faixa.valor, diasUteis: faixa.diasUteis, ativo: faixa.ativo });
  }

  private abrirFormulario(id: number, valores: Parameters<typeof this.formFaixa.reset>[0]): void {
    this.formFaixa.reset(valores);
    this.errosFaixa.set({});
    this.erroFaixa.set('');
    this.sucesso.set('');
    this.editando.set(id);
    setTimeout(() => this.formFaixaEl()?.nativeElement.querySelector<HTMLElement>('select, input')?.focus());
  }

  protected cancelarFaixa(): void {
    this.editando.set(null);
  }

  protected salvarFaixa(): void {
    const id = this.editando();
    if (id === null || this.salvando()) return;
    const v = this.formFaixa.getRawValue();
    const erros: Record<string, string> = {};
    if (v.pesoMinG !== null && v.pesoMaxG !== null && v.pesoMaxG < v.pesoMinG)
      erros['pesoMaxG'] = 'O peso final deve ser maior ou igual ao peso inicial.';
    this.errosFaixa.set(erros);
    if (this.formFaixa.invalid || Object.keys(erros).length) {
      this.formFaixa.markAllAsTouched();
      setTimeout(() => focarPrimeiroInvalido(this.formFaixaEl()?.nativeElement ?? null));
      return;
    }
    const payload: FaixaFretePayload = {
      uf: v.uf || null, tipoEntrega: v.tipoEntrega, pesoMinG: v.pesoMinG!, pesoMaxG: v.pesoMaxG!,
      valor: v.valor!, diasUteis: v.diasUteis!, ativo: v.ativo,
    };
    this.salvando.set(true);
    this.erroFaixa.set('');
    const request = id ? this.service.alterar(id, payload) : this.service.criar(payload);
    request.subscribe({
      next: () => {
        this.salvando.set(false);
        this.editando.set(null);
        this.sucesso.set(id ? 'Faixa de frete atualizada.' : 'Faixa de frete criada.');
        this.recarregarTabela();
      },
      error: (error) => {
        this.salvando.set(false);
        this.errosFaixa.set(errosPorCampo(error));
        this.erroFaixa.set(getApiError(error));
      },
    });
  }

  protected erroCampo(campo: keyof typeof this.formFaixa.controls): string {
    const api = this.errosFaixa()[campo];
    if (api) return api;
    const control = this.formFaixa.controls[campo];
    if (!control.touched || control.valid) return '';
    switch (campo) {
      case 'pesoMinG': return 'Informe um peso inicial entre 0 e 1.000.000 g.';
      case 'pesoMaxG': return 'Informe um peso final entre 1 e 1.000.000 g.';
      case 'valor': return 'Informe um valor entre R$ 0,00 e R$ 9.999,99.';
      case 'diasUteis': return 'Informe um prazo entre 1 e 60 dias úteis.';
      default: return 'Valor inválido.';
    }
  }

  protected pedirExclusao(faixa: FaixaFrete): void {
    this.sucesso.set('');
    this.paraExcluir.set(faixa);
  }

  protected mensagemExclusao(faixa: FaixaFrete): string {
    return `Excluir a faixa ${this.nomesEntrega[faixa.tipoEntrega]} de ${this.regiao(faixa)} (${faixa.pesoMinG} g a ${faixa.pesoMaxG} g)? `
      + 'Pedidos já feitos não mudam. Se for só uma pausa, edite a faixa e desmarque "ativa".';
  }

  protected confirmarExclusao(): void {
    const faixa = this.paraExcluir();
    if (!faixa || this.excluindo()) return;
    this.excluindo.set(true);
    this.service.excluir(faixa.id).subscribe({
      next: () => {
        this.excluindo.set(false);
        this.paraExcluir.set(null);
        if (this.editando() === faixa.id) this.editando.set(null);
        this.sucesso.set('Faixa de frete excluída.');
        this.recarregarTabela();
      },
      error: (error) => {
        this.excluindo.set(false);
        this.paraExcluir.set(null);
        this.error.set(getApiError(error));
        this.recarregarTabela();
      },
    });
  }

  // ------------------------------------------------------------ frete gratis

  protected salvarConfig(): void {
    if (this.salvandoConfig()) return;
    const v = this.formConfig.getRawValue();
    const valor = v.gratisLigado ? v.gratisAPartirDe : null;
    if (v.gratisLigado && (valor === null || this.formConfig.controls.gratisAPartirDe.invalid)) {
      this.formConfig.controls.gratisAPartirDe.markAsTouched();
      this.erroConfig.set('Informe o valor mínimo dos produtos para o frete grátis.');
      return;
    }
    this.salvandoConfig.set(true);
    this.erroConfig.set('');
    this.sucesso.set('');
    this.service.salvarConfig({ gratisAPartirDe: valor, gratisTipoEntrega: v.gratisTipoEntrega }).subscribe({
      next: (config) => {
        this.salvandoConfig.set(false);
        this.formConfig.reset({ gratisLigado: config.gratisAPartirDe !== null, gratisAPartirDe: config.gratisAPartirDe,
          gratisTipoEntrega: config.gratisTipoEntrega });
        this.sucesso.set(config.gratisAPartirDe === null ? 'Frete grátis desligado.' : 'Frete grátis atualizado.');
      },
      error: (error) => {
        this.salvandoConfig.set(false);
        this.erroConfig.set(getApiError(error));
      },
    });
  }
}
