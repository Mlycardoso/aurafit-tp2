package br.unitins.tp2.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import br.unitins.tp2.dto.AvaliacaoDTOs;
import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.*;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.SecurityContext;

@ApplicationScoped
public class AvaliacaoService {
    @Inject EntityManager em;
    @Inject UsuarioRepository usuarios;

    @Transactional
    public PageResponse<AvaliacaoDTOs.Publica> publicas(long produtoId, int page, int pageSize) {
        long total = em.createQuery("select count(a) from Avaliacao a where a.produto.id=:id and a.status=:s", Long.class)
                .setParameter("id", produtoId).setParameter("s", StatusAvaliacao.APROVADA).getSingleResult();
        List<Avaliacao> itens = em.createQuery("select a from Avaliacao a join fetch a.usuario where a.produto.id=:id and a.status=:s order by a.dataCadastro desc, a.id desc", Avaliacao.class)
                .setParameter("id", produtoId).setParameter("s", StatusAvaliacao.APROVADA)
                .setFirstResult(page * pageSize).setMaxResults(pageSize).getResultList();
        return PageResponse.of(itens, page, pageSize, total, a -> new AvaliacaoDTOs.Publica(a.getId(), nomePublico(a.usuario), a.nota, a.comentario, a.getDataCadastro()));
    }

    @Transactional
    public AvaliacaoDTOs.Elegibilidade elegibilidade(SecurityContext context, long produtoId) {
        Usuario u = usuario(context);
        List<Long> pedidos = em.createQuery("select distinct p.id from ItemPedido i join i.pedido p where p.cliente=:cliente and p.status=:enviado and i.produto.id=:produto order by p.id desc", Long.class)
                .setParameter("cliente", u.cliente).setParameter("enviado", StatusPedido.ENVIADO).setParameter("produto", produtoId).setMaxResults(1).getResultList();
        boolean ja = em.createQuery("select count(a) from Avaliacao a where a.usuario=:u and a.produto.id=:p", Long.class)
                .setParameter("u", u).setParameter("p", produtoId).getSingleResult() > 0;
        return new AvaliacaoDTOs.Elegibilidade(!pedidos.isEmpty() && !ja, ja, pedidos.isEmpty()?null:pedidos.getFirst());
    }

    @Transactional
    public AvaliacaoDTOs.Publica criar(SecurityContext context, long produtoId, AvaliacaoDTOs.Criar dto) {
        Usuario u = usuario(context);
        if (dto.nota() == null || dto.nota() < 1 || dto.nota() > 5) throw ValidationException.of("nota", "A nota deve ser de 1 a 5.");
        if (em.createQuery("select count(i) from ItemPedido i join i.pedido p where p.cliente=:cliente and p.status=:s and i.produto.id=:p and p.id=:pedido", Long.class)
                .setParameter("cliente", u.cliente).setParameter("s", StatusPedido.ENVIADO).setParameter("p", produtoId).setParameter("pedido", dto.pedidoId()).getSingleResult() == 0)
            throw new jakarta.ws.rs.ForbiddenException("Somente compradores com pedido enviado deste produto podem avaliar.");
        if (em.createQuery("select count(a) from Avaliacao a where a.usuario=:u and a.produto.id=:p", Long.class).setParameter("u", u).setParameter("p", produtoId).getSingleResult() > 0)
            throw new ConflitoException("Você já avaliou este produto.");
        Produto produto = em.find(Produto.class, produtoId);
        if (produto == null) throw new NotFoundException("Produto não encontrado.");
        Pedido pedido = em.find(Pedido.class, dto.pedidoId());
        Avaliacao a = new Avaliacao(); a.produto=produto; a.usuario=u; a.pedido=pedido; a.nota=dto.nota().shortValue(); a.comentario=dto.comentario().strip(); a.status=StatusAvaliacao.PENDENTE;
        em.persist(a); em.flush();
        return new AvaliacaoDTOs.Publica(a.getId(), nomePublico(u), a.nota, a.comentario, a.getDataCadastro());
    }

    @Transactional
    public PageResponse<AvaliacaoDTOs.Admin> admin(StatusAvaliacao status, int page, int size) {
        String filtro = status == null ? "" : " where a.status=:s";
        var q = em.createQuery("select a from Avaliacao a join fetch a.usuario join fetch a.produto order by a.dataCadastro desc", Avaliacao.class);
        var count = em.createQuery("select count(a) from Avaliacao a" + filtro, Long.class);
        if(status!=null) { q=em.createQuery("select a from Avaliacao a join fetch a.usuario join fetch a.produto where a.status=:s order by a.dataCadastro desc", Avaliacao.class).setParameter("s",status); count.setParameter("s",status); }
        List<Avaliacao> rows=q.setFirstResult(page*size).setMaxResults(size).getResultList(); long total=count.getSingleResult();
        return PageResponse.of(rows,page,size,total,a->new AvaliacaoDTOs.Admin(a.getId(),a.produto.getId(),a.produto.getNome(),a.nota,a.comentario,nomePublico(a.usuario),a.pedido.getId(),a.status,a.getDataCadastro(),a.moderadoEm));
    }

    @Transactional public AvaliacaoDTOs.Admin moderar(long id, StatusAvaliacao destino) {
        if (destino == StatusAvaliacao.PENDENTE) throw ValidationException.of("status", "A avaliação deve ser aprovada ou ocultada.");
        Avaliacao a=em.find(Avaliacao.class,id); if(a==null) throw new NotFoundException("Avaliação não encontrada.");
        a.status=destino; a.moderadoEm=OffsetDateTime.now(); em.flush();
        return new AvaliacaoDTOs.Admin(a.getId(),a.produto.getId(),a.produto.getNome(),a.nota,a.comentario,nomePublico(a.usuario),a.pedido.getId(),a.status,a.getDataCadastro(),a.moderadoEm);
    }

    @Transactional
    public Map<Long, Object[]> resumos(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return em.createQuery("select a.produto.id, avg(a.nota), count(a) from Avaliacao a where a.produto.id in :ids and a.status=:s group by a.produto.id", Object[].class)
                .setParameter("ids",ids).setParameter("s",StatusAvaliacao.APROVADA).getResultList().stream().collect(Collectors.toMap(r->(Long)r[0],r->new Object[]{r[1],r[2]}));
    }
    private Usuario usuario(SecurityContext c) {
        String sub=c.getUserPrincipal()==null?null:c.getUserPrincipal().getName();
        Usuario u=sub==null?null:usuarios.find("keycloakId",sub).firstResult();
        if(u==null || u.cliente==null || !u.perfis.contains(Perfil.CLIENTE) || u.perfis.contains(Perfil.ADMIN)) throw new jakarta.ws.rs.ForbiddenException();
        return u;
    }
    static String nomePublico(Usuario u) { if(u==null || !u.ativo) return "Cliente"; String n=u.nome==null?"":u.nome.strip(); int i=n.indexOf(' '); return i<0?n:n.substring(0,i); }
}
