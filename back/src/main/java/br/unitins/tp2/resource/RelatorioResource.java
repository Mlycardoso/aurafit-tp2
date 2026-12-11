package br.unitins.tp2.resource;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

import br.unitins.tp2.dto.RelatorioDTOs;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.service.RelatorioCsvExporter;
import br.unitins.tp2.service.RelatorioPdfExporter;
import br.unitins.tp2.service.RelatorioService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("admin/relatorios/vendas")
@RolesAllowed("ADMIN")
public class RelatorioResource {
    @Inject RelatorioService service;
    @Inject RelatorioCsvExporter csv;
    @Inject RelatorioPdfExporter pdf;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public RelatorioDTOs.Vendas vendas(@QueryParam("de") String de, @QueryParam("ate") String ate) {
        var periodo = periodo(de, ate);
        return service.vendas(periodo.de(), periodo.ate());
    }

    @GET @Path("csv") @Produces("text/csv; charset=UTF-8")
    public Response csv(@QueryParam("de") String de, @QueryParam("ate") String ate) {
        var periodo = periodo(de, ate);
        byte[] bytes = csv.exportar(service.vendas(periodo.de(), periodo.ate()));
        return Response.ok(bytes, "text/csv; charset=UTF-8")
                .header("Content-Disposition", nome("csv", periodo.de(), periodo.ate())).build();
    }

    @GET @Path("pdf") @Produces("application/pdf")
    public Response pdf(@QueryParam("de") String de, @QueryParam("ate") String ate) {
        var periodo = periodo(de, ate);
        byte[] bytes = pdf.exportar(service.vendas(periodo.de(), periodo.ate()));
        return Response.ok(bytes, "application/pdf")
                .header("Content-Disposition", nome("pdf", periodo.de(), periodo.ate())).build();
    }

    private record Periodo(LocalDate de, LocalDate ate) {}
    private static Periodo periodo(String deTexto, String ateTexto) {
        LocalDate de = data("de", deTexto);
        LocalDate ate = data("ate", ateTexto);
        if (de.isAfter(ate)) throw ValidationException.of("de", "A data inicial deve ser igual ou anterior à data final.");
        if (ChronoUnit.DAYS.between(de, ate) > 365)
            throw ValidationException.of("ate", "O período máximo do relatório é de 366 dias.");
        return new Periodo(de, ate);
    }
    private static LocalDate data(String campo, String valor) {
        if (valor == null || valor.isBlank()) throw ValidationException.of(campo, "Informe a data no formato AAAA-MM-DD.");
        try { return LocalDate.parse(valor.strip()); }
        catch (DateTimeParseException e) { throw ValidationException.of(campo, "Data inválida. Use o formato AAAA-MM-DD."); }
    }
    private static String nome(String extensao, LocalDate de, LocalDate ate) {
        return "attachment; filename=\"aurafit-vendas-" + de + "-a-" + ate + "." + extensao + "\"";
    }
}
