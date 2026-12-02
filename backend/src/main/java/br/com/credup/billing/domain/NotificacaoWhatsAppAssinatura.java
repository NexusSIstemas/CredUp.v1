package br.com.credup.billing.domain;

import br.com.credup.identity.domain.Comerciante;
import br.com.credup.shared.domain.EntidadeBase;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "notificacoes_whatsapp_assinatura")
public class NotificacaoWhatsAppAssinatura extends EntidadeBase {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assinatura_id", nullable = false)
    private Assinatura assinatura;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comerciante_id", nullable = false)
    private Comerciante comerciante;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TipoNotificacaoWhatsApp tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusNotificacaoWhatsApp status;

    @Column(name = "numero_destinatario", nullable = false, length = 20)
    private String numeroDestinatario;

    @Column(nullable = false, columnDefinition = "text")
    private String mensagem;

    @Column(name = "data_referencia")
    private LocalDate dataReferencia;

    @Column(name = "enviado_em")
    private Instant enviadoEm;

    @Column(columnDefinition = "text")
    private String erro;

    public void setAssinatura(Assinatura assinatura) { this.assinatura = assinatura; }
    public void setComerciante(Comerciante comerciante) { this.comerciante = comerciante; }
    public void setTipo(TipoNotificacaoWhatsApp tipo) { this.tipo = tipo; }
    public void setStatus(StatusNotificacaoWhatsApp status) { this.status = status; }
    public void setNumeroDestinatario(String numeroDestinatario) { this.numeroDestinatario = numeroDestinatario; }
    public void setMensagem(String mensagem) { this.mensagem = mensagem; }
    public void setDataReferencia(LocalDate dataReferencia) { this.dataReferencia = dataReferencia; }
    public void setEnviadoEm(Instant enviadoEm) { this.enviadoEm = enviadoEm; }
    public void setErro(String erro) { this.erro = erro; }

    public StatusNotificacaoWhatsApp getStatus() { return status; }
    public String getNumeroDestinatario() { return numeroDestinatario; }
    public String getMensagem() { return mensagem; }
}
