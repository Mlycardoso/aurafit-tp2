package br.unitins.tp2;

// Limpeza exclusiva do banco de testes; a API apenas inativa fornecedores.
final class FornecedorTestCleanup {
    static void remover(long id) {
        io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().run(() ->
            jakarta.enterprise.inject.spi.CDI.current().select(br.unitins.tp2.repository.FornecedorRepository.class)
                .get().deleteById(id));
    }
}
