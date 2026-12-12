package br.unitins.tp2.service;

public final class EmailMasker {
    private EmailMasker() {}
    public static String mascarar(String email) {
        if(email==null || email.isBlank()) return "[ausente]";
        int at=email.indexOf('@');
        if(at<1 || at==email.length()-1) return "[inválido]";
        return email.substring(0,1)+"***"+email.substring(at);
    }
}
