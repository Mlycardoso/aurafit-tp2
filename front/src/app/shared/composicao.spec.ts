import { declaracaoAlergenos, seloDoForm, seloParaForm } from './composicao';

describe('composicao', () => {
  it('monta as frases de alergênicos no estilo do rótulo', () => {
    expect(declaracaoAlergenos([
      { alergeno: 'LEITE', tipo: 'CONTEM' }, { alergeno: 'SOJA', tipo: 'CONTEM' }, { alergeno: 'GLUTEN', tipo: 'PODE_CONTER' },
    ])).toEqual(['Alérgicos: contém leite e soja.', 'Pode conter glúten.']);
    expect(declaracaoAlergenos([{ alergeno: 'OVO', tipo: 'PODE_CONTER' }, { alergeno: 'CASTANHAS', tipo: 'PODE_CONTER' },
      { alergeno: 'AMENDOIM', tipo: 'PODE_CONTER' }])).toEqual(['Alérgicos: pode conter ovo, castanhas e amendoim.']);
    expect(declaracaoAlergenos([])).toEqual([]);
  });

  it('selo tri-estado: vazio é "não informado", diferente de "não"', () => {
    expect(seloParaForm(null)).toBe('');
    expect(seloParaForm(false)).toBe('nao');
    expect(seloDoForm('')).toBeNull();
    expect(seloDoForm('nao')).toBe(false);
    expect(seloDoForm('sim')).toBe(true);
  });
});
