import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AdminBarra } from './admin-barra';
import { AuthService } from '../auth/auth.service';

describe('AdminBarra', () => {
  function criar(admin: boolean, produtoId: number | null = null) {
    TestBed.configureTestingModule({
      imports: [AdminBarra],
      providers: [provideRouter([]), { provide: AuthService, useValue: { isAdmin: () => admin } }],
    });
    const fixture = TestBed.createComponent(AdminBarra);
    fixture.componentRef.setInput('produtoId', produtoId);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('nao aparece para cliente', () => {
    expect(criar(false, 5).textContent?.trim()).toBe('');
  });

  it('mostra o aviso e o retorno ao painel para admin', () => {
    const el = criar(true);
    expect(el.textContent).toContain('Você está vendo a loja como administrador.');
    expect(el.querySelector('a[href="/admin"]')?.textContent).toContain('Voltar ao painel');
    expect(el.textContent).not.toContain('Editar no painel');
  });

  it('na pagina do produto oferece editar no painel', () => {
    const el = criar(true, 5);
    expect(el.querySelector('a[href="/admin/produtos/editar/5"]')?.textContent).toContain('Editar no painel');
  });
});
