package br.com.credup.billing.application;

import java.util.UUID;

public record MensagemWhatsappPendente(UUID notificacaoId, int tentativa) {
    public MensagemWhatsappPendente proximaTentativa() {
        return new MensagemWhatsappPendente(notificacaoId, tentativa + 1);
    }
}
