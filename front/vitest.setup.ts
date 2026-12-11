// O runner atual usa Node sem origem de navegador; provê o armazenamento mínimo usado pelos testes da loja.
const dados = new Map<string, string>();
Object.defineProperty(globalThis, 'localStorage', {
  configurable: true,
  value: {
    getItem: (chave: string) => dados.get(chave) ?? null,
    setItem: (chave: string, valor: string) => dados.set(chave, String(valor)),
    removeItem: (chave: string) => { dados.delete(chave); },
    clear: () => dados.clear(),
  },
});
