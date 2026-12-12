package br.unitins.tp2.service;

import java.time.OffsetDateTime;
import java.util.*;
import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.*;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.SecurityContext;

@ApplicationScoped
public class DadosPessoaisService {
    @Inject EntityManager em;
    @Inject UsuarioRepository usuarios;
    @Inject KeycloakClient keycloak;

    @Transactional
    public Map<String,Object> exportar(SecurityContext context) {
        Usuario u=usuario(context);
        Cliente c=u.cliente;
        Map<String,Object> cadastro=new LinkedHashMap<>();
        cadastro.put("nome",c.nome); cadastro.put("email",c.email); cadastro.put("cpf",c.cpf);
        cadastro.put("telefone",c.telefone); cadastro.put("telefones",List.copyOf(c.telefones)); cadastro.put("dataNascimento",c.dataNascimento);
        cadastro.put("endereco",Map.of("cep",c.cep,"logradouro",c.logradouro,"bairro",c.bairro,"numero",c.numero,
                "complemento",Objects.toString(c.complemento,""),"cidade",c.municipio.nome,"uf",c.municipio.estado.sigla));
        List<Map<String,Object>> pedidos=new ArrayList<>();
        for(Pedido p:em.createQuery("select p from Pedido p left join fetch p.itens where p.cliente=:c order by p.dataHora",Pedido.class).setParameter("c",c).getResultList()){
            List<Map<String,Object>> itens=p.itens.stream().map(i->Map.<String,Object>of("produto",i.nomeProduto,"sku",Objects.toString(i.sku,""),"quantidade",i.quantidade,"precoUnitario",i.precoUnitario)).toList();
            pedidos.add(Map.of("id",p.getId(),"dataHora",p.dataHora,"status",p.status,"total",p.total,"itens",itens));
        }
        List<Map<String,Object>> avaliacoes=em.createQuery("select a from Avaliacao a where a.usuario=:u order by a.dataCadastro",Avaliacao.class).setParameter("u",u).getResultList().stream()
                .map(a->Map.<String,Object>of("produto",a.produto.getNome(),"nota",a.nota,"comentario",a.comentario,"status",a.status,"data",a.getDataCadastro())).toList();
        List<Map<String,Object>> cupons=em.createQuery("select x from CupomUso x where x.cliente=:c order by x.criadoEm",CupomUso.class).setParameter("c",c).getResultList().stream()
                .map(x->Map.<String,Object>of("codigo",x.cupom.codigo,"pedidoId",x.pedido.getId(),"status",x.status,"desconto",x.desconto,"data",x.criadoEm)).toList();
        return Map.of("geradoEm",OffsetDateTime.now(),"cadastro",cadastro,"pedidos",pedidos,"avaliacoes",avaliacoes,"cuponsUsados",cupons);
    }

    @Transactional
    public void excluir(SecurityContext context,String senhaAtual) {
        Usuario u=usuario(context); String keycloakId=u.keycloakId;
        // Permite repetir uma requisicao que teve resposta perdida: nada externo ou no banco se repete.
        if(u.anonimizadoEm!=null) return;
        KeycloakClient.Token confirmacao;
        try { confirmacao=keycloak.login(u.email,senhaAtual); }
        catch(KeycloakException e){if(e.getResponse().getStatus()==401)throw ValidationException.of("senhaAtual","Senha atual incorreta."); throw e;}
        try { keycloak.logout(confirmacao.refreshToken()); } catch(RuntimeException ignored) { }
        Cliente c=u.cliente;
        boolean emAndamento=em.createQuery("select count(p) from Pedido p where p.cliente=:c and (p.status=:aguardando or p.status in :enviar)",Long.class)
                .setParameter("c",c).setParameter("aguardando",StatusPedido.AGUARDANDO_PAGAMENTO).setParameter("enviar",StatusPedido.A_ENVIAR).getSingleResult()>0;
        if(emAndamento) throw new ConflitoException("Não é possível excluir a conta enquanto houver pedido aguardando pagamento ou envio.");
        OffsetDateTime agora=OffsetDateTime.now(); String original=c.email; String email="anonimizado-"+u.getId()+"@aurafit.invalid";
        u.ativo=false; u.nome="Cliente"; u.email=email; u.anonimizadoEm=agora;
        c.ativo=false; c.nome="Cliente"; c.email=email; c.cpf=null; c.dataNascimento=null; c.telefone="00000000000"; c.telefones.clear(); c.telefones.add("00000000000");
        c.cep="00000000"; c.logradouro="Endereço anonimizado"; c.bairro="Anonimizado"; c.numero="0"; c.complemento=null;
        em.createQuery("update Pedido p set p.nomeCliente='Cliente',p.cep='00000000',p.logradouro='Endereço anonimizado',p.numero='0',p.complemento=null,p.bairro='Anonimizado' where p.cliente=:c").setParameter("c",c).executeUpdate();
        List<EmailOutbox> pendentes=em.createQuery("select e from EmailOutbox e where lower(e.destinatario)=lower(:original) and e.enviadoEm is null",EmailOutbox.class)
                .setParameter("original",original).setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE).getResultList();
        for(EmailOutbox e:pendentes){e.destinatario=email;e.payload="{}";e.descartadoEm=agora;e.ultimoErro=null;}
        // RecuperacaoSenha guarda somente hash aleatorio; encerramos todos os tokens ainda ativos.
        em.createQuery("update RecuperacaoSenha r set r.encerradoEm=:agora where r.usuario=:u and r.encerradoEm is null").setParameter("agora",agora).setParameter("u",u).executeUpdate();
        em.flush();
        keycloak.logoutSessions(keycloakId);
        keycloak.disableUser(keycloakId);
    }

    private Usuario usuario(SecurityContext context){
        String sub=context.getUserPrincipal()==null?null:context.getUserPrincipal().getName();
        Usuario u=sub==null?null:usuarios.find("keycloakId",sub).firstResult();
        if(u==null || u.cliente==null || !u.perfis.contains(Perfil.CLIENTE) || u.perfis.contains(Perfil.ADMIN)) throw new jakarta.ws.rs.ForbiddenException();
        return u;
    }
}
