package br.unitins.tp2.model;

import java.time.OffsetDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "avaliacao")
public class Avaliacao extends DefaultEntity {
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "produto_id", nullable = false)
    public Produto produto;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "usuario_id", nullable = false)
    public Usuario usuario;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "pedido_id", nullable = false)
    public Pedido pedido;
    @Column(nullable = false) public short nota;
    @Column(nullable = false, length = 1000) public String comentario;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12) public StatusAvaliacao status = StatusAvaliacao.PENDENTE;
    @Column(name = "moderado_em") public OffsetDateTime moderadoEm;
}
