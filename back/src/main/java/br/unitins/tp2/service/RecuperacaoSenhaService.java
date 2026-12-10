package br.unitins.tp2.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.RecuperacaoSenha;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.RecuperacaoSenhaRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

/**
 * Recuperacao de senha (Fase 2.5, opcao C): link de uso unico, valido por 30 minutos, enviado pela fila
 * de e-mails. Somente contas de CLIENTE ativas (o ADMIN troca a senha por deploy/scripts/trocar-senha-admin.sh).
 * O pedido sempre responde igual (202), exista a conta ou nao. O banco guarda so o SHA-256 do token.
 */
@ApplicationScoped
public class RecuperacaoSenhaService {

    static final Duration VALIDADE = Duration.ofMinutes(30);
    /** Pedidos por conta por hora; acima disso nada e enviado (evita encher a caixa do cliente). */
    static final int LIMITE_POR_HORA = 3;
    static final String LINK_INVALIDO = "Este link de redefinição é inválido ou expirou. Peça um novo.";

    private static final SecureRandom ALEATORIO = new SecureRandom();

    @Inject RecuperacaoSenhaRepository pedidos;
    @Inject UsuarioRepository usuarios;
    @Inject KeycloakClient keycloak;
    @Inject EmailOutboxService emails;

    @Transactional
    public void solicitar(String email) {
        String normalizado = email.strip().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarios.find("lower(email)", normalizado).firstResult();
        if (!podeRecuperar(usuario)) return;
        OffsetDateTime agora = OffsetDateTime.now();
        if (pedidos.count("usuario = ?1 and criadoEm > ?2", usuario, agora.minusHours(1)) >= LIMITE_POR_HORA) {
            Log.infof("Recuperacao de senha: limite por hora atingido para o usuario %d", usuario.getId());
            return;
        }
        // So o link mais recente vale.
        pedidos.update("encerradoEm = ?1 where usuario = ?2 and encerradoEm is null", agora, usuario);

        String token = novoToken();
        RecuperacaoSenha pedido = new RecuperacaoSenha();
        pedido.usuario = usuario;
        pedido.tokenHash = hash(token);
        pedido.criadoEm = agora;
        pedido.expiraEm = agora.plus(VALIDADE);
        pedidos.persist(pedido);
        // Token no fragmento (#): o navegador nao o envia ao servidor nem o grava em logs de acesso.
        emails.registrar(TipoEmail.RECUPERAR_SENHA, usuario.email, usuario.nome,
                new EmailEventos.RecuperarSenha(emails.url("/redefinir-senha#token=" + token), pedido.expiraEm));
    }

    /**
     * Troca a senha no Keycloak, encerra as sessoes abertas e avisa por e-mail. Se o Keycloak falhar,
     * a transacao desfaz tudo e o link continua valendo ate expirar.
     */
    @Transactional
    public void redefinir(String token, String novaSenha) {
        RecuperacaoSenha pedido = pedidos.find("tokenHash", hash(token))
                .withLock(LockModeType.PESSIMISTIC_WRITE).firstResult();
        OffsetDateTime agora = OffsetDateTime.now();
        if (pedido == null || pedido.encerradoEm != null || !pedido.expiraEm.isAfter(agora)
                || !podeRecuperar(pedido.usuario)) {
            throw ValidationException.of("token", LINK_INVALIDO);
        }
        Usuario usuario = pedido.usuario;
        // Banco antes do Keycloak: se o banco falhar, a senha nao muda; se o Keycloak falhar, o link
        // continua valido e o aviso e desfeito (rollback).
        pedidos.update("encerradoEm = ?1 where usuario = ?2 and encerradoEm is null", agora, usuario);
        emails.registrar(TipoEmail.SENHA_ALTERADA, usuario.email, usuario.nome,
                new EmailEventos.SenhaAlterada(agora, emails.url("/recuperar-senha")));
        io.quarkus.hibernate.orm.panache.Panache.flush();
        keycloak.setPassword(usuario.keycloakId, novaSenha);
        try {
            keycloak.logoutSessions(usuario.keycloakId);
        } catch (RuntimeException e) {
            // A senha ja mudou; as sessoes antigas expiram sozinhas. Nao desfaz a troca por isso.
            Log.warnf("Senha redefinida, mas as sessoes do usuario %d nao foram encerradas: %s",
                    usuario.getId(), e.getClass().getSimpleName());
        }
    }

    /** Pedidos com mais de 7 dias ja nao servem para nada (nem para o limite por hora). */
    @Scheduled(every = "1h", delayed = "5m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void limparAntigos() {
        long apagados = pedidos.delete("criadoEm < ?1", OffsetDateTime.now().minusDays(7));
        if (apagados > 0) Log.infof("Pedidos de recuperacao de senha antigos apagados: %d", apagados);
    }

    private static boolean podeRecuperar(Usuario usuario) {
        return usuario != null && usuario.ativo && usuario.keycloakId != null && usuario.cliente != null
                && usuario.perfis.contains(Perfil.CLIENTE) && !usuario.perfis.contains(Perfil.ADMIN);
    }

    /** 32 bytes aleatorios em Base64 URL sem padding: 43 caracteres. */
    static String novoToken() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
