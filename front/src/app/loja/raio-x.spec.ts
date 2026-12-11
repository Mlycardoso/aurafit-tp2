import { calcularRaioX } from './raio-x';

const n = (porcaoG: number, proteinasG: number) => ({ porcaoG, proteinasG, valorEnergeticoKcal: 0, carboidratosG: 0, gordurasTotaisG: 0 }) as never;

describe('calcularRaioX', () => {
  it('calcula proteina por dose, % e preco por grama de proteina', () => {
    const r = calcularRaioX(99, 1000, n(30, 23))!;
    expect(r.proteinaDoseG).toBe(23);
    expect(r.proteinaPercentual).toBeCloseTo(76.67, 1);
    // 1000/30 doses x 23 g = 766,7 g de proteina; 99 / 766,7
    expect(r.precoPorGramaProteina!).toBeCloseTo(0.1291, 3);
  });

  it('sem peso nao calcula o preco por grama', () => {
    expect(calcularRaioX(99, null, n(30, 23))!.precoPorGramaProteina).toBeNull();
  });

  it('sem tabela ou com porcao invalida nao mostra nada', () => {
    expect(calcularRaioX(99, 900, null)).toBeNull();
    expect(calcularRaioX(99, 900, n(0, 23))).toBeNull();
  });
});
