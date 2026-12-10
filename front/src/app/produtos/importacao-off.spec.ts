import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Observable, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import {
  ImportacaoOff, Por100g, ValoresAtuais, compararComAtual, erroImportacao, montarAplicacao, porcaoValida, tabelaPorPorcao,
} from './importacao-off';
import { ImportacaoOffPainel } from './importacao-off-painel';
import { ProdutoService } from './produto.service';

const POR100G: Por100g = {
  valorEnergeticoKcal: 400, carboidratosG: 10, acucaresTotaisG: 5, acucaresAdicionadosG: null, proteinasG: 80,
  gordurasTotaisG: 6.5, gordurasSaturadasG: 3, gordurasTransG: null, fibraAlimentarG: null, sodioMg: 150,
};
const base = (extra: Partial<ImportacaoOff> = {}): ImportacaoOff => ({
  gtin: '7891234567895', nomeProduto: 'Whey Teste', marca: 'Marca Fictícia', nutricao: null, por100g: POR100G,
  ingredientes: 'Proteína do soro do leite (fictício).', alergenos: [{ alergeno: 'LEITE', tipo: 'CONTEM' }],
  alergenosNaoMapeados: ['en:mustard'], zeroLactose: null, vegano: true, semAcucar: null,
  avisos: ['O Open Food Facts não informa a porção em gramas. Informe a porção do rótulo para calcular a tabela a partir dos valores por 100 g.'],
  importadoEm: '2026-12-10T15:00:00', atribuicao: 'Dados do Open Food Facts (ODbL).', ...extra,
});
const atualVazio: ValoresAtuais = { nutricao: null, ingredientes: '', alergenos: {}, zeroLactose: '', vegano: 'nao', semAcucar: '' };

describe('importacao do Open Food Facts (regras)', () => {
  it('calcula a tabela por porcao a partir de 100 g com duas casas', () => {
    const t = tabelaPorPorcao(POR100G, 30, '2026-12-10T15:00:00');
    expect(t).toEqual(expect.objectContaining({ porcaoG: 30, valorEnergeticoKcal: 120, carboidratosG: 3, proteinasG: 24,
      gordurasTotaisG: 1.95, sodioMg: 45, acucaresAdicionadosG: null, fonte: 'OPEN_FOOD_FACTS', importadoEm: '2026-12-10T15:00:00' }));
    expect(tabelaPorPorcao({ ...POR100G, proteinasG: 77.7 }, 33.3, 'x').proteinasG).toBe(25.87);
  });

  it('valida a porcao informada pelo admin', () => {
    expect(porcaoValida('30')).toBe(30);
    expect(porcaoValida('32,5')).toBe(32.5);
    expect(porcaoValida('0.29')).toBe(0.29);
    for (const invalida of ['', '0', '-1', '501', 'abc', '30.123']) expect(porcaoValida(invalida)).toBeNull();
  });

  it('sem porcao nao aplica tabela; com porcao valida aplica a calculada', () => {
    expect(montarAplicacao(base(), '').nutricao).toBeNull();
    expect(montarAplicacao(base(), '30').nutricao?.proteinasG).toBe(24);
    // Tabela pronta da API tem prioridade.
    const pronta = { ...tabelaPorPorcao(POR100G, 25, 'x'), porcaoG: 25 };
    expect(montarAplicacao(base({ nutricao: pronta }), '30').nutricao).toBe(pronta);
  });

  it('selos so viram sim e listas vazias mantem o atual', () => {
    const a = montarAplicacao(base({ alergenos: [], ingredientes: null }), '');
    expect(a.alergenos).toBeNull();
    expect(a.ingredientes).toBeNull();
    expect(a.vegano).toBe(true);
    expect(a.zeroLactose).toBeNull();
  });

  it('compara atual x importado e destaca o que muda', () => {
    const linhas = compararComAtual({ ...atualVazio, nutricao: { porcaoG: 30, proteinasG: 20 } }, montarAplicacao(base(), '30'));
    const linha = (campo: string) => linhas.find((l) => l.campo === campo)!;
    expect(linha('Proteínas')).toEqual(expect.objectContaining({ atual: '20 g', importado: '24 g', muda: true }));
    expect(linha('Porção')).toEqual(expect.objectContaining({ muda: false }));
    expect(linha('Medida caseira').importado).toContain('mantém o atual');
    expect(linha('Vegano')).toEqual(expect.objectContaining({ atual: 'Não', importado: 'Sim', muda: true }));
    expect(linha('Zero lactose').importado).toContain('mantém o atual');
    expect(linha('Alergênicos')).toEqual(expect.objectContaining({ atual: 'Nenhum declarado', importado: 'Leite (contém)', muda: true }));
  });

  it('mensagens amigaveis para 404, 429 e 503', () => {
    const erro = (status: number, detail?: string) => new HttpErrorResponse({ status, error: detail ? { detail } : null });
    expect(erroImportacao(erro(404))).toContain('Produto não encontrado no Open Food Facts');
    expect(erroImportacao(erro(429))).toContain('Aguarde um minuto');
    expect(erroImportacao(erro(503))).toContain('preencha a tabela manualmente');
    expect(erroImportacao(erro(503, 'Mensagem da API.'))).toBe('Mensagem da API.');
    expect(erroImportacao(new HttpErrorResponse({ status: 400, error: { errors: [{ field: 'gtin', message: 'GTIN inválido.' }] } }))).toBe('GTIN inválido.');
  });
});

describe('ImportacaoOffPainel', () => {
  function criar(resposta: Observable<ImportacaoOff>) {
    const importarOpenFoodFacts = vi.fn().mockReturnValue(resposta);
    TestBed.configureTestingModule({ imports: [ImportacaoOffPainel], providers: [{ provide: ProdutoService, useValue: { importarOpenFoodFacts } }] });
    const fixture = TestBed.createComponent(ImportacaoOffPainel);
    fixture.componentRef.setInput('gtin', '7891234567895');
    fixture.componentRef.setInput('atual', atualVazio);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement, importarOpenFoodFacts };
  }
  const botao = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto)) as HTMLButtonElement;

  it('pede a porcao, recalcula com avisos e aplica so ao clicar', () => {
    const { fixture, el, importarOpenFoodFacts } = criar(of(base()));
    const aplicado = vi.fn();
    fixture.componentInstance.aplicar.subscribe(aplicado);
    expect(importarOpenFoodFacts).toHaveBeenCalledWith('7891234567895');
    expect(el.textContent).toContain('Alergênicos fora da lista da loja');
    expect(el.querySelector('.fora-lista code')?.textContent).toBe('en:mustard');
    expect(el.textContent).toContain('ODbL');
    const porcao = el.querySelector('#off-porcao') as HTMLInputElement;
    expect(porcao).toBeTruthy();
    porcao.value = '30';
    porcao.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(el.textContent).toContain('Tabela calculada a partir dos valores por 100 g');
    expect([...el.querySelectorAll('tr.muda th')].map((t) => t.textContent)).toContain('Proteínas');
    expect(aplicado).not.toHaveBeenCalled();
    botao(el, 'Aplicar ao formulário').click();
    expect(aplicado).toHaveBeenCalledWith(expect.objectContaining({ nutricao: expect.objectContaining({ porcaoG: 30, proteinasG: 24 }), vegano: true }));
  });

  it('descartar so avisa o formulario', () => {
    const { fixture, el } = criar(of(base()));
    const descartado = vi.fn();
    fixture.componentInstance.descartar.subscribe(descartado);
    botao(el, 'Descartar').click();
    expect(descartado).toHaveBeenCalled();
  });

  it('mostra a mensagem amigavel do 429', () => {
    const { el } = criar(throwError(() => new HttpErrorResponse({ status: 429 })));
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Aguarde um minuto');
    expect(botao(el, 'Aplicar')).toBeUndefined();
  });
});
