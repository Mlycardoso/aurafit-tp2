import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, map, of, switchMap } from 'rxjs';
import { DatePipe } from '@angular/common';

import { Categoria } from '../../categorias/categoria.model';
import { CategoriaService } from '../../categorias/categoria.service';
import { Marca } from '../../marcas/marca.model';
import { MarcaService } from '../../marcas/marca.service';
import { Fornecedor, FornecedorService } from '../../fornecedores/fornecedor.service';
import { getApiError } from '../../shared/api-error';
import { gtinValidator } from '../../shared/gtin';
import { ALERGENOS, AlergenoDeclarado, SeloForm, TipoAlergeno, seloDoForm, seloParaForm } from '../../shared/composicao';
import { FonteNutricao, Nutricao, NutricaoPayload, NutricaoValores, avisosNutricao } from '../nutricao';
import { ProdutoPayload } from '../produto.model';
import { ProdutoService } from '../produto.service';
import { ProdutoImagem } from '../produto-imagem';
import { AplicacaoOff, ValoresAtuais } from '../importacao-off';
import { ImportacaoOffPainel } from '../importacao-off-painel';

const DUAS_CASAS = /^\d+(\.\d{1,2})?$/;
const gramas = (obrigatorio: boolean) => [
  ...(obrigatorio ? [Validators.required] : []), Validators.min(0), Validators.max(500), Validators.pattern(DUAS_CASAS)];

@Component({
  selector: 'app-produto-formulario',
  imports: [ReactiveFormsModule, RouterLink, ProdutoImagem, DatePipe, ImportacaoOffPainel],
  templateUrl: './produto-formulario.html',
  styles: `
    .nutrition-fieldset .form-grid { margin-top: 12px; }
    .nutrition-source { color: #5b6472; font-size: 13px; margin: 8px 0 0; }
    .nutrient-sub { border-left: 2px solid #deeee7; padding-left: 12px; }
    .alert.warning { background: #fff8e8; border-color: #f0d9a6; color: #75551a; margin: 16px 0 0; }
    .nutrition-warnings ul { margin: 6px 0 0; padding-left: 18px; }
    .composition-fieldset > * + * { margin-top: 12px; }
    .three-columns, .allergen-grid { display: grid; gap: 12px 16px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
    .allergen-title { font-weight: 700; grid-column: 1 / -1; margin: 4px 0 0; }
    .off-busca { align-self: flex-start; margin-top: 4px; }
    .alert.success { background: #eef8f2; border-color: #b8dfc7; color: #1f5e3a; grid-column: 1 / -1; margin: 0; }
    @media (max-width: 640px) { .three-columns, .allergen-grid { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class ProdutoFormulario {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(ProdutoService);
  private readonly categoriaService = inject(CategoriaService);
  private readonly marcaService = inject(MarcaService);
  protected readonly marcas = signal<Marca[]>([]);
  private readonly fornecedorService = inject(FornecedorService);
  protected readonly fornecedores = signal<Fornecedor[]>([]);

  protected readonly id = Number(this.route.snapshot.paramMap.get('id')) || null;
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly saving = signal(false);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly loadFailed = signal(false);
  protected readonly imagemUrl = signal<string | null>(null);
  protected readonly form = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.pattern(/\S/), Validators.minLength(2), Validators.maxLength(80)]],
    sku: ['', [Validators.maxLength(40), Validators.pattern(/^[A-Za-z0-9_-]+$/)]],
    sabor: ['', Validators.maxLength(60)],
    pesoGramas: this.fb.control<number | null>(null, [Validators.min(1), Validators.max(2147483647), Validators.pattern(/^\d+$/)]),
    descricao: ['', [Validators.maxLength(255)]],
    preco: [0, [Validators.required, Validators.min(0.01), Validators.max(99999999.99), Validators.pattern(/^\d+(\.\d{1,2})?$/)]],
    estoque: [0, [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)]],
    idCategoria: [0, [Validators.required, Validators.min(1)]],
    idMarca: [0],
    idsFornecedores: this.fb.nonNullable.control<number[]>([]),
    ativo: [true],
    gtin: ['', gtinValidator],
    // Composição: selos tri-estado ('' = não informado) e um campo por alergênico ('' = não declarado).
    zeroLactose: this.fb.nonNullable.control<SeloForm>(''),
    vegano: this.fb.nonNullable.control<SeloForm>(''),
    semAcucar: this.fb.nonNullable.control<SeloForm>(''),
    ingredientes: ['', Validators.maxLength(4000)],
    alergenos: this.fb.nonNullable.group(
      Object.fromEntries(ALERGENOS.map((a) => [a.valor, this.fb.nonNullable.control<'' | TipoAlergeno>('')]))),
    temNutricao: [false],
    // Desabilitado enquanto "Informar tabela nutricional" estiver desmarcado (fica fora da validação).
    nutricao: this.fb.group({
      porcaoG: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.01), Validators.max(500), Validators.pattern(DUAS_CASAS)]),
      medidaCaseira: this.fb.nonNullable.control('', Validators.maxLength(60)),
      valorEnergeticoKcal: this.fb.control<number | null>(null, [Validators.required, Validators.min(0), Validators.max(5000), Validators.pattern(DUAS_CASAS)]),
      carboidratosG: this.fb.control<number | null>(null, gramas(true)),
      acucaresTotaisG: this.fb.control<number | null>(null, gramas(false)),
      acucaresAdicionadosG: this.fb.control<number | null>(null, gramas(false)),
      proteinasG: this.fb.control<number | null>(null, gramas(true)),
      gordurasTotaisG: this.fb.control<number | null>(null, gramas(true)),
      gordurasSaturadasG: this.fb.control<number | null>(null, gramas(false)),
      gordurasTransG: this.fb.control<number | null>(null, gramas(false)),
      fibraAlimentarG: this.fb.control<number | null>(null, gramas(false)),
      sodioMg: this.fb.control<number | null>(null, [Validators.min(0), Validators.max(100000), Validators.pattern(DUAS_CASAS)]),
    }),
  });

  /** Campos numéricos da tabela, na ordem do rótulo (a porção e a medida caseira vêm antes, à parte). */
  protected readonly camposNutricao: { nome: keyof NutricaoValores; rotulo: string; obrigatorio: boolean; recuo?: boolean }[] = [
    { nome: 'valorEnergeticoKcal', rotulo: 'Valor energético (kcal)', obrigatorio: true },
    { nome: 'carboidratosG', rotulo: 'Carboidratos (g)', obrigatorio: true },
    { nome: 'acucaresTotaisG', rotulo: 'Açúcares totais (g)', obrigatorio: false, recuo: true },
    { nome: 'acucaresAdicionadosG', rotulo: 'Açúcares adicionados (g)', obrigatorio: false, recuo: true },
    { nome: 'proteinasG', rotulo: 'Proteínas (g)', obrigatorio: true },
    { nome: 'gordurasTotaisG', rotulo: 'Gorduras totais (g)', obrigatorio: true },
    { nome: 'gordurasSaturadasG', rotulo: 'Gorduras saturadas (g)', obrigatorio: false, recuo: true },
    { nome: 'gordurasTransG', rotulo: 'Gorduras trans (g)', obrigatorio: false, recuo: true },
    { nome: 'fibraAlimentarG', rotulo: 'Fibra alimentar (g)', obrigatorio: false },
    { nome: 'sodioMg', rotulo: 'Sódio (mg)', obrigatorio: false },
  ];
  /** Fonte e data da tabela carregada; mantidas ao salvar (uma tabela nova é MANUAL). */
  protected readonly alergenosOpcoes = ALERGENOS;
  protected readonly selos: { nome: 'zeroLactose' | 'vegano' | 'semAcucar'; rotulo: string }[] = [
    { nome: 'zeroLactose', rotulo: 'Zero lactose' },
    { nome: 'vegano', rotulo: 'Vegano' },
    { nome: 'semAcucar', rotulo: 'Sem açúcar' },
  ];
  protected readonly fonteNutricao = signal<FonteNutricao>('MANUAL');
  /** Busca no Open Food Facts em pré-visualização; um objeto novo por busca recria o painel. */
  private readonly importacao = signal<{ gtin: string; atual: ValoresAtuais } | null>(null);
  protected readonly importacoes = computed(() => { const i = this.importacao(); return i ? [i] : []; });
  protected readonly avisoImportacao = signal('');
  protected readonly importadoEm = signal<string | null>(null);

  private readonly temNutricao = toSignal(this.form.controls.temNutricao.valueChanges, { initialValue: false });
  private readonly valoresNutricao = toSignal(this.form.controls.nutricao.valueChanges, { initialValue: {} });
  /** Regras de sanidade (porção, % de proteína, kcal ≈ 4P+4C+9G): só avisos, não impedem salvar. */
  protected readonly avisos = computed(() => (this.temNutricao() ? avisosNutricao(this.valoresNutricao()) : []));
  protected readonly removendoNutricao = computed(() => this.tinhaNutricao() && !this.temNutricao());
  private readonly tinhaNutricao = signal(false);

  private readonly idCategoria = toSignal(this.form.controls.idCategoria.valueChanges, { initialValue: 0 });
  private readonly idMarca = toSignal(this.form.controls.idMarca.valueChanges, { initialValue: 0 });
  /** Marcas vinculadas à categoria escolhida; a marca já selecionada continua na lista para não sumir do campo. */
  protected readonly marcasDaCategoria = computed(() => {
    const categoria = Number(this.idCategoria());
    const selecionada = Number(this.idMarca());
    return this.marcas().filter((m) => this.vinculada(m, categoria) || m.id === selecionada);
  });
  /** Marca escolhida que não está vinculada à categoria (a API recusa, salvo produto antigo sem mudança). */
  protected readonly marcaSemVinculo = computed(() => {
    const categoria = Number(this.idCategoria());
    const marca = this.marcas().find((m) => m.id === Number(this.idMarca()));
    return categoria && marca && !this.vinculada(marca, categoria) ? marca : null;
  });
  protected readonly categoriaEscolhida = computed(() => Number(this.idCategoria()) > 0);

  constructor() {
    this.form.controls.nutricao.disable();
    this.form.controls.temNutricao.valueChanges.subscribe((sim) => {
      const grupo = this.form.controls.nutricao;
      if (sim) grupo.enable();
      else grupo.disable();
    });
    forkJoin({
      categorias: this.categoriaService.opcoes(),
      marcas: this.marcaService.opcoes(),
      fornecedores: this.fornecedorService.listarOpcoes(),
      produto: this.id ? this.service.findById(this.id) : of(null)
    }).subscribe({
        next: ({categorias, marcas, fornecedores, produto}) => {
          this.fornecedores.set(fornecedores);
          // Vinculo novo so com itens ativos; o vinculo atual inativo continua visivel (a API aceita mante-lo).
          this.marcas.set(marcas.filter((m) => m.ativo || m.id === produto?.marca?.id));
          this.categorias.set(categorias.filter((c) => c.ativo || c.id === produto?.categoria.id));
          if (produto) {
          this.imagemUrl.set(produto.imagemUrl ?? null);
          this.form.patchValue({
            sku: produto.sku ?? '', sabor: produto.sabor ?? '', pesoGramas: produto.pesoGramas ?? null,
            nome: produto.nome,
            descricao: produto.descricao ?? '',
            preco: produto.preco,
            estoque: produto.estoque,
            idCategoria: produto.categoria.id,
            idMarca: produto.marca?.id ?? 0,
            idsFornecedores: produto.fornecedores?.map(f => f.id) ?? [],
            ativo: produto.ativo,
            gtin: produto.gtin ?? '',
            zeroLactose: seloParaForm(produto.zeroLactose),
            vegano: seloParaForm(produto.vegano),
            semAcucar: seloParaForm(produto.semAcucar),
            ingredientes: produto.ingredientes ?? '',
            alergenos: Object.fromEntries((produto.alergenos ?? []).map((a) => [a.alergeno, a.tipo])),
          });
          if (produto.nutricao) this.carregarNutricao(produto.nutricao);
          }
          this.loading.set(false);
        },
        error: (error) => {
          this.error.set(getApiError(error));
          this.loadFailed.set(true);
          this.loading.set(false);
        },
      });
  }

  protected save(): void {
    if (this.saving() || this.loadFailed() || this.loading()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    const payload: ProdutoPayload = {
      sku: value.sku.trim().toUpperCase() || null, sabor: value.sabor.trim() || null,
      pesoGramas: value.pesoGramas == null ? null : Number(value.pesoGramas),
      nome: value.nome.trim(),
      descricao: value.descricao.trim() || null,
      preco: Number(value.preco),
      estoque: Number(value.estoque),
      idCategoria: Number(value.idCategoria),
      idMarca: Number(value.idMarca) || null,
      idsFornecedores: value.idsFornecedores,
      ativo: value.ativo,
      gtin: value.gtin.trim() || null,
      nutricao: value.temNutricao ? this.nutricaoPayload() : null,
      zeroLactose: seloDoForm(value.zeroLactose),
      vegano: seloDoForm(value.vegano),
      semAcucar: seloDoForm(value.semAcucar),
      ingredientes: value.ingredientes.trim() || null,
      // Sempre a lista completa (o formulário carregou a atual): campo vazio = não declarado.
      alergenos: ALERGENOS.flatMap((a): AlergenoDeclarado[] => {
        const tipo = value.alergenos[a.valor];
        return tipo ? [{ alergeno: a.valor, tipo }] : [];
      }),
    };
    const salvar = this.id ? this.service.update(this.id, payload) : this.service.create(payload);
    // Desmarcar a tabela de um produto que já tinha uma: remove depois de salvar o produto.
    const remover = this.id && this.tinhaNutricao() && !value.temNutricao;
    const request = remover
      ? salvar.pipe(switchMap((produto) => this.service.removerNutricao(this.id!).pipe(map(() => produto))))
      : salvar;

    this.saving.set(true);
    this.error.set('');
    request.subscribe({
      next: produto => this.router.navigate(this.id ? ['/admin/produtos'] : ['/admin/produtos/editar', produto.id]),
      error: (error) => {
        this.error.set(getApiError(error));
        this.saving.set(false);
      },
    });
  }

  private carregarNutricao(n: Nutricao): void {
    this.tinhaNutricao.set(true);
    this.fonteNutricao.set(n.fonte);
    this.importadoEm.set(n.importadoEm ?? null);
    this.form.controls.temNutricao.setValue(true);
    this.form.controls.nutricao.patchValue({ ...n, medidaCaseira: n.medidaCaseira ?? '' });
  }

  private nutricaoPayload(): NutricaoPayload {
    const n = this.form.controls.nutricao.getRawValue();
    const opcional = (v: number | null) => (v === null || (v as unknown) === '' ? null : Number(v));
    return {
      porcaoG: Number(n.porcaoG),
      medidaCaseira: n.medidaCaseira.trim() || null,
      valorEnergeticoKcal: Number(n.valorEnergeticoKcal),
      carboidratosG: Number(n.carboidratosG),
      acucaresTotaisG: opcional(n.acucaresTotaisG),
      acucaresAdicionadosG: opcional(n.acucaresAdicionadosG),
      proteinasG: Number(n.proteinasG),
      gordurasTotaisG: Number(n.gordurasTotaisG),
      gordurasSaturadasG: opcional(n.gordurasSaturadasG),
      gordurasTransG: opcional(n.gordurasTransG),
      fibraAlimentarG: opcional(n.fibraAlimentarG),
      sodioMg: opcional(n.sodioMg),
      fonte: this.fonteNutricao(),
      importadoEm: this.fonteNutricao() === 'OPEN_FOOD_FACTS' ? this.importadoEm() : null,
    };
  }

  /** GTIN preenchido e válido: libera "Buscar no Open Food Facts". */
  protected gtinPronto(): boolean {
    const c = this.form.controls.gtin;
    return !!c.value.trim() && c.valid;
  }

  protected buscarOpenFoodFacts(): void {
    const c = this.form.controls.gtin;
    c.markAsTouched();
    if (!this.gtinPronto()) return;
    this.avisoImportacao.set('');
    this.importacao.set({ gtin: c.value.trim(), atual: this.valoresAtuais() });
  }

  protected descartarImportacao(): void { this.importacao.set(null); }

  /** Leva a pré-visualização para o formulário; nada é gravado até salvar o produto. */
  protected aplicarImportacao(a: AplicacaoOff): void {
    const f = this.form.controls;
    if (a.nutricao) {
      f.temNutricao.setValue(true);
      const { fonte, importadoEm, ...valores } = a.nutricao;
      f.nutricao.patchValue({ ...valores, medidaCaseira: valores.medidaCaseira || f.nutricao.controls.medidaCaseira.value });
      f.nutricao.markAllAsTouched();
      this.fonteNutricao.set(fonte);
      this.importadoEm.set(importadoEm ?? null);
    }
    if (a.ingredientes !== null) f.ingredientes.setValue(a.ingredientes);
    if (a.zeroLactose) f.zeroLactose.setValue('sim');
    if (a.vegano) f.vegano.setValue('sim');
    if (a.semAcucar) f.semAcucar.setValue('sim');
    if (a.alergenos) {
      const declarados = a.alergenos;
      const valores: Record<string, '' | TipoAlergeno> = Object.fromEntries(ALERGENOS.map((x) =>
        [x.valor, declarados.find((d) => d.alergeno === x.valor)?.tipo ?? '']));
      f.alergenos.setValue(valores);
    }
    this.form.markAsDirty();
    this.importacao.set(null);
    this.avisoImportacao.set('Dados do Open Food Facts aplicados ao formulário. Revise os campos e clique em Salvar para gravar.');
  }

  private valoresAtuais(): ValoresAtuais {
    const v = this.form.getRawValue();
    return {
      nutricao: v.temNutricao ? v.nutricao : null,
      ingredientes: v.ingredientes,
      alergenos: v.alergenos,
      zeroLactose: v.zeroLactose, vegano: v.vegano, semAcucar: v.semAcucar,
    };
  }

  protected campoInvalido(nome: string): boolean {
    const c = this.form.controls.nutricao.get(nome);
    return !!c && c.enabled && c.touched && c.invalid;
  }

  private vinculada(marca: Marca, idCategoria: number): boolean {
    return (marca.categorias ?? []).some((c) => c.id === idCategoria);
  }

  protected selecionarFornecedor(id: number, selecionado: boolean): void {
    const control = this.form.controls.idsFornecedores;
    control.setValue(selecionado ? [...new Set([...control.value, id])] : control.value.filter(value => value !== id));
    control.markAsDirty();
  }
}
