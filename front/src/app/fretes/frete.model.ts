import { TipoEntrega } from '../pedidos/pedido.service';

/** Siglas aceitas pela API (FreteService.UFS). */
export const UFS = ['AC', 'AL', 'AP', 'AM', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MT', 'MS', 'MG', 'PA', 'PB', 'PR',
  'PE', 'PI', 'RJ', 'RN', 'RS', 'RO', 'RR', 'SC', 'SP', 'SE', 'TO'] as const;

export const PESO_MAXIMO_G = 1_000_000;

/** Uma faixa da tabela de frete; `uf` null = todo o Brasil (vale onde a UF não tem faixa própria). */
export interface FaixaFrete {
  id: number; uf: string | null; pesoMinG: number; pesoMaxG: number; tipoEntrega: TipoEntrega;
  valor: number; diasUteis: number; ativo: boolean;
}
export type FaixaFretePayload = Omit<FaixaFrete, 'id'>;

export interface TabelaFrete { faixas: FaixaFrete[]; avisos: string[]; produtosSemPeso: number; }

/** `gratisAPartirDe` null = frete grátis desligado. */
export interface FreteConfig { gratisAPartirDe: number | null; gratisTipoEntrega: TipoEntrega; }
