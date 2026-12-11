package br.unitins.tp2.service;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Jobs do pagamento (desligados nos testes, que chamam o {@link PagamentoService} diretamente):
 * consulta das tentativas em aberto (rede de seguranca do webhook) e expiracao dos pedidos com a reserva vencida.
 */
@ApplicationScoped
public class PagamentoJobs {
    @Inject PagamentoService service;

    @Scheduled(every = "${aurafit.pagamento.verificar-a-cada:30s}", delayed = "30s",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void verificar() {
        service.verificarEmAberto();
    }

    @Scheduled(every = "${aurafit.pagamento.expirar-a-cada:1m}", delayed = "1m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void expirar() {
        service.expirarVencidos();
    }
}
