package br.unitins.aurafit.notificacoes;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Le, descarta duplicatas, monta e envia. Os logs trazem so eventoId e tipo: nunca o endereco,
 * o nome ou os links (o de recuperacao de senha e secreto).
 */
@ApplicationScoped
public class ProcessadorEmails {

    @Inject
    LeitorEventos leitor;

    @Inject
    RegistroEnvios registro;

    @Inject
    Modelos modelos;

    @Inject
    EnvioEmail envio;

    public void processar(String json) {
        EventoLido evento = leitor.ler(json);
        if (registro.jaEnviado(evento.eventoId())) {
            Log.infof("E-mail %s (%s) ja enviado: duplicata descartada", evento.eventoId(), evento.tipo());
            return;
        }
        EmailPronto email = modelos.montar(evento);
        envio.enviar(email);
        try {
            registro.marcar(evento.eventoId(), evento.tipo());
        } catch (RuntimeException e) {
            // O e-mail ja saiu: confirmar a mensagem. Pior caso, uma duplicata futura seria reenviada.
            Log.warnf("E-mail %s enviado, mas nao registrado: %s", evento.eventoId(), e.getMessage());
        }
        Log.infof("E-mail %s (%s) enviado", evento.eventoId(), evento.tipo());
    }
}
