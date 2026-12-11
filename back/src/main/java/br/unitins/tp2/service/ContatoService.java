package br.unitins.tp2.service;

import java.time.OffsetDateTime;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import br.unitins.tp2.dto.ContatoDTO;
import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.model.TipoEmail;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** Registra a mensagem de contato no outbox; o notificacoes entrega ao e-mail do admin. Nada fica salvo alem do outbox. */
@ApplicationScoped
public class ContatoService {
    private static final Logger LOG = Logger.getLogger(ContatoService.class);

    @Inject EmailOutboxService outbox;

    @ConfigProperty(name = "AURAFIT_ADMIN_EMAIL", defaultValue = "admin@aurafit.local") String emailAdmin;

    @Transactional
    public void enviar(ContatoDTO dto) {
        var dados = new EmailEventos.Contato(limpar(dto.nome()), dto.email().strip().toLowerCase(java.util.Locale.ROOT),
                limpar(dto.assunto()), dto.mensagem().strip(), OffsetDateTime.now());
        var id = outbox.registrar(TipoEmail.CONTATO, emailAdmin, "Administração AuraFit", dados);
        LOG.infof("Mensagem de contato registrada (evento %s).", id);
    }

    /** Uma linha so, sem caracteres de controle (o assunto vira cabecalho do e-mail). */
    static String limpar(String s) {
        return s.replaceAll("[\\p{Cntrl}]+", " ").strip();
    }
}
