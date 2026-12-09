/** Texto do aviso antes de inativar uma categoria ou marca (a quantidade vem da API). */
export function avisoInativacao(tipo: 'categoria' | 'marca', nome: string, produtosAVenda: number): string {
  const efeito = produtosAVenda === 0
    ? 'Nenhum produto à venda deixará de aparecer na loja.'
    : produtosAVenda === 1
      ? '1 produto deixará de aparecer na loja.'
      : `${produtosAVenda} produtos deixarão de aparecer na loja.`;
  return `Inativar a ${tipo} "${nome}"? ${efeito} Os produtos e vínculos são preservados e voltam com a reativação.`;
}
