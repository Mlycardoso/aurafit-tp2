import { defineConfig } from 'vitest/config';

// Lido pelo builder do Angular (`runnerConfig: true` em angular.json).
// Por padrão o Vitest abre um worker por núcleo, cada um com seu jsdom; em máquinas com pouca
// memória livre isso leva a swap e a timeouts aleatórios de 5 s. Poucos workers deixam a suíte
// completa estável sem aumentar o tempo limite dos testes.
export default defineConfig({
  test: {
    maxWorkers: 3,
    setupFiles: ['./vitest.setup.ts'],
  },
});
