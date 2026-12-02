package br.com.credup.billing.application;

import br.com.credup.audit.domain.RegistroAuditoria;
import br.com.credup.audit.repository.RepositorioRegistroAuditoria;
import br.com.credup.billing.api.DtosAssinatura.RespostaAssinatura;
import br.com.credup.billing.api.DtosAssinatura.RespostaPagamentoAssinatura;
import br.com.credup.billing.api.DtosAssinatura.RespostaPlano;
import br.com.credup.billing.domain.*;
import br.com.credup.billing.repository.RepositorioAssinatura;
import br.com.credup.billing.repository.RepositorioPagamentoAssinatura;
import br.com.credup.billing.repository.RepositorioPlanoComercial;
import br.com.credup.identity.domain.*;
import br.com.credup.shared.domain.PerfilAcesso;
import br.com.credup.shared.exception.ExcecaoApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;

@Service
public class ServicoAssinatura {
    private static final ZoneId FUSO_HORARIO_COBRANCA = ZoneId.of("America/Sao_Paulo");

    private final RepositorioAssinatura assinaturas;
    private final RepositorioPagamentoAssinatura pagamentos;
    private final RepositorioPlanoComercial planos;
    private final RepositorioRegistroAuditoria auditoria;
    private final Optional<ServicoNotificacaoWhatsApp> notificacoesWhatsApp;

    public ServicoAssinatura(
            RepositorioAssinatura assinaturas,
            RepositorioPagamentoAssinatura pagamentos,
            RepositorioPlanoComercial planos,
            RepositorioRegistroAuditoria auditoria,
            Optional<ServicoNotificacaoWhatsApp> notificacoesWhatsApp) {
        this.assinaturas = assinaturas;
        this.pagamentos = pagamentos;
        this.planos = planos;
        this.auditoria = auditoria;
        this.notificacoesWhatsApp = notificacoesWhatsApp;
    }

    @Transactional
    public void criarPara(Comerciante comerciante) {
        criarPara(comerciante, comerciante.getEmail(), null);
    }

    @Transactional
    public void criarPara(Comerciante comerciante, String emailAcesso, String senhaAcesso) {
        if (assinaturas.findByComercianteId(comerciante.getId()).isPresent()) {
            return;
        }
        var assinatura = new Assinatura();
        assinatura.setComerciante(comerciante);
        assinatura.setPlano(planoEssencial());
        assinatura.setStatus(StatusAssinatura.AGUARDANDO_APROVACAO);
        assinaturas.save(assinatura);
        notificacoesWhatsApp.ifPresent(servico ->
                servico.enviarBoasVindasPara(assinatura, emailAcesso, senhaAcesso));
    }

    @Transactional
    public void liberarPagamento(Comerciante comerciante) {
        var assinatura = obterPorComerciante(comerciante);
        if (assinatura.getStatus() != StatusAssinatura.AGUARDANDO_APROVACAO) {
            return;
        }
        assinatura.setStatus(StatusAssinatura.AGUARDANDO_PAGAMENTO);
        notificacoesWhatsApp.ifPresent(servico -> servico.enviarAvisoPagamentoInicial(assinatura));
    }

    @Transactional
    public RespostaAssinatura minha(Usuario usuario) {
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        return mapear(assinatura);
    }

    @Transactional
    public List<RespostaAssinatura> listarTodas() {
        return assinaturas.findAllByOrderByCreatedAtDesc().stream()
                .peek(this::atualizarStatus)
                .map(this::mapear)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RespostaPlano> listarPlanos() {
        return planos.findByAtivoTrueOrderByOrdemExibicaoAsc().stream()
                .map(this::mapearPlano)
                .toList();
    }

    @Transactional
    public RespostaAssinatura escolherPlano(Usuario usuario, String codigo) {
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        var plano = planos.findByCodigoAndAtivoTrue(codigo.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ExcecaoApi(
                        HttpStatus.NOT_FOUND,
                        "Plano não encontrado"));
        invalidarCobrancaPendente(assinatura);
        if (temAcessoOperacional(assinatura)) {
            assinatura.setProximoPlano(plano);
        } else {
            assinatura.setPlano(plano);
            assinatura.setProximoPlano(null);
        }
        auditoria.save(RegistroAuditoria.of(
                usuario,
                "ALTERAR_PLANO_ASSINATURA",
                "Assinatura",
                assinatura.getId(),
                nomeComerciante(assinatura),
                "Selecionou o plano " + plano.getNome()));
        return mapear(assinatura);
    }

    private void invalidarCobrancaPendente(Assinatura assinatura) {
        if (assinatura.getPixPagoEm() != null
                || !"ATIVA".equalsIgnoreCase(assinatura.getPixStatus())) {
            return;
        }
        assinatura.setPixTxid(null);
        assinatura.setPixStatus("CANCELADA_POR_TROCA_DE_PLANO");
        assinatura.setPixValor(null);
        assinatura.setPixCriadoEm(null);
        assinatura.setSolicitacaoAtivacaoEm(null);
    }

    @Transactional(readOnly = true)
    public BigDecimal obterValorPlano(Usuario usuario) {
        var assinatura = obterDoUsuario(usuario);
        var planoCobranca = assinatura.getProximoPlano() == null
                ? assinatura.getPlano()
                : assinatura.getProximoPlano();
        return planoCobranca.getValorMensal();
    }

    @Transactional(readOnly = true)
    public int obterLimiteOperadores(Usuario usuario) {
        return obterDoUsuario(usuario).getPlano().getLimiteOperadores();
    }

    @Transactional(readOnly = true)
    public List<RespostaPagamentoAssinatura> listarMeuHistorico(Usuario usuario) {
        var assinatura = obterDoUsuario(usuario);
        var registros = pagamentos.findByAssinaturaIdOrderByPagoEmDesc(assinatura.getId());
        int meses = assinatura.getPlano().getMesesHistorico();
        var limite = meses == 0 ? null : Instant.now().minus(Duration.ofDays(meses * 31L));
        return registros.stream()
                .filter(pagamento -> limite == null || !pagamento.getPagoEm().isBefore(limite))
                .map(this::mapearPagamento)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RespostaPagamentoAssinatura> listarHistoricoCompleto() {
        return pagamentos.findAllByOrderByPagoEmDesc()
                .stream()
                .map(this::mapearPagamento)
                .toList();
    }

    @Transactional
    public Assinatura registrarCobrancaPix(
            Usuario usuario,
            String txid,
            BigDecimal valor) {
        if (usuario.getPerfilAcesso() != PerfilAcesso.MERCHANT_OWNER) {
            throw new ExcecaoApi(HttpStatus.FORBIDDEN, "Somente o dono pode gerar a cobrança Pix");
        }
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        if (assinatura.getStatus() == StatusAssinatura.AGUARDANDO_APROVACAO) {
            throw new ExcecaoApi(
                    HttpStatus.FORBIDDEN,
                    "A cobrança estará disponível após a aprovação do primeiro comércio");
        }
        assinatura.setPixTxid(txid);
        assinatura.setPixStatus("ATIVA");
        assinatura.setPixValor(valor);
        assinatura.setPixCriadoEm(Instant.now());
        assinatura.setPixPagoEm(null);
        assinatura.setSolicitacaoAtivacaoEm(Instant.now());
        auditoria.save(RegistroAuditoria.of(
                usuario,
                "GERAR_COBRANCA_PIX",
                "Assinatura",
                assinatura.getId(),
                nomeComerciante(assinatura),
                "Gerou cobrança Pix para o plano "
                        + (assinatura.getProximoPlano() == null
                                ? assinatura.getPlano().getNome()
                                : assinatura.getProximoPlano().getNome())));
        return assinatura;
    }

    @Transactional(readOnly = true)
    public Assinatura validarCobrancaDoUsuario(Usuario usuario, String txid) {
        var assinatura = obterDoUsuario(usuario);
        if (!Objects.equals(assinatura.getPixTxid(), txid)) {
            throw new ExcecaoApi(HttpStatus.NOT_FOUND, "Cobrança Pix não encontrada");
        }
        return assinatura;
    }

    @Transactional
    public Instant confirmarPagamentoPix(Usuario usuario, String txid) {
        var assinatura = obterDoUsuario(usuario);
        if (!Objects.equals(assinatura.getPixTxid(), txid)) {
            throw new ExcecaoApi(HttpStatus.NOT_FOUND, "Cobrança Pix não encontrada");
        }
        return confirmarPagamentoPix(assinatura, usuario);
    }

    @Transactional
    public void confirmarPagamentoPixPorWebhook(String txid) {
        assinaturas.findByPixTxid(txid).ifPresent(assinatura ->
                confirmarPagamentoPix(assinatura, assinatura.getComerciante()));
    }

    @Transactional(readOnly = true)
    public Optional<BigDecimal> obterValorCobrancaPix(String txid) {
        return assinaturas.findByPixTxid(txid)
                .map(Assinatura::getPixValor);
    }

    private Instant confirmarPagamentoPix(Assinatura assinatura, Usuario usuario) {
        if (assinatura.getPixPagoEm() != null) {
            return assinatura.getPixPagoEm();
        }

        var confirmadoEm = Instant.now();
        if (assinatura.getProximoPlano() != null) {
            assinatura.setPlano(assinatura.getProximoPlano());
            assinatura.setProximoPlano(null);
        }
        assinatura.setStatus(StatusAssinatura.ATIVA);
        if (assinatura.getInicioAssinatura() == null) {
            assinatura.setInicioAssinatura(LocalDate.ofInstant(confirmadoEm, FUSO_HORARIO_COBRANCA));
        }
        atualizarCicloCobranca(assinatura, confirmadoEm);
        assinatura.setSolicitacaoAtivacaoEm(null);
        assinatura.setCanceladaEm(null);
        assinatura.setPixStatus("CONCLUIDA");
        assinatura.setPixPagoEm(confirmadoEm);
        registrarPagamentoConfirmado(assinatura, confirmadoEm);
        auditoria.save(RegistroAuditoria.of(
                usuario,
                "CONFIRMAR_PAGAMENTO_PIX",
                "Assinatura",
                assinatura.getId(),
                nomeComerciante(assinatura),
                "Pagamento Pix confirmado pelo Mercado Pago; assinatura ativada por um ciclo mensal"));
        return confirmadoEm;
    }

    private void registrarPagamentoConfirmado(
            Assinatura assinatura,
            Instant confirmadoEm) {
        if (pagamentos.existsByReferenciaExterna(assinatura.getPixTxid())) {
            return;
        }
        var pagamento = new PagamentoAssinatura();
        pagamento.setAssinatura(assinatura);
        pagamento.setReferenciaExterna(assinatura.getPixTxid());
        pagamento.setValor(assinatura.getPixValor());
        pagamento.setPagoEm(confirmadoEm);
        pagamento.setAcessoValidoAte(assinatura.getProximaCobranca());
        pagamentos.save(pagamento);
    }

    private void atualizarCicloCobranca(Assinatura assinatura, Instant pagamentoEm) {
        var vencimentoAtual = assinatura.getProximaCobranca();
        boolean renovacaoAntesDoVencimento = vencimentoAtual != null
                && !pagamentoEm.isAfter(vencimentoAtual);
        var referenciaDoCiclo = renovacaoAntesDoVencimento
                ? vencimentoAtual
                : pagamentoEm;
        if (assinatura.getDiaCobranca() == null || !renovacaoAntesDoVencimento) {
            assinatura.setDiaCobranca(
                    pagamentoEm.atZone(FUSO_HORARIO_COBRANCA).getDayOfMonth());
        }
        assinatura.setProximaCobranca(calcularProximoVencimento(
                referenciaDoCiclo,
                assinatura.getDiaCobranca()));
    }

    static Instant calcularProximoVencimento(Instant referencia, int diaCobranca) {
        var horarioDeReferencia = referencia.atZone(FUSO_HORARIO_COBRANCA);
        var proximoMes = YearMonth.from(horarioDeReferencia).plusMonths(1);
        return proximoMes
                .atDay(Math.min(diaCobranca, proximoMes.lengthOfMonth()))
                .atTime(horarioDeReferencia.toLocalTime())
                .atZone(FUSO_HORARIO_COBRANCA)
                .toInstant();
    }

    @Transactional
    public RespostaAssinatura cancelar(Usuario administrador, UUID id) {
        var assinatura = obter(id);
        assinatura.setStatus(StatusAssinatura.CANCELADA);
        assinatura.setCanceladaEm(Instant.now());
        assinatura.setSolicitacaoAtivacaoEm(null);
        auditoria.save(RegistroAuditoria.of(
                administrador,
                "CANCELAR_ASSINATURA",
                "Assinatura",
                assinatura.getId(),
                nomeComerciante(assinatura),
                "Cancelou a assinatura do comerciante"));
        return mapear(assinatura);
    }

    @Transactional
    public void exigirAcessoOperacional(Usuario usuario) {
        if (usuario.getPerfilAcesso() == PerfilAcesso.ADMIN_REDE) {
            return;
        }
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        if (!temAcessoOperacional(assinatura)) {
            throw new ExcecaoApi(
                    HttpStatus.FORBIDDEN,
                    "Pagamento pendente. Quite a assinatura para continuar usando o CredUp");
        }
    }

    @Transactional
    public void exigirGerenciamentoComercio(Usuario usuario) {
        if (usuario.getPerfilAcesso() == PerfilAcesso.ADMIN_REDE) {
            return;
        }
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        if (!temAcessoOperacional(assinatura)) {
            throw new ExcecaoApi(
                    HttpStatus.FORBIDDEN,
                    "Ative o plano profissional para gerenciar seus comércios");
        }
    }

    @Transactional
    public void exigirRelatorio(Usuario usuario) {
        if (usuario.getPerfilAcesso() == PerfilAcesso.ADMIN_REDE) {
            return;
        }
        var assinatura = obterDoUsuario(usuario);
        atualizarStatus(assinatura);
        if (!temAcessoOperacional(assinatura)) {
            throw new ExcecaoApi(
                    HttpStatus.FORBIDDEN,
                    "Relatórios em PDF estão disponíveis somente no plano pago");
        }
        if (!assinatura.getPlano().isRelatoriosCompletos()) {
            throw new ExcecaoApi(
                    HttpStatus.FORBIDDEN,
                    "Relatórios completos estão disponíveis nos planos Gestão e Rede");
        }
    }

    @Scheduled(cron = "0 * * * * *", zone = "America/Sao_Paulo")
    @Transactional
    public void atualizarAssinaturasVencidas() {
        assinaturas.findAll().forEach(this::atualizarStatus);
    }

    private Assinatura obterDoUsuario(Usuario usuario) {
        Comerciante comerciante = usuario instanceof FuncionarioComercio funcionario
                ? funcionario.getResponsavel()
                : usuario instanceof Comerciante dono
                        ? dono
                        : null;
        if (comerciante == null) {
            throw new ExcecaoApi(HttpStatus.FORBIDDEN, "Este perfil não possui assinatura comercial");
        }
        return obterPorComerciante(comerciante);
    }

    private Assinatura obterPorComerciante(Comerciante comerciante) {
        return assinaturas.findByComercianteId(comerciante.getId())
                .orElseGet(() -> {
                    var assinatura = new Assinatura();
                    assinatura.setComerciante(comerciante);
                    assinatura.setPlano(planoEssencial());
                    assinatura.setStatus(StatusAssinatura.AGUARDANDO_APROVACAO);
                    return assinaturas.save(assinatura);
                });
    }

    private Assinatura obter(UUID id) {
        return assinaturas.findById(id)
                .orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Assinatura não encontrada"));
    }

    private void atualizarStatus(Assinatura assinatura) {
        if (assinatura.getStatus() == StatusAssinatura.ATIVA
                && assinatura.getProximaCobranca() != null
                && !acessoEstaVigente(assinatura.getProximaCobranca(), Instant.now())) {
            assinatura.setStatus(StatusAssinatura.ATRASADA);
        }
    }

    private boolean temAcessoOperacional(Assinatura assinatura) {
        return assinatura.getStatus() == StatusAssinatura.ATIVA
                && assinatura.getProximaCobranca() != null
                && acessoEstaVigente(assinatura.getProximaCobranca(), Instant.now());
    }

    static boolean acessoEstaVigente(Instant vencimento, Instant agora) {
        return !agora.isAfter(vencimento);
    }

    private RespostaAssinatura mapear(Assinatura assinatura) {
        boolean ativa = temAcessoOperacional(assinatura);
        return new RespostaAssinatura(
                assinatura.getId(),
                assinatura.getComerciante().getId(),
                nomeComerciante(assinatura),
                assinatura.getComerciante().getEmail(),
                mapearPlano(assinatura.getPlano()),
                assinatura.getProximoPlano() == null
                        ? null
                        : mapearPlano(assinatura.getProximoPlano()),
                assinatura.getStatus(),
                assinatura.getInicioAssinatura(),
                assinatura.getProximaCobranca(),
                assinatura.getSolicitacaoAtivacaoEm(),
                assinatura.getPixPagoEm() == null ? null : assinatura.getPixValor(),
                assinatura.getPixPagoEm(),
                assinatura.getCreatedAt(),
                assinatura.getUpdatedAt(),
                temAcessoOperacional(assinatura),
                ativa && assinatura.getPlano().isRelatoriosCompletos());
    }

    private String nomeComerciante(Assinatura assinatura) {
        return assinatura.getComerciante().getFullname();
    }

    private RespostaPagamentoAssinatura mapearPagamento(
            PagamentoAssinatura pagamento) {
        var assinatura = pagamento.getAssinatura();
        return new RespostaPagamentoAssinatura(
                pagamento.getId(),
                nomeComerciante(assinatura),
                assinatura.getComerciante().getEmail(),
                pagamento.getValor(),
                pagamento.getPagoEm(),
                pagamento.getAcessoValidoAte());
    }

    private PlanoComercial planoEssencial() {
        return planos.findByCodigoAndAtivoTrue("ESSENCIAL")
                .orElseThrow(() -> new ExcecaoApi(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Plano Essencial indisponível"));
    }

    private RespostaPlano mapearPlano(PlanoComercial plano) {
        return new RespostaPlano(
                plano.getCodigo(),
                plano.getNome(),
                plano.getValorMensal(),
                plano.getLimiteOperadores(),
                plano.getMesesHistorico(),
                plano.isRelatoriosCompletos(),
                plano.isCentralCobranca(),
                plano.isIndicadoresAvancados(),
                plano.isImportacaoExportacao());
    }

}
