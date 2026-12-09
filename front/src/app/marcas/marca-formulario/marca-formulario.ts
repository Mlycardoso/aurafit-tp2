import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';

import { Categoria } from '../../categorias/categoria.model';
import { CategoriaService } from '../../categorias/categoria.service';

import { getApiError } from '../../shared/api-error';
import { avisoInativacao } from '../../shared/inativacao';
import { MarcaPayload } from '../marca.model';
import { MarcaService } from '../marca.service';

@Component({
  selector: 'app-marca-formulario',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './marca-formulario.html',
})
export class MarcaFormulario {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(MarcaService);
  private readonly categoriaService = inject(CategoriaService);
  protected readonly categorias = signal<Categoria[]>([]);

  protected readonly id = Number(this.route.snapshot.paramMap.get('id')) || null;
  protected readonly saving = signal(false);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly loadFailed = signal(false);
  private ativoOriginal = false;
  protected readonly form = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.pattern(/\S/), Validators.minLength(2), Validators.maxLength(80)]],
    descricao: ['', [Validators.maxLength(255)]],
    ativo: [true],
    idsCategorias: this.fb.nonNullable.control<number[]>([]),
  });

  constructor() {
    forkJoin({
      categorias: this.categoriaService.opcoes(),
      marca: this.id ? this.service.findById(this.id) : of(null),
    }).subscribe({
        next: ({ categorias, marca }) => {
          const vinculadas = marca?.categorias?.map((c) => c.id) ?? [];
          // Vínculo novo só com categoria ativa; a inativa já vinculada continua visível.
          this.categorias.set(categorias.filter((c) => c.ativo || vinculadas.includes(c.id)));
          if (marca) {
            this.form.patchValue({ nome: marca.nome, descricao: marca.descricao ?? '', ativo: marca.ativo, idsCategorias: vinculadas });
            this.ativoOriginal = marca.ativo;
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

  protected selecionarCategoria(id: number, selecionada: boolean): void {
    const control = this.form.controls.idsCategorias;
    control.setValue(selecionada ? [...new Set([...control.value, id])] : control.value.filter((v) => v !== id));
    control.markAsDirty();
  }

  protected save(): void {
    if (this.saving() || this.loadFailed()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    const payload: MarcaPayload = {
      nome: value.nome.trim(),
      descricao: value.descricao.trim() || null,
      ativo: value.ativo,
      idsCategorias: value.idsCategorias,
    };
    this.saving.set(true);
    this.error.set('');
    if (this.id && this.ativoOriginal && !payload.ativo) {
      const id = this.id;
      this.service.produtosAVenda(id).subscribe({
        next: (quantidade) => {
          if (confirm(avisoInativacao('marca', payload.nome, quantidade))) this.enviar(payload);
          else this.saving.set(false);
        },
        error: (error) => {
          this.error.set(getApiError(error));
          this.saving.set(false);
        },
      });
      return;
    }
    this.enviar(payload);
  }

  private enviar(payload: MarcaPayload): void {
    const request = this.id ? this.service.update(this.id, payload) : this.service.create(payload);
    request.subscribe({
      next: () => this.router.navigate(['/admin/marcas']),
      error: (error) => {
        this.error.set(getApiError(error));
        this.saving.set(false);
      },
    });
  }
}
