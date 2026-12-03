package br.com.credup.billing.repository;

import br.com.credup.billing.domain.NotificacaoWhatsAppAssinatura;
import br.com.credup.billing.domain.TipoNotificacaoWhatsApp;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface RepositorioNotificacaoWhatsAppAssinatura
        extends JpaRepository<NotificacaoWhatsAppAssinatura, UUID> {
    List<NotificacaoWhatsAppAssinatura> findAllByStatus(
            br.com.credup.billing.domain.StatusNotificacaoWhatsApp status);
    boolean existsByAssinaturaIdAndTipoAndStatus(
            UUID assinaturaId,
            TipoNotificacaoWhatsApp tipo,
            br.com.credup.billing.domain.StatusNotificacaoWhatsApp status);

    boolean existsByAssinaturaIdAndTipo(
            UUID assinaturaId,
            TipoNotificacaoWhatsApp tipo);

    boolean existsByAssinaturaIdAndTipoAndDataReferenciaAndStatus(
            UUID assinaturaId,
            TipoNotificacaoWhatsApp tipo,
            LocalDate dataReferencia,
            br.com.credup.billing.domain.StatusNotificacaoWhatsApp status);

    boolean existsByAssinaturaIdAndTipoAndDataReferencia(
            UUID assinaturaId,
            TipoNotificacaoWhatsApp tipo,
            LocalDate dataReferencia);
}
