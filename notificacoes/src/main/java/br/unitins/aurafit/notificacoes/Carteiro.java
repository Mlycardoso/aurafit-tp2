package br.unitins.aurafit.notificacoes;

import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Unico ponto que fala com o SMTP (separado para os testes poderem simular falhas). */
@ApplicationScoped
public class Carteiro {

    @Inject
    Mailer mailer;

    public void entregar(EmailPronto email) {
        mailer.send(Mail.withHtml(email.para(), email.assunto(), email.html()).setText(email.texto()));
    }
}
