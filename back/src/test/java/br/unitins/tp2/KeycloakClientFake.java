package br.unitins.tp2;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import br.unitins.tp2.service.KeycloakClient;
import br.unitins.tp2.service.KeycloakException;

@Alternative
@Priority(1)
@ApplicationScoped
class KeycloakClientFake implements KeycloakClient {
    private final Map<String, UserAccount> users = new ConcurrentHashMap<>();
    private final Map<String, List<String>> roles = new ConcurrentHashMap<>();
    // Senhas definidas pelo cadastro ou pela troca de senha; login dessas contas confere a senha.
    private final Map<String, String> passwords = new ConcurrentHashMap<>();
    /** Id usado no proximo createUser (uma vez), para casar a conta com o principal do @TestSecurity. */
    static volatile String proximoId;

    @Override public Token login(String email, String password) {
        if ("invalid-client".equals(password)) throw new KeycloakException(503, "Serviço de autenticação temporariamente indisponível.");
        if (password == null || password.isBlank() || "wrong".equals(password)) throw new KeycloakException(401, "Credenciais inválidas.");
        UserAccount account = findUserByEmail(email);
        if (account != null && passwords.containsKey(account.id()) && !passwords.get(account.id()).equals(password))
            throw new KeycloakException(401, "Credenciais inválidas.");
        if (account == null) {
            account = new UserAccount(UUID.randomUUID().toString(), email, email, true);
            users.put(account.id(), account);
            roles.put(account.id(), List.of("ADMIN"));
        }
        return new Token("test-access-token", "test-refresh-token", 300);
    }
    @Override public Token refresh(String refreshToken) {
        if (!"test-refresh-token".equals(refreshToken)) throw new KeycloakException(401, "Refresh token inválido.");
        return new Token("test-access-token-renovado", "test-refresh-token-renovado", 300);
    }
    @Override public void logout(String refreshToken) {}
    @Override public UserAccount createUser(String name, String email, String password, boolean temporaryPassword) {
        if (users.values().stream().anyMatch(u -> u.email().equalsIgnoreCase(email))) throw new KeycloakException(409, "E-mail duplicado.");
        String id = proximoId != null ? proximoId : UUID.randomUUID().toString();
        proximoId = null;
        UserAccount account = new UserAccount(id, name, email, true);
        users.put(id, account);
        if (password != null) passwords.put(id, password);
        return account;
    }
    @Override public UserAccount findUser(String id) { return users.get(id); }
    @Override public UserAccount findUserByEmail(String email) { return users.values().stream().filter(u -> u.email().equalsIgnoreCase(email)).findFirst().orElse(null); }
    @Override public void updateUser(String id, String name, String email, boolean enabled) {
        users.put(id, new UserAccount(id, name, email, enabled));
    }
    /** Simula o Keycloak recusando a troca de senha (teste de rollback). Volta a false no proximo uso. */
    private volatile boolean falharSetPassword;
    void falharProximoSetPassword() { falharSetPassword = true; }
    @Override public void setPassword(String id, String password) {
        if (falharSetPassword) { falharSetPassword = false; throw new KeycloakException(503, "Serviço de autenticação temporariamente indisponível."); }
        passwords.put(id, password);
    }
    /** Ids cujas sessoes foram encerradas (para os testes conferirem). */
    private final java.util.Set<String> sessoesEncerradas = ConcurrentHashMap.newKeySet();
    private volatile boolean falharProximoLogoutSessions;
    private volatile boolean falharProximoDisable;
    void falharProximoLogoutSessions() { falharProximoLogoutSessions = true; }
    void falharProximoDisable() { falharProximoDisable = true; }
    @Override public void logoutSessions(String id) { if(falharProximoLogoutSessions){falharProximoLogoutSessions=false;throw new KeycloakException(503,"falha simulada");} sessoesEncerradas.add(id); }
    boolean sessoesEncerradas(String id) { return sessoesEncerradas.contains(id); }
    String senha(String id) { return passwords.get(id); }
    /** Ultima chamada de logoutOtherSessions por usuario: valor = sessao mantida ("" quando null). */
    private final Map<String, String> sessaoMantida = new ConcurrentHashMap<>();
    @Override public void logoutOtherSessions(String id, String manter) { sessaoMantida.put(id, manter == null ? "" : manter); }
    String sessaoMantida(String id) { return sessaoMantida.get(id); }
    @Override public void disableUser(String id) { if(falharProximoDisable){falharProximoDisable=false;throw new KeycloakException(503,"falha simulada");} updateUser(id, users.get(id).name(), users.get(id).email(), false); }
    @Override public List<String> listRoles() { return List.of("ADMIN", "CLIENTE"); }
    @Override public List<String> listUserRoles(String id) { return roles.getOrDefault(id, List.of()); }
    @Override public void setRoles(String userId, List<String> value) { roles.put(userId, List.copyOf(value)); }
}
