import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminAvaliacoes } from './admin-avaliacoes';
import { API_BASE_URL } from '../auth/auth.service';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

describe('AdminAvaliacoes', () => {
  let http: HttpTestingController;
  beforeEach(() => { TestBed.configureTestingModule({ imports:[AdminAvaliacoes], providers:[provideHttpClient(),provideHttpClientTesting()] }); http=TestBed.inject(HttpTestingController); });
  afterEach(() => http.verify());
  it('lista, filtra e atualiza uma avaliação moderada na linha atual', () => {
    const fixture=TestBed.createComponent(AdminAvaliacoes); fixture.detectChanges();
    const req=http.expectOne(r=>r.url===`${API_BASE_URL}/admin/avaliacoes`); req.flush({items:[{id:7,produto:'Whey teste',nota:5,comentario:'Boa mistura',autor:'Maria',status:'PENDENTE',data:'2026-12-12'}],page:0,totalPages:1});
    fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('Boa mistura');
    const aprovar=fixture.nativeElement.querySelector('button') as HTMLButtonElement; aprovar.click();
    const patch=http.expectOne(`${API_BASE_URL}/admin/avaliacoes/7/aprovar`); patch.flush({id:7,produto:'Whey teste',nota:5,comentario:'Boa mistura',autor:'Maria',status:'APROVADA',data:'2026-12-12'});
    fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('APROVADA');
  });
});
