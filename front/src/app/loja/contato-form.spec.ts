import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ContatoForm } from './contato-form';

describe('ContatoForm', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ContatoForm], providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  it('nao envia com campos invalidos', () => {
    const c = TestBed.createComponent(ContatoForm).componentInstance;
    c.enviar();
    http.expectNone(() => true);
  });

  it('envia e mostra a confirmacao', () => {
    const f = TestBed.createComponent(ContatoForm);
    const c = f.componentInstance;
    c.form.setValue({ nome: 'Ana Teste', email: 'ana@example.com', assunto: 'Entrega', mensagem: 'Qual o prazo para Palmas?' });
    c.enviar();
    const req = http.expectOne((r) => r.url.endsWith('/contato'));
    expect(req.request.body.assunto).toBe('Entrega');
    req.flush(null, { status: 202, statusText: 'Accepted' });
    expect(c.enviado()).toBe(true);
  });

  it('explica o limite de tentativas', () => {
    const c = TestBed.createComponent(ContatoForm).componentInstance;
    c.form.setValue({ nome: 'Ana Teste', email: 'ana@example.com', assunto: 'Entrega', mensagem: 'Qual o prazo para Palmas?' });
    c.enviar();
    http.expectOne(() => true).flush({}, { status: 429, statusText: 'Too Many' });
    expect(c.erro()).toContain('Aguarde');
  });
});
