package br.com.credup.billing.application;

import br.com.credup.billing.domain.*;
import br.com.credup.billing.repository.RepositorioAssinatura;
import br.com.credup.billing.repository.RepositorioNotificacaoWhatsAppAssinatura;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;

@Service
@ConditionalOnProperty(prefix = "app.whatsapp.evolution-go", name = "enabled", havingValue = "true")
public class ServicoNotificacaoWhatsApp {
    private static final ZoneId FUSO_HORARIO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RepositorioAssinatura assinaturas;
    private final RepositorioNotificacaoWhatsAppAssinatura notificacoes;
    private final RestClient evolutionGo;
    private final RabbitTemplate rabbitTemplate;
    private final String rotaEnvio;
    private final String telefoneAdministrador;
    private final String linkSistema;

    public ServicoNotificacaoWhatsApp(
            RepositorioAssinatura assinaturas,
            RepositorioNotificacaoWhatsAppAssinatura notificacoes,
            RabbitTemplate rabbitTemplate,
            @Value("${app.whatsapp.evolution-go.api-url}") String apiUrl,
            @Value("${app.whatsapp.evolution-go.instance-token}") String tokenInstancia,
            @Value("${app.whatsapp.evolution-go.admin-phone:}") String telefoneAdministrador,
            @Value("${app.whatsapp.evolution-go.send-path}") String rotaEnvio,
            @Value("${app.link-sistema}") String linkSistema) {
        this.assinaturas = assinaturas;
        this.notificacoes = notificacoes;
        this.rabbitTemplate = rabbitTemplate;
        this.telefoneAdministrador = telefoneAdministrador;
        this.linkSistema = linkSistema;
        this.rotaEnvio = rotaEnvio.startsWith("/") ? rotaEnvio : "/" + rotaEnvio;
        this.evolutionGo = RestClient.builder()
                .baseUrl(apiUrl.replaceAll("/+$", ""))
                .defaultHeader("apikey", tokenInstancia)
                .build();
    }

    @Scheduled(cron = "0 */5 * * * *", zone = "America/Sao_Paulo")
    @Transactional
    public void enviarBoasVindasPendentes() {
        assinaturas.findAll().stream()
                .filter(assinatura -> assinatura.getStatus() == StatusAssinatura.AGUARDANDO_APROVACAO
                        || assinatura.getStatus() == StatusAssinatura.AGUARDANDO_PAGAMENTO)
                .forEach(this::enviarBoasVindasPara);
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "America/Sao_Paulo")
    @Transactional
    public void enviarLembretesDiarios() {
        LocalDate hoje = LocalDate.now(FUSO_HORARIO);
        Instant agora = Instant.now();
        assinaturas.findAll().forEach(assinatura -> processarLembretes(assinatura, hoje, agora));
    }

    public void enviarBoasVindasPara(Assinatura assinatura) {
        enviarBoasVindasPara(assinatura, null, null);
    }

    public void enviarBoasVindasPara(Assinatura assinatura, String emailAcesso, String senhaAcesso) {
        if (notificacoes.existsByAssinaturaIdAndTipo(
                assinatura.getId(), TipoNotificacaoWhatsApp.BOAS_VINDAS)) {
            return;
        }
        String credenciais = "";
        if (emailAcesso != null && senhaAcesso != null) {
            credenciais = "\n\n*Credenciais de acesso ao painel do gestor*\n"
                    + "E-mail: " + emailAcesso + "\n"
                    + "Senha: " + senhaAcesso;
        }
        enviar(
                assinatura,
                TipoNotificacaoWhatsApp.BOAS_VINDAS,
                null,
                "Olá, " + primeiroNome(assinatura) + ". Seu cadastro foi realizado com sucesso."
                        + credenciais);
    }

    public void enviarAvisoPagamentoInicial(Assinatura assinatura) {
        enviar(
                assinatura,
                TipoNotificacaoWhatsApp.PAGAMENTO_INICIAL,
                LocalDate.now(FUSO_HORARIO),
                "Seu comércio foi aprovado e sua assinatura está pronta para ativação. "
                        + "Acesse Minha assinatura no CredUp, gere a cobrança Pix e realize o pagamento para liberar as funcionalidades.");
    }

    public void notificarAdministradorNovoComercio(
            br.com.credup.commerce.domain.SolicitacaoComercio solicitacao) {
        String numero = normalizarNumero(telefoneAdministrador);
        if (numero == null) {
            return;
        }
        br.com.credup.identity.domain.Comerciante comerciante = solicitacao.getComerciante();
        String telefoneComerciante = normalizarNumero(comerciante.getTelephone());
        String texto = "*CREDUP*\n"
                + "*Nova solicitação de comércio*\n\n"
                + "O comércio \"" + solicitacao.getNomeComercio() + "\" quer sua aprovação.\n"
                + "CNPJ: " + solicitacao.getCnpj() + "\n"
                + "Responsável: " + comerciante.getFullname() + "\n"
                + "Telefone do responsável: "
                + (telefoneComerciante == null ? "não informado" : telefoneComerciante) + "\n\n"
                + "Acesse o CredUp para aprovar esse comércio.";
        publicar(new MensagemWhatsappAdministrativa(numero, texto, 0));
    }

    private void processarLembretes(Assinatura assinatura, LocalDate hoje, Instant agora) {
        if (assinatura.getStatus() == StatusAssinatura.CANCELADA
                || assinatura.getStatus() == StatusAssinatura.AGUARDANDO_APROVACAO) {
            return;
        }

        Instant vencimento = assinatura.getProximaCobranca();
        if (vencimento != null && assinatura.getStatus() == StatusAssinatura.ATIVA) {
            LocalDate dataVencimento = vencimento.atZone(FUSO_HORARIO).toLocalDate();
            if (dataVencimento.equals(hoje.plusDays(3))) {
                enviar(assinatura, TipoNotificacaoWhatsApp.VENCIMENTO_PROXIMO, hoje,
                        "Olá, " + primeiroNome(assinatura) + ". Seu plano CredUp vence em "
                                + DATA.format(dataVencimento) + ". Gere a cobrança Pix na área Minha assinatura para manter o acesso sem interrupção.");
            }
            if (dataVencimento.equals(hoje)) {
                enviar(assinatura, TipoNotificacaoWhatsApp.VENCIMENTO_HOJE, hoje,
                        "Olá, " + primeiroNome(assinatura) + ". Sua assinatura CredUp vence hoje. "
                                + "Efetue o pagamento na área Minha assinatura para manter todos os recursos liberados.");
            }
        }

        boolean pagamentoPendente = assinatura.getStatus() == StatusAssinatura.AGUARDANDO_PAGAMENTO
                || assinatura.getStatus() == StatusAssinatura.ATRASADA
                || (vencimento != null && agora.isAfter(vencimento));
        if (pagamentoPendente) {
            enviar(assinatura, TipoNotificacaoWhatsApp.PAGAMENTO_PENDENTE, hoje,
                    "Olá, " + primeiroNome(assinatura) + ". O pagamento da sua assinatura CredUp ainda não foi confirmado. "
                            + "Assim que o pagamento for aprovado, seu acesso será liberado automaticamente. Acesse Minha assinatura para gerar a cobrança Pix.");
        }
    }

    private void enviar(
            Assinatura assinatura,
            TipoNotificacaoWhatsApp tipo,
            LocalDate dataReferencia,
            String mensagem) {
        if (dataReferencia == null
                ? notificacoes.existsByAssinaturaIdAndTipo(assinatura.getId(), tipo)
                : notificacoes.existsByAssinaturaIdAndTipoAndDataReferencia(
                        assinatura.getId(), tipo, dataReferencia)) {
            return;
        }

        String numero = normalizarNumero(assinatura.getComerciante().getTelephone());
        if (numero == null) {
            return;
        }

        var notificacao = new NotificacaoWhatsAppAssinatura();
        notificacao.setAssinatura(assinatura);
        notificacao.setComerciante(assinatura.getComerciante());
        notificacao.setTipo(tipo);
        notificacao.setNumeroDestinatario(numero);
        String mensagemFormatada = formatarMensagem(tipo, mensagem);
        notificacao.setMensagem(mensagemFormatada);
        notificacao.setDataReferencia(dataReferencia);
        notificacao.setStatus(StatusNotificacaoWhatsApp.PENDENTE);
        notificacoes.save(notificacao);
        publicar(new MensagemWhatsappPendente(notificacao.getId(), 0));
    }

    @RabbitListener(queues = ConfiguracaoFilaWhatsapp.FILA_ENVIO)
    @Transactional
    public void processarEnvio(MensagemWhatsappPendente mensagemPendente) {
        var notificacao = notificacoes.findById(mensagemPendente.notificacaoId()).orElse(null);
        if (notificacao == null
                || notificacao.getStatus() == StatusNotificacaoWhatsApp.ENVIADA
                || notificacao.getStatus() == StatusNotificacaoWhatsApp.FALHA) {
            return;
        }
        try {
            evolutionGo.post()
                    .uri(rotaEnvio)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("number", notificacao.getNumeroDestinatario(), "text", notificacao.getMensagem()))
                    .retrieve()
                    .toBodilessEntity();
            notificacao.setStatus(StatusNotificacaoWhatsApp.ENVIADA);
            notificacao.setEnviadoEm(Instant.now());
            notificacao.setErro(null);
        } catch (RestClientResponseException ex) {
            String erro = "Evolution Go respondeu com HTTP " + ex.getStatusCode().value();
            if (erroTemporario(ex.getStatusCode())) {
                reagendar(notificacao, mensagemPendente, erro);
            } else {
                falhar(notificacao, mensagemPendente, erro);
            }
        } catch (RuntimeException ex) {
            reagendar(notificacao, mensagemPendente, "Não foi possível comunicar com o Evolution Go");
        }
        notificacoes.save(notificacao);
    }

    @RabbitListener(queues = ConfiguracaoFilaWhatsapp.FILA_ADMIN)
    public void processarEnvioAdministrativo(MensagemWhatsappAdministrativa mensagem) {
        try {
            evolutionGo.post()
                    .uri(rotaEnvio)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("number", mensagem.numero(), "text", mensagem.texto()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (erroTemporario(ex.getStatusCode())) {
                reagendar(mensagem);
            }
        } catch (RuntimeException ex) {
            reagendar(mensagem);
        }
    }

    private void reagendar(MensagemWhatsappAdministrativa mensagem) {
        if (mensagem.tentativa() >= 4) {
            return;
        }
        rabbitTemplate.convertAndSend(
                ConfiguracaoFilaWhatsapp.EXCHANGE_ADMIN_RETRY,
                ConfiguracaoFilaWhatsapp.ROTA_ADMIN_RETRY,
                mensagem.proximaTentativa());
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 30000)
    @Transactional
    public void republicarPendentes() {
        notificacoes.findAllByStatus(StatusNotificacaoWhatsApp.PENDENTE)
                .forEach(notificacao -> publicar(new MensagemWhatsappPendente(notificacao.getId(), 0)));
    }

    private void reagendar(
            NotificacaoWhatsAppAssinatura notificacao,
            MensagemWhatsappPendente mensagemPendente,
            String erro) {
        notificacao.setErro(erro);
        if (mensagemPendente.tentativa() >= 4) {
            falhar(notificacao, mensagemPendente, erro);
            return;
        }
        notificacao.setStatus(StatusNotificacaoWhatsApp.RETENTANDO);
        rabbitTemplate.convertAndSend(
                ConfiguracaoFilaWhatsapp.EXCHANGE_RETRY,
                ConfiguracaoFilaWhatsapp.ROTA_RETRY,
                mensagemPendente.proximaTentativa());
    }

    private void falhar(
            NotificacaoWhatsAppAssinatura notificacao,
            MensagemWhatsappPendente mensagemPendente,
            String erro) {
        notificacao.setStatus(StatusNotificacaoWhatsApp.FALHA);
        notificacao.setErro(erro);
        rabbitTemplate.convertAndSend(
                ConfiguracaoFilaWhatsapp.EXCHANGE,
                ConfiguracaoFilaWhatsapp.ROTA_FALHA,
                mensagemPendente);
    }

    private boolean erroTemporario(HttpStatusCode status) {
        return status.value() == 408
                || status.value() == 429
                || status.is5xxServerError();
    }

    private void publicar(MensagemWhatsappPendente mensagemPendente) {
        try {
            rabbitTemplate.convertAndSend(
                    ConfiguracaoFilaWhatsapp.EXCHANGE,
                    ConfiguracaoFilaWhatsapp.ROTA_ENVIO,
                    mensagemPendente);
        } catch (RuntimeException ignored) {
            // A notificação continua PENDENTE no banco e será republicada automaticamente.
        }
    }

    private void publicar(MensagemWhatsappAdministrativa mensagem) {
        try {
            rabbitTemplate.convertAndSend(
                    ConfiguracaoFilaWhatsapp.EXCHANGE_ADMIN,
                    ConfiguracaoFilaWhatsapp.ROTA_ADMIN,
                    mensagem);
        } catch (RuntimeException ignored) {
            // Sem fila disponível, o alerta administrativo não será republicado automaticamente.
        }
    }

    private String formatarMensagem(TipoNotificacaoWhatsApp tipo, String mensagem) {
        if (tipo == TipoNotificacaoWhatsApp.BOAS_VINDAS) {
            return "*CREDUP*\n"
                    + "*Boas-vindas*\n\n"
                    + mensagem
                    + "\n\n*Próximo passo*\n"
                    + "Solicite o cadastro do seu comércio. Após a aprovação, acesse Minha assinatura para gerar e pagar sua cobrança Pix.\n\n"
                    + "_Mais segurança e organização para o seu comércio._";
        }

        String titulo = tipo.name().contains("PAGAMENTO")
                ? "*Pagamento da assinatura*"
                : tipo.name().contains("PROX") || tipo.name().contains("LEMBRETE")
                ? "*Lembrete de assinatura*"
                : tipo.name().contains("VENC")
                        ? "*Sua assinatura vence hoje*"
                        : "*Aviso sobre sua assinatura*";

        return "*CREDUP*\n"
                + titulo
                + "\n\n"
                + mensagem
                + "\n\n*Para continuar*\n"
                + (tipo == TipoNotificacaoWhatsApp.PAGAMENTO_PENDENTE
                        ? "Acesse: " + linkSistema
                        : "Acesse o CredUp para consultar e regularizar sua assinatura.");
    }

    private String primeiroNome(Assinatura assinatura) {
        return assinatura.getComerciante().getFullname().trim().split("\\s+")[0];
    }

    private String normalizarNumero(String telefone) {
        if (telefone == null) {
            return null;
        }
        String digitos = telefone.replaceAll("\\D", "");
        if (digitos.length() == 10 || digitos.length() == 11) {
            return "55" + digitos;
        }
        return digitos.matches("55\\d{10,11}") ? digitos : null;
    }
}
