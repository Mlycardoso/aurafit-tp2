package br.unitins.tp2.exception;

/**
 * Falha de uma consulta a servico externo com mensagem pronta para o usuario (sem detalhes tecnicos).
 * Status usados: 404 (nao encontrado na fonte), 429 (limite local de consultas) e 503 (fonte indisponivel).
 */
public class ServicoExternoException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int status;
    private final String titulo;

    public ServicoExternoException(int status, String titulo, String detalhe) {
        super(detalhe);
        this.status = status;
        this.titulo = titulo;
    }

    public int getStatus() { return status; }
    public String getTitulo() { return titulo; }

    public static ServicoExternoException naoEncontrado(String detalhe) {
        return new ServicoExternoException(404, "Não encontrado", detalhe);
    }

    public static ServicoExternoException limite(String detalhe) {
        return new ServicoExternoException(429, "Muitas consultas", detalhe);
    }

    public static ServicoExternoException indisponivel(String detalhe) {
        return new ServicoExternoException(503, "Serviço indisponível", detalhe);
    }
}
