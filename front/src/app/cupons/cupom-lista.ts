import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { getApiError } from '../shared/api-error';
import { Confirmacao } from '../shared/confirmacao';
import { errosPorCampo, focarPrimeiroInvalido } from '../shared/form-erros';
import { Cupom, CupomPayload, NOMES_SITUACAO, TipoCupom } from './cupom.model';
import { CupomService } from './cupom.service';

/** Cupons de desconto (somente ADMIN). O desconto vale só sobre os produtos. */
@Component({
  selector: 'app-cupom-lista',
  imports: [ReactiveFormsModule, CurrencyPipe, DecimalPipe, Confirmacao],
  templateUrl: './cupom-lista.html',
  styleUrl: '../fretes/frete-tabela.scss',
})
export class CupomLista {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(CupomService);
  protected readonly nomesSituacao = NOMES_SITUACAO;
  protected readonly dataBr = dataBr;

  protected readonly loading = signal(true);
  protected readonly loadFailed = signal(false);
  protected readonly error = signal('');
  protected readonly sucesso = signal('');
  protected readonly cupons = signal<Cupom[]>([]);

  /** null = formulário fechado; 0 = novo; > 0 = editando. */
  protected readonly editando = signal<number | null>(null);
  protected readonly comUso = signal(false);
  protected readonly salvando = signal(false);
  protected readonly erros = signal<Record<string, string>>({});
  protected readonly erroForm = signal('');
  protected readonly paraExcluir = signal<Cupom | null>(null);
  protected readonly excluindo = signal(false);

  private readonly formEl = viewChild<ElementRef<HTMLFormElement>>('formEl');

  protected readonly form = this.fb.nonNullable.group({
    codigo: ['', [Validators.required, Validators.pattern(/^\s*[A-Za-z0-9_-]{3,40}\s*$/)]],
    descricao: ['', [Validators.maxLength(120)]],
    tipo: this.fb.nonNullable.control<TipoCupom>('PERCENTUAL'),
    valor: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.01)]),
    valorMinimo: this.fb.control<number | null>(null, [Validators.min(0.01)]),
    validoDe: [''],
    validoAte: [''],
    limiteTotal: this.fb.control<number | null>(null, [Validators.min(1)]),
    limitePorCliente: this.fb.control<number | null>(1, [Validators.min(1)]),
    ativo: [true],
  });

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.listar().subscribe({
      next: (cupons) => {
        this.cupons.set(cupons);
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

  protected usos(cupom: Cupom): number {
    return cupom.usosReservados + cupom.usosConfirmados;
  }

  protected novo(): void {
    this.abrir(0, false, { codigo: '', descricao: '', tipo: 'PERCENTUAL', valor: null, valorMinimo: null, validoDe: '',
      validoAte: '', limiteTotal: null, limitePorCliente: 1, ativo: true });
  }

  protected editar(c: Cupom): void {
    this.abrir(c.id, this.usos(c) > 0, { codigo: c.codigo, descricao: c.descricao ?? '', tipo: c.tipo,
      valor: c.valor, valorMinimo: c.valorMinimo, validoDe: c.validoDe ?? '', validoAte: c.validoAte ?? '',
      limiteTotal: c.limiteTotal, limitePorCliente: c.limitePorCliente, ativo: c.ativo });
  }

  private abrir(id: number, comUso: boolean, valores: Parameters<typeof this.form.reset>[0]): void {
    this.form.reset(valores);
    this.erros.set({});
    this.erroForm.set('');
    this.sucesso.set('');
    this.comUso.set(comUso);
    this.editando.set(id);
    setTimeout(() => this.formEl()?.nativeElement.querySelector<HTMLElement>('input:not([readonly]), select')?.focus());
  }

  protected cancelar(): void {
    this.editando.set(null);
  }

  protected salvar(): void {
    const id = this.editando();
    if (id === null || this.salvando()) return;
    const v = this.form.getRawValue();
    const erros: Record<string, string> = {};
    if (v.tipo === 'PERCENTUAL' && v.valor !== null && v.valor >= 100) erros['valor'] = 'O percentual deve ser menor que 100%.';
    if (v.tipo === 'VALOR_FIXO' && v.valor !== null && (v.valorMinimo === null || v.valorMinimo <= v.valor))
      erros['valorMinimo'] = 'No desconto em reais, informe um valor mínimo de compra maior que o desconto.';
    if (v.validoDe && v.validoAte && v.validoAte < v.validoDe) erros['validoAte'] = 'A data final deve ser igual ou posterior à data inicial.';
    this.erros.set(erros);
    if (this.form.invalid || Object.keys(erros).length) {
      this.form.markAllAsTouched();
      setTimeout(() => focarPrimeiroInvalido(this.formEl()?.nativeElement ?? null));
      return;
    }
    const payload: CupomPayload = {
      codigo: v.codigo.trim().toUpperCase(), descricao: v.descricao.trim() || null, tipo: v.tipo, valor: v.valor!,
      valorMinimo: v.valorMinimo, validoDe: v.validoDe || null, validoAte: v.validoAte || null,
      limiteTotal: v.limiteTotal, limitePorCliente: v.limitePorCliente, ativo: v.ativo,
    };
    this.salvando.set(true);
    this.erroForm.set('');
    (id ? this.service.alterar(id, payload) : this.service.criar(payload)).subscribe({
      next: () => {
        this.salvando.set(false);
        this.editando.set(null);
        this.sucesso.set(id ? 'Cupom atualizado.' : 'Cupom criado.');
        this.carregar();
      },
      error: (error) => {
        this.salvando.set(false);
        this.erros.set(errosPorCampo(error));
        this.erroForm.set(getApiError(error));
      },
    });
  }

  protected erroCampo(campo: keyof typeof this.form.controls): string {
    const api = this.erros()[campo];
    if (api) return api;
    const control = this.form.controls[campo];
    if (!control.touched || control.valid) return '';
    switch (campo) {
      case 'codigo': return 'Use de 3 a 40 letras sem acento, números, hífen ou sublinhado.';
      case 'valor': return 'Informe um desconto maior que zero.';
      case 'valorMinimo': return 'Informe um valor maior que zero ou deixe em branco.';
      case 'limiteTotal': case 'limitePorCliente': return 'Informe pelo menos 1 ou deixe em branco.';
      default: return 'Valor inválido.';
    }
  }

  protected pedirExclusao(c: Cupom): void {
    this.sucesso.set('');
    this.paraExcluir.set(c);
  }

  protected confirmarExclusao(): void {
    const c = this.paraExcluir();
    if (!c || this.excluindo()) return;
    this.excluindo.set(true);
    this.service.excluir(c.id).subscribe({
      next: () => {
        this.excluindo.set(false);
        this.paraExcluir.set(null);
        if (this.editando() === c.id) this.editando.set(null);
        this.sucesso.set('Cupom excluído.');
        this.carregar();
      },
      error: (error) => {
        this.excluindo.set(false);
        this.paraExcluir.set(null);
        this.error.set(getApiError(error));
      },
    });
  }
}

/** AAAA-MM-DD -> DD/MM/AAAA, sem passar por Date (evita trocar o dia pelo fuso). */
export function dataBr(iso: string | null): string {
  if (!iso) return '';
  const [a, m, d] = iso.split('-');
  return `${d}/${m}/${a}`;
}
