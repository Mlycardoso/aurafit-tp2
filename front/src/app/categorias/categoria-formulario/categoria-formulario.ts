import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { getApiError } from '../../shared/api-error';
import { avisoInativacao } from '../../shared/inativacao';
import { CategoriaPayload } from '../categoria.model';
import { CategoriaService } from '../categoria.service';

@Component({
  selector: 'app-categoria-formulario',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './categoria-formulario.html',
})
export class CategoriaFormulario {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(CategoriaService);

  protected readonly id = Number(this.route.snapshot.paramMap.get('id')) || null;
  protected readonly saving = signal(false);
  protected readonly loading = signal(!!this.id);
  protected readonly error = signal('');
  protected readonly loadFailed = signal(false);
  private ativoOriginal = false;
  protected readonly form = this.fb.nonNullable.group({
    nome: ['', [Validators.required, Validators.pattern(/\S/), Validators.minLength(2), Validators.maxLength(80)]],
    descricao: ['', [Validators.maxLength(255)]],
    ativo: [true],
  });

  constructor() {
    if (this.id) {
      this.service.findById(this.id).subscribe({
        next: (categoria) => {
          this.form.patchValue({ nome: categoria.nome, descricao: categoria.descricao ?? '', ativo: categoria.ativo });
          this.ativoOriginal = categoria.ativo;
          this.loading.set(false);
        },
        error: (error) => {
          this.error.set(getApiError(error));
          this.loadFailed.set(true);
          this.loading.set(false);
        },
      });
    }
  }

  protected save(): void {
    if (this.saving() || this.loadFailed()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    const payload: CategoriaPayload = {
      nome: value.nome.trim(),
      descricao: value.descricao.trim() || null,
      ativo: value.ativo,
    };
    this.saving.set(true);
    this.error.set('');
    if (this.id && this.ativoOriginal && !payload.ativo) {
      const id = this.id;
      this.service.produtosAVenda(id).subscribe({
        next: (quantidade) => {
          if (confirm(avisoInativacao('categoria', payload.nome, quantidade))) this.enviar(payload);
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

  private enviar(payload: CategoriaPayload): void {
    const request = this.id ? this.service.update(this.id, payload) : this.service.create(payload);
    request.subscribe({
      next: () => this.router.navigate(['/admin/categorias']),
      error: (error) => {
        this.error.set(getApiError(error));
        this.saving.set(false);
      },
    });
  }
}
