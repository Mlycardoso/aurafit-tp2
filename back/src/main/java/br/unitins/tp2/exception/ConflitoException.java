package br.unitins.tp2.exception;

/** Operacao recusada pelo estado atual do registro (409), com mensagem pronta para o usuario. */
public class ConflitoException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ConflitoException(String detalhe) { super(detalhe); }
}
