package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Tabela nutricional por porcao, 1:1 com o produto (produto_id e PK e FK). Schema em V5__nutricao_e_gtin.sql;
 * o {@code @Check} repete as regras fisicas para os perfis dev e test, em que o Hibernate gera o schema.
 * Nao ha mapeamento do lado do Produto, para listas de produtos nao carregarem a tabela.
 */
@Entity
@Table(name = "produto_nutricao")
@Check(constraints = "porcao_g > 0 and proteinas_g <= porcao_g and valor_energetico_kcal >= 0 and carboidratos_g >= 0"
        + " and proteinas_g >= 0 and gorduras_totais_g >= 0")
public class ProdutoNutricao {

    @Id
    @Column(name = "produto_id")
    private Long produtoId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Produto produto;

    @Column(name = "porcao_g", precision = 6, scale = 2, nullable = false)
    private BigDecimal porcaoG;

    @Column(name = "medida_caseira", length = 60)
    private String medidaCaseira;

    @Column(name = "valor_energetico_kcal", precision = 7, scale = 2, nullable = false)
    private BigDecimal valorEnergeticoKcal;

    @Column(name = "carboidratos_g", precision = 6, scale = 2, nullable = false)
    private BigDecimal carboidratosG;

    @Column(name = "acucares_totais_g", precision = 6, scale = 2)
    private BigDecimal acucaresTotaisG;

    @Column(name = "acucares_adicionados_g", precision = 6, scale = 2)
    private BigDecimal acucaresAdicionadosG;

    @Column(name = "proteinas_g", precision = 6, scale = 2, nullable = false)
    private BigDecimal proteinasG;

    @Column(name = "gorduras_totais_g", precision = 6, scale = 2, nullable = false)
    private BigDecimal gordurasTotaisG;

    @Column(name = "gorduras_saturadas_g", precision = 6, scale = 2)
    private BigDecimal gordurasSaturadasG;

    @Column(name = "gorduras_trans_g", precision = 6, scale = 2)
    private BigDecimal gordurasTransG;

    @Column(name = "fibra_alimentar_g", precision = 6, scale = 2)
    private BigDecimal fibraAlimentarG;

    @Column(name = "sodio_mg", precision = 8, scale = 2)
    private BigDecimal sodioMg;

    @Enumerated(EnumType.STRING)
    @Column(name = "fonte", length = 20, nullable = false)
    private FonteNutricao fonte;

    @Column(name = "importado_em")
    private LocalDateTime importadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @PrePersist
    @PreUpdate
    void marcarAtualizacao() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getProdutoId() { return produtoId; }
    public Produto getProduto() { return produto; }
    public void setProduto(Produto produto) { this.produto = produto; }
    public BigDecimal getPorcaoG() { return porcaoG; }
    public void setPorcaoG(BigDecimal porcaoG) { this.porcaoG = porcaoG; }
    public String getMedidaCaseira() { return medidaCaseira; }
    public void setMedidaCaseira(String medidaCaseira) { this.medidaCaseira = medidaCaseira; }
    public BigDecimal getValorEnergeticoKcal() { return valorEnergeticoKcal; }
    public void setValorEnergeticoKcal(BigDecimal valorEnergeticoKcal) { this.valorEnergeticoKcal = valorEnergeticoKcal; }
    public BigDecimal getCarboidratosG() { return carboidratosG; }
    public void setCarboidratosG(BigDecimal carboidratosG) { this.carboidratosG = carboidratosG; }
    public BigDecimal getAcucaresTotaisG() { return acucaresTotaisG; }
    public void setAcucaresTotaisG(BigDecimal acucaresTotaisG) { this.acucaresTotaisG = acucaresTotaisG; }
    public BigDecimal getAcucaresAdicionadosG() { return acucaresAdicionadosG; }
    public void setAcucaresAdicionadosG(BigDecimal acucaresAdicionadosG) { this.acucaresAdicionadosG = acucaresAdicionadosG; }
    public BigDecimal getProteinasG() { return proteinasG; }
    public void setProteinasG(BigDecimal proteinasG) { this.proteinasG = proteinasG; }
    public BigDecimal getGordurasTotaisG() { return gordurasTotaisG; }
    public void setGordurasTotaisG(BigDecimal gordurasTotaisG) { this.gordurasTotaisG = gordurasTotaisG; }
    public BigDecimal getGordurasSaturadasG() { return gordurasSaturadasG; }
    public void setGordurasSaturadasG(BigDecimal gordurasSaturadasG) { this.gordurasSaturadasG = gordurasSaturadasG; }
    public BigDecimal getGordurasTransG() { return gordurasTransG; }
    public void setGordurasTransG(BigDecimal gordurasTransG) { this.gordurasTransG = gordurasTransG; }
    public BigDecimal getFibraAlimentarG() { return fibraAlimentarG; }
    public void setFibraAlimentarG(BigDecimal fibraAlimentarG) { this.fibraAlimentarG = fibraAlimentarG; }
    public BigDecimal getSodioMg() { return sodioMg; }
    public void setSodioMg(BigDecimal sodioMg) { this.sodioMg = sodioMg; }
    public FonteNutricao getFonte() { return fonte; }
    public void setFonte(FonteNutricao fonte) { this.fonte = fonte; }
    public LocalDateTime getImportadoEm() { return importadoEm; }
    public void setImportadoEm(LocalDateTime importadoEm) { this.importadoEm = importadoEm; }
    public LocalDateTime getAtualizadoEm() { return atualizadoEm; }
}
