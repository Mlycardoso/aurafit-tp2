package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
@org.hibernate.annotations.DynamicUpdate
public class Produto extends DefaultEntity {

    @Column(length = 160)
    private String imagemChave;

    public String getImagemChave() { return imagemChave; }
    public void setImagemChave(String imagemChave) { this.imagemChave = imagemChave; }

    @Column(length = 80, nullable = false, unique = true)
    private String nome;

    @Column(length = 40, unique = true)
    private String sku;
    @Column(length = 60)
    private String sabor;
    private Integer pesoGramas;

    /** Codigo de barras (EAN-8, UPC-A, EAN-13 ou GTIN-14); unico quando preenchido (indice parcial na V5). */
    @Column(length = 14)
    private String gtin;

    public String getGtin() { return gtin; }
    public void setGtin(String gtin) { this.gtin = gtin; }

    /** Composicao (V6). Nos tres selos, null = nao informado (diferente de false). */
    @Column(name = "zero_lactose")
    private Boolean zeroLactose;
    @Column(name = "vegano")
    private Boolean vegano;
    @Column(name = "sem_acucar")
    private Boolean semAcucar;
    @Column(name = "ingredientes", length = 4000)
    private String ingredientes;

    /** Lazy: so o detalhe, a criacao e a edicao leem (as listas nao tocam na colecao). */
    @jakarta.persistence.ElementCollection
    @jakarta.persistence.CollectionTable(name = "produto_alergeno", joinColumns = @JoinColumn(name = "produto_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private java.util.Set<AlergenoProduto> alergenos = new java.util.HashSet<>();

    public Boolean getZeroLactose() { return zeroLactose; }
    public void setZeroLactose(Boolean zeroLactose) { this.zeroLactose = zeroLactose; }
    public Boolean getVegano() { return vegano; }
    public void setVegano(Boolean vegano) { this.vegano = vegano; }
    public Boolean getSemAcucar() { return semAcucar; }
    public void setSemAcucar(Boolean semAcucar) { this.semAcucar = semAcucar; }
    public String getIngredientes() { return ingredientes; }
    public void setIngredientes(String ingredientes) { this.ingredientes = ingredientes; }
    public java.util.Set<AlergenoProduto> getAlergenos() { return alergenos; }

    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getSabor() { return sabor; }
    public void setSabor(String sabor) { this.sabor = sabor; }
    public Integer getPesoGramas() { return pesoGramas; }
    public void setPesoGramas(Integer pesoGramas) { this.pesoGramas = pesoGramas; }

    @Column(length = 255)
    private String descricao;

    @Column(precision = 10, scale = 2, nullable = false)
    private BigDecimal preco;

    @Column(nullable = false)
    private Integer estoque;

    @Column(nullable = false)
    private Boolean ativo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    @ManyToOne
    @JoinColumn(name = "id_marca")
    private Marca marca;

    @ManyToMany
    @JoinTable(name = "produto_fornecedor",
            joinColumns = @JoinColumn(name = "produto_id"),
            inverseJoinColumns = @JoinColumn(name = "fornecedor_id"))
    private List<Fornecedor> fornecedores = new ArrayList<>();

    public List<Fornecedor> getFornecedores() { return fornecedores; }

    public Marca getMarca() { return marca; }

    public void setMarca(Marca marca) { this.marca = marca; }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public void setPreco(BigDecimal preco) {
        this.preco = preco;
    }

    public Integer getEstoque() {
        return estoque;
    }

    public void setEstoque(Integer estoque) {
        this.estoque = estoque;
    }

    public Boolean getAtivo() {
        return ativo;
    }

    public void setAtivo(Boolean ativo) {
        this.ativo = ativo;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public void setCategoria(Categoria categoria) {
        this.categoria = categoria;
    }

    /**
     * Regra unica de produto a venda: produto ativo, categoria ativa e marca ativa (ou sem marca).
     * Mantenha igual a {@code ProdutoRepository.CONDICAO_A_VENDA}.
     */
    public boolean estaAVenda() {
        return Boolean.TRUE.equals(ativo)
                && categoria != null && Boolean.TRUE.equals(categoria.getAtivo())
                && (marca == null || Boolean.TRUE.equals(marca.getAtivo()));
    }

    /** Sem peso nao ha como calcular o frete por faixa: o produto fica fora de venda ate o admin cadastrar o peso. */
    public boolean temPeso() {
        return pesoGramas != null && pesoGramas > 0;
    }
}
