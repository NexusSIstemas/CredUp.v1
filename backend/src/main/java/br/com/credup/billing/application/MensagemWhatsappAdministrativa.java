package br.com.credup.billing.application;

public record MensagemWhatsappAdministrativa(String numero, String texto, int tentativa) {
    public MensagemWhatsappAdministrativa proximaTentativa() {
        return new MensagemWhatsappAdministrativa(numero, texto, tentativa + 1);
    }
}
