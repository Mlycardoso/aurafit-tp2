import { avisosNutricao } from './nutricao';

describe('avisosNutricao', () => {
  const base = { porcaoG: 30, valorEnergeticoKcal: 120, carboidratosG: 3, proteinasG: 24, gordurasTotaisG: 1.5 };

  it('tabela coerente não gera aviso (arredondamento dentro de 15%)', () => {
    expect(avisosNutricao(base)).toEqual([]);
  });

  it('avisa porção fora de 15 a 60 g', () => {
    expect(avisosNutricao({ ...base, porcaoG: 100, proteinasG: 80, valorEnergeticoKcal: 345 })[0]).toContain('Porção de 100 g');
  });

  it('avisa proteína fora de 50% a 95% da porção', () => {
    expect(avisosNutricao({ ...base, proteinasG: 12, valorEnergeticoKcal: 72 }).join()).toContain('40% da porção');
  });

  it('avisa kcal distante de 4P + 4C + 9G', () => {
    expect(avisosNutricao({ ...base, valorEnergeticoKcal: 200 }).join()).toContain('difere mais de 15%');
  });

  it('avisa açúcares acima dos carboidratos e gorduras parciais acima do total', () => {
    const avisos = avisosNutricao({ ...base, acucaresTotaisG: 4, gordurasSaturadasG: 1, gordurasTransG: 1 });
    expect(avisos).toContain('Açúcares totais maiores que os carboidratos.');
    expect(avisos).toContain('Gorduras saturadas e trans somam mais que as gorduras totais.');
  });

  it('campos vazios não geram aviso', () => {
    expect(avisosNutricao({ porcaoG: '', proteinasG: null })).toEqual([]);
  });
});
