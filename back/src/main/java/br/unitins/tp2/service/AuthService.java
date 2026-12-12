package br.unitins.tp2.service;

import java.util.List;
import java.util.Locale;

import br.unitins.tp2.dto.AuthDTOs;
import br.unitins.tp2.dto.ClienteRequestDTO;
import br.unitins.tp2.dto.ClienteResponseDTO;
import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.SecurityContext;

@ApplicationScoped
public class AuthService {
    private static final org.jboss.logging.Logger LOG = org.jboss.logging.Logger.getLogger(AuthService.class);
    @Inject KeycloakClient keycloak;
    @Inject UsuarioRepository usuarios;
    @Inject ClienteService clientes;
    @Inject CepService ceps;
    @Inject EmailOutboxService emails;

    @Transactional
    public AuthDTOs.TokenResponse login(String email, String password) {
        br.unitins.tp2.service.KeycloakClient.Token tokens;
        try { tokens = keycloak.login(email.strip().toLowerCase(Locale.ROOT), password); }
        catch (KeycloakException e) { LOG.warnf("Login recusado para %s (HTTP %d).", EmailMasker.mascarar(email), e.getResponse().getStatus()); throw e; }
        var account = keycloak.findUserByEmail(email);
        if (account == null) throw new KeycloakException(401, "Credenciais inválidas.");
        List<String> roles = keycloak.listUserRoles(account.id());
        Usuario local = usuarios.find("keycloakId", account.id()).firstResult();
        if (local == null) {
            local = new Usuario();
            local.keycloakId = account.id();
            local.nome = account.name();
            local.email = account.email();
            local.ativo = account.enabled();
            for (String role : roles) if (role.equals("ADMIN") || role.equals("CLIENTE"))
                local.perfis.add(br.unitins.tp2.model.Perfil.valueOf(role));
            usuarios.persistAndFlush(local);
        } else {
            local.perfis.clear();
            for (String role : roles) if (role.equals("ADMIN") || role.equals("CLIENTE"))
                local.perfis.add(br.unitins.tp2.model.Perfil.valueOf(role));
            local.ativo = account.enabled();
        }
        return new AuthDTOs.TokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.expiresIn(),
                toAuthUser(local, account.name(), account.email(), roles));
    }

    public AuthDTOs.TokenResponse refresh(String refreshToken) {
        var tokens = keycloak.refresh(refreshToken);
        return new AuthDTOs.TokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.expiresIn(), null);
    }

    public void logout(String refreshToken) { keycloak.logout(refreshToken); }

    @Transactional
    public AuthDTOs.TokenResponse register(AuthDTOs.RegistroRequest request) {
        ClienteRequestDTO customer = request.cliente();
        String email = customer.email().strip().toLowerCase(Locale.ROOT);
        if (usuarios.find("lower(email)", email).firstResult() != null)
            throw new KeycloakException(409, "Já existe um usuário com este e-mail.");
        // Confirma o CEP antes de criar a conta no Keycloak: com o ViaCEP fora do ar (503), nada e criado
        // e o cliente pode tentar de novo com o mesmo e-mail (o banco desfaz, mas o Keycloak nao).
        ceps.consultar(customer.cep());
        var account = keycloak.createUser(customer.nome(), email, request.senha(), false);
        keycloak.setRoles(account.id(), List.of(Perfil.CLIENTE.name()));
        var normalized = new ClienteRequestDTO(customer.nome().strip(), email, customer.telefone(), customer.cep(),
                customer.logradouro(), customer.bairro(), customer.numero(), customer.complemento(), customer.cpf(),
                customer.dataNascimento(), true, customer.telefones());
        var cliente = clientes.create(normalized);
        Usuario usuario = new Usuario();
        usuario.nome = customer.nome().strip();
        usuario.email = email;
        usuario.ativo = true;
        usuario.keycloakId = account.id();
        usuario.cliente = cliente;
        usuario.perfis.add(Perfil.CLIENTE);
        usuarios.persistAndFlush(usuario);
        emails.registrar(TipoEmail.BOAS_VINDAS, email, usuario.nome, new EmailEventos.BoasVindas(emails.url("/loja")));
        var tokens = keycloak.login(email, request.senha());
        return new AuthDTOs.TokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.expiresIn(),
                toAuthUser(usuario, usuario.nome, usuario.email, List.of("CLIENTE")));
    }

    @Transactional
    public AuthDTOs.UsuarioAuth me(SecurityContext context) {
        String id = context.getUserPrincipal() == null ? null : context.getUserPrincipal().getName();
        Usuario local = id == null ? null : usuarios.find("keycloakId", id).firstResult();
        String email = local == null ? null : local.email;
        String name = local == null ? (id == null ? "" : id) : local.nome;
        List<String> roles = context.getUserPrincipal() == null ? List.of() :
                java.util.stream.Stream.of("ADMIN", "CLIENTE").filter(context::isUserInRole).toList();
        return toAuthUser(local, name, email, roles);
    }

    /** Cliente do usuario autenticado (nunca por id vindo do navegador). 404 se a conta nao tiver cliente. */
    public ClienteResponseDTO meuCliente(SecurityContext context) {
        return br.unitins.tp2.mapper.ClienteResponseMapper.toResponse(usuarioCliente(context).cliente);
    }

    @Transactional
    public ClienteResponseDTO atualizarMeuCliente(SecurityContext context, AuthDTOs.ContaClienteRequest dto) {
        Usuario usuario = usuarioCliente(context);
        var atual = usuario.cliente;
        // Telefone principal trocado; telefones extras cadastrados pelo admin sao mantidos.
        var telefones = new java.util.ArrayList<String>();
        telefones.add(dto.telefone());
        for (String t : atual.telefones) if (!telefones.contains(t) && !t.equals(atual.telefone)) telefones.add(t);
        var request = new ClienteRequestDTO(dto.nome().strip(), atual.email, dto.telefone(), dto.cep(),
                dto.logradouro().strip(), dto.bairro().strip(), dto.numero().strip(),
                dto.complemento() == null || dto.complemento().isBlank() ? null : dto.complemento().strip(),
                atual.cpf, atual.dataNascimento, atual.ativo, telefones.subList(0, Math.min(5, telefones.size())));
        clientes.update(atual.getId(), request);
        if (!usuario.nome.equals(request.nome())) {
            usuario.nome = request.nome();
            var conta = keycloak.findUser(usuario.keycloakId);
            // Keycloak por ultimo: se falhar, a transacao desfaz a alteracao local.
            if (conta != null) keycloak.updateUser(conta.id(), request.nome(), conta.email(), conta.enabled());
        }
        return br.unitins.tp2.mapper.ClienteResponseMapper.toResponse(clientes.findById(atual.getId()));
    }

    /**
     * Troca a senha do proprio cliente. A senha atual e conferida por login no Keycloak, entao falhas
     * contam para o bloqueio por forca bruta do realm. A sessao aberta so para conferir e encerrada.
     * Depois da troca: aviso SENHA_ALTERADA pelo outbox (mesma transacao) e as outras sessoes da conta
     * sao encerradas, mantendo a atual (claim "sid" do token). Sem o sid, encerra todas.
     */
    @Transactional
    public void trocarSenha(SecurityContext context, AuthDTOs.TrocaSenhaRequest request) {
        Usuario usuario = usuarioCliente(context);
        if (request.novaSenha().equals(request.senhaAtual()))
            throw ValidationException.of("novaSenha", "A nova senha deve ser diferente da atual.");
        KeycloakClient.Token conferencia;
        try {
            conferencia = keycloak.login(usuario.email, request.senhaAtual());
        } catch (KeycloakException e) {
            if (e.getResponse().getStatus() == 401) throw ValidationException.of("senhaAtual", "Senha atual incorreta.");
            throw e;
        }
        try { keycloak.logout(conferencia.refreshToken()); } catch (RuntimeException ignored) { /* sessao expira sozinha */ }
        // Banco antes do Keycloak: se o outbox falhar, a senha nao muda; se o Keycloak falhar, o aviso e desfeito.
        emails.registrar(TipoEmail.SENHA_ALTERADA, usuario.email, usuario.nome,
                new EmailEventos.SenhaAlterada(java.time.OffsetDateTime.now(), emails.url("/recuperar-senha")));
        io.quarkus.hibernate.orm.panache.Panache.flush();
        keycloak.setPassword(usuario.keycloakId, request.novaSenha());
        String sessaoAtual = sessaoDoToken(context);
        try {
            keycloak.logoutOtherSessions(usuario.keycloakId, sessaoAtual);
        } catch (RuntimeException e) {
            // A senha ja mudou; as outras sessoes expiram sozinhas. Nao desfaz a troca por isso.
            io.quarkus.logging.Log.warnf("Senha trocada, mas as outras sessoes do usuario %d nao foram encerradas: %s",
                    usuario.getId(), e.getClass().getSimpleName());
        }
    }

    /** Id da sessao do Keycloak (claim "sid") do token atual, ou null se nao houver. */
    static String sessaoDoToken(SecurityContext context) {
        if (!(context.getUserPrincipal() instanceof org.eclipse.microprofile.jwt.JsonWebToken jwt)) return null;
        Object sid = jwt.getClaim("sid");
        if (sid instanceof jakarta.json.JsonString texto) return texto.getString();
        return sid == null ? null : sid.toString();
    }

    private Usuario usuarioCliente(SecurityContext context) {
        String id = context.getUserPrincipal() == null ? null : context.getUserPrincipal().getName();
        Usuario local = id == null ? null : usuarios.find("keycloakId", id).firstResult();
        if (local == null || local.cliente == null) throw new jakarta.ws.rs.NotFoundException();
        return local;
    }

    private AuthDTOs.UsuarioAuth toAuthUser(Usuario local, String name, String email, List<String> roles) {
        ClienteResponseDTO cliente = local == null || local.cliente == null ? null :
                br.unitins.tp2.mapper.ClienteResponseMapper.toResponse(local.cliente);
        return new AuthDTOs.UsuarioAuth(local == null ? null : local.getId(), name, email, roles, cliente);
    }
}
