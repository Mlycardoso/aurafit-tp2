package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Uma tentativa de pagamento de um pedido (V10). Dados de cartao nunca chegam aqui: so bandeira e
 * 4 ultimos digitos. Nunca grave token, numero, CVV ou a resposta bruta do gateway.
 */
@Entity
@Table(name = "pagamento")
public class Pagamento {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "pedido_id", nullable = false)
    public Pedido pedido;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    public TipoGateway gateway;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10)
    public FormaPagamento forma;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    public StatusPagamento status;
    @Column(name = "status_detalhe", length = 60)
    public String statusDetalhe;
    /** Gerada e gravada antes de chamar o gateway: repetir a chamada nao duplica a cobranca. */
    @Column(name = "idempotency_key", nullable = false, unique = true)
    public UUID idempotencyKey;
    @Column(name = "gateway_order_id", length = 64)
    public String gatewayOrderId;
    @Column(name = "gateway_payment_id", length = 64)
    public String gatewayPaymentId;
    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal valor;
    public Integer parcelas;
    @Column(length = 30)
    public String bandeira;
    @Column(length = 4)
    public String ultimos4;
    @Column(name = "pix_copia_cola", length = 2048)
    public String pixCopiaCola;
    @Column(name = "boleto_url", length = 500)
    public String boletoUrl;
    @Column(name = "boleto_linha", length = 80)
    public String boletoLinha;
    @Column(name = "expira_em")
    public OffsetDateTime expiraEm;
    /** Texto curto e amigavel para o cliente; nunca o retorno bruto do gateway. */
    @Column(length = 160)
    public String motivo;
    @Column(name = "criado_em", nullable = false)
    public OffsetDateTime criadoEm;
    @Column(name = "atualizado_em", nullable = false)
    public OffsetDateTime atualizadoEm;
    @Column(name = "aprovado_em")
    public OffsetDateTime aprovadoEm;
    @Column(name = "reembolsado_em")
    public OffsetDateTime reembolsadoEm;
    @Column(name = "reembolso_idempotency_key", unique = true)
    public UUID reembolsoIdempotencyKey;
    @Column(name = "reembolso_processando", nullable = false)
    public boolean reembolsoProcessando;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "reembolsado_por_id")
    public Usuario reembolsadoPor;
    @Version @Column(nullable = false)
    public long versao;
}
