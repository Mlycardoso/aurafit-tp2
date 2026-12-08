import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { FornecedorLista } from './fornecedor-lista';
import { FornecedorService } from './fornecedor.service';

describe('FornecedorLista', () => {
  const fornecedor = {id: 1, nome: 'Fornecedor Teste', email: 'teste@example.com',
    municipio: {nome: 'Palmas', estado: {sigla: 'TO'}}};
  let service: {listar: ReturnType<typeof vi.fn>; inativar: ReturnType<typeof vi.fn>};

  beforeEach(() => {
    service = {
      listar: vi.fn().mockReturnValue(of({items: [fornecedor], page: 0, totalPages: 1, totalItems: 1})),
      inativar: vi.fn().mockReturnValue(of(undefined))
    };
    TestBed.configureTestingModule({
      imports: [FornecedorLista], providers: [provideRouter([]), {provide: FornecedorService, useValue: service}]
    });
  });
  afterEach(() => vi.restoreAllMocks());

  it('respeita cancelamento e confirma a inativacao pela tela', async () => {
    const fixture = TestBed.createComponent(FornecedorLista);
    fixture.detectChanges();
    await vi.waitFor(() => expect(service.listar).toHaveBeenCalled());
    fixture.detectChanges();
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const button = fixture.nativeElement.querySelector('[title="Inativar fornecedor"]') as HTMLButtonElement;
    button.click();
    expect(service.inativar).not.toHaveBeenCalled();
    confirm.mockReturnValue(true);
    button.click();
    expect(service.inativar).toHaveBeenCalledWith(1);
    fixture.destroy();
  });

  it('busca apenas o ultimo texto digitado', async () => {
    const fixture = TestBed.createComponent(FornecedorLista);
    fixture.detectChanges();
    await vi.waitFor(() => expect(service.listar).toHaveBeenCalled());
    const input = fixture.nativeElement.querySelector('input') as HTMLInputElement;
    input.value = 'A'; input.dispatchEvent(new Event('input'));
    input.value = 'Ana'; input.dispatchEvent(new Event('input'));
    await vi.waitFor(() => expect(service.listar).toHaveBeenLastCalledWith('Ana', 0));
    expect(service.listar).not.toHaveBeenCalledWith('A', 0);
    fixture.destroy();
  });
});
