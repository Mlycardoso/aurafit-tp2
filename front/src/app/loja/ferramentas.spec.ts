import { analisar, dosesParaMeta, indicesMelhores, metaProteina, recomendar } from './ferramentas';

const produto = (id: number, preco: number, peso: number, porcao: number, prot: number, kcal: number, extra: object = {}) =>
  ({ id, nome: `Whey ${id}`, preco, pesoGramas: peso, vendavel: true, marca: { nome: 'M' },
     nutricao: { porcaoG: porcao, proteinasG: prot, valorEnergeticoKcal: kcal, carboidratosG: 2, gordurasTotaisG: 1 }, ...extra }) as never;

describe('calculadora de proteina', () => {
  it('usa fatores de 1,2 a 2,0 g/kg conforme objetivo e atividade', () => {
    expect(metaProteina(70, 'MANTER', 'LEVE')).toEqual({ fator: 1.2, metaG: 84 });
    expect(metaProteina(70, 'MASSA', 'MODERADA')).toEqual({ fator: 1.8, metaG: 126 });
    expect(metaProteina(80, 'EMAGRECER', 'INTENSA')).toEqual({ fator: 2.0, metaG: 160 });
  });
  it('rejeita peso fora de 30 a 300 kg', () => {
    expect(metaProteina(0, 'MASSA', 'LEVE')).toBeNull();
    expect(metaProteina(500, 'MASSA', 'LEVE')).toBeNull();
  });
  it('conta as doses que faltam para a meta', () => {
    expect(dosesParaMeta(126, 95, 24)).toBe(2);
    expect(dosesParaMeta(126, 130, 24)).toBe(0);
    expect(dosesParaMeta(126, 0, 0)).toBe(0);
  });
});

describe('regras de recomendacao', () => {
  const itens = [
    produto(1, 100, 900, 30, 20, 120),                     // barato por grama
    produto(2, 300, 900, 30, 27, 105, { zeroLactose: true }), // isolado, mais proteina
    produto(3, 150, 900, 40, 31, 166),                     // maior dose
    produto(4, 90, 900, 30, 21, 125, { vendavel: false }), // fora de venda
  ].map(analisar).filter((x) => x !== null);

  it('ganhar massa prioriza proteina por dose', () => {
    expect(recomendar(itens, 'MASSA', null, null).map((r) => r.item.produto.id)).toEqual([3, 2, 1]);
  });
  it('emagrecer prioriza % de proteina e menos calorias', () => {
    expect(recomendar(itens, 'EMAGRECER', null, null)[0].item.produto.id).toBe(2);
  });
  it('manter prioriza o menor preco por grama de proteina', () => {
    expect(recomendar(itens, 'MANTER', null, null)[0].item.produto.id).toBe(1);
  });
  it('aplica restricao e orcamento e explica o motivo', () => {
    const sem = recomendar(itens, 'MASSA', 'SEM_LACTOSE', null);
    expect(sem.map((r) => r.item.produto.id)).toEqual([2]);
    expect(sem[0].motivo).toContain('zero lactose');
    expect(recomendar(itens, 'MASSA', null, 120).map((r) => r.item.produto.id)).toEqual([1]);
    expect(recomendar(itens.filter((i) => i.produto.id !== 2), 'MANTER', 'SEM_LACTOSE', null)).toEqual([]);
  });
  it('nunca recomenda produto fora de venda', () => {
    expect(recomendar(itens, 'MANTER', null, null).some((r) => r.item.produto.id === 4)).toBe(false);
  });
});

describe('comparador', () => {
  it('destaca o melhor valor da linha, com empate', () => {
    expect([...indicesMelhores([99, 149, 99], 'MENOR')]).toEqual([0, 2]);
    expect([...indicesMelhores([24, 27, null], 'MAIOR')]).toEqual([1]);
    expect(indicesMelhores([24], 'MAIOR').size).toBe(0);
  });
});
