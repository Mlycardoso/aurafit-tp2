export type TipoCupom = 'PERCENTUAL' | 'VALOR_FIXO';
export type SituacaoCupom = 'VALENDO' | 'AGENDADO' | 'EXPIRADO' | 'ESGOTADO' | 'INATIVO';

/** Datas em AAAA-MM-DD (dias inclusivos no fuso de São Paulo); null = sem limite. */
export interface CupomPayload {
  codigo: string; descricao: string | null; tipo: TipoCupom; valor: number; valorMinimo: number | null;
  validoDe: string | null; validoAte: string | null; limiteTotal: number | null; limitePorCliente: number | null; ativo: boolean;
}

export interface Cupom extends CupomPayload {
  id: number; usosReservados: number; usosConfirmados: number; situacao: SituacaoCupom;
}

export const NOMES_SITUACAO: Record<SituacaoCupom, string> = {
  VALENDO: 'Valendo', AGENDADO: 'Agendado', EXPIRADO: 'Expirado', ESGOTADO: 'Esgotado', INATIVO: 'Inativo',
};
