package br.com.credup.defaults.application;

import br.com.credup.audit.domain.RegistroAuditoria;
import br.com.credup.audit.repository.RepositorioRegistroAuditoria;
import br.com.credup.billing.domain.Assinatura;
import br.com.credup.billing.domain.StatusAssinatura;
import br.com.credup.commerce.application.ServicoComercio;
import br.com.credup.billing.application.ServicoAssinatura;
import br.com.credup.defaults.api.DtosInadimplencia.*;
import br.com.credup.defaults.domain.*;
import br.com.credup.defaults.repository.*;
import br.com.credup.identity.domain.Usuario;
import br.com.credup.shared.domain.*;
import br.com.credup.shared.exception.ExcecaoApi;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.*;

@Service
public class ServicoInadimplencia {
    private final RepositorioClienteInadimplente clients;
    private final RepositorioDivida debts;
    private final ServicoComercio commerceService;
    private final RepositorioRegistroAuditoria auditLogs;
    private final ServicoAssinatura assinaturas;
    private final EntityManager entityManager;

    public ServicoInadimplencia(RepositorioClienteInadimplente clients, RepositorioDivida debts, ServicoComercio commerceService,
                          RepositorioRegistroAuditoria auditLogs, ServicoAssinatura assinaturas,
                          EntityManager entityManager) {
        this.clients = clients;
        this.debts = debts;
        this.commerceService = commerceService;
        this.auditLogs = auditLogs;
        this.assinaturas = assinaturas;
        this.entityManager = entityManager;
    }

    @Transactional
    public RespostaDivida create(Usuario current, SolicitacaoCriacaoDivida request) {
        assinaturas.exigirAcessoOperacional(current);
        var commerce = commerceService.get(request.idComercio());
        commerceService.requireAccess(current, commerce);
        if (commerce.getStatus() != StatusComercio.APPROVED)
            throw new ExcecaoApi(HttpStatus.UNPROCESSABLE_ENTITY, "O comércio precisa estar aprovado");
        if (request.dataDivida().isBefore(LocalDate.of(2000, 1, 1)))
            throw new ExcecaoApi(HttpStatus.UNPROCESSABLE_ENTITY,
                    "A data da dívida deve ser a partir de 01/01/2000");
        String cpf = normalizeCpf(request.cliente().cpf());
        var client = cpf == null
                ? createClient(request.cliente(), null)
                : clients.findByCpf(cpf)
                        .orElseGet(() -> createClient(request.cliente(), cpf));
        var debt = new Divida();
        debt.setClient(client);
        debt.setComercio(commerce);
        debt.setDividaValue(request.valorDivida());
        debt.setDateValue(request.dataDivida());
        debt.setDescription(request.descricao());
        debt.setHasInterest(request.possuiJuros());
        debt.setInterestRate(request.possuiJuros() ? request.taxaJuros() : null);
        debts.save(debt);
        auditLogs.save(RegistroAuditoria.of(current, "CRIAR_DIVIDA", "Divida", debt.getId(),
                client.getFullname(),
                "Cadastrou uma dívida no comércio " + commerce.getComercioName()));
        return map(debt, current);
    }

    @Transactional
    public RespostaDivida update(
            Usuario current,
            UUID id,
            SolicitacaoAtualizacaoDivida request) {
        assinaturas.exigirAcessoOperacional(current);
        var debt = debts.findById(id)
                .orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Dívida não encontrada"));
        exigirGestorDaDivida(current, debt);

        var commerce = commerceService.get(request.idComercio());
        commerceService.requireAccess(current, commerce);
        if (commerce.getStatus() != StatusComercio.APPROVED) {
            throw new ExcecaoApi(HttpStatus.UNPROCESSABLE_ENTITY, "O comércio precisa estar aprovado");
        }

        if (debt.getStatus() == StatusDivida.PAID || debt.getStatus() == StatusDivida.CANCELED) {
            throw new ExcecaoApi(HttpStatus.CONFLICT, "Uma dívida encerrada não pode ser editada");
        }
        if (request.dataDivida().isBefore(LocalDate.of(2000, 1, 1))) {
            throw new ExcecaoApi(HttpStatus.UNPROCESSABLE_ENTITY,
                    "A data da dívida deve ser a partir de 01/01/2000");
        }

        atualizarCliente(debt.getClient(), request.cliente());
        debt.setComercio(commerce);
        debt.setDividaValue(request.valorDivida());
        debt.setDateValue(request.dataDivida());
        debt.setDescription(request.descricao());
        auditLogs.save(RegistroAuditoria.of(current, "EDITAR_DIVIDA", "Divida", debt.getId(),
                debt.getClient().getFullname(),
                "Atualizou os dados da dívida e do cliente no comércio "
                        + commerce.getComercioName()));
        return map(debt, current);
    }

    private void atualizarCliente(ClienteInadimplente client, SolicitacaoCliente request) {
        String cpf = normalizeCpf(request.cpf());
        if (cpf != null && !cpf.equals(client.getCpf())) {
            clients.findByCpf(cpf)
                    .filter(existing -> !existing.getId().equals(client.getId()))
                    .ifPresent(existing -> {
                        throw new ExcecaoApi(HttpStatus.CONFLICT, "CPF já pertence a outro cliente");
                    });
            client.setCpf(cpf);
        }
        client.setFullname(request.nome().trim());
        client.setNickname(normalizeNickname(request.apelido()));
        client.setTelephone(request.telefone());
        client.setResidence(request.residencia());
    }

    private ClienteInadimplente createClient(
            SolicitacaoCliente request,
            String cpf) {
        var client = new ClienteInadimplente();
        client.setFullname(request.nome());
        client.setNickname(normalizeNickname(request.apelido()));
        client.setCpf(cpf);
        client.setTelephone(request.telefone());
        client.setResidence(request.residencia());
        client.setDescription(request.descricao());
        try {
            return clients.saveAndFlush(client);
        } catch (DataIntegrityViolationException ex) {
            if (cpf == null) {
                throw ex;
            }
            return clients.findByCpf(cpf).orElseThrow(() -> ex);
        }
    }

    private String normalizeNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            return null;
        }
        return nickname.trim();
    }

    private String normalizeCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }
        return cpf.trim();
    }

    @Transactional(readOnly = true)
    public Page<RespostaDivida> list(Usuario current, String search, UUID commerceId, StatusDivida status,
            BigDecimal minValue, BigDecimal maxValue, Pageable pageable) {
        assinaturas.exigirAcessoOperacional(current);
        commerceService.exigirComercioAprovadoParaConsulta(current);
        Specification<Divida> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                var normalizedSearch = search.trim().toLowerCase(Locale.ROOT);
                var textPattern = "%" + normalizedSearch + "%";
                List<Predicate> criteriosBusca = new ArrayList<>();
                criteriosBusca.add(cb.like(
                        cb.lower(root.get("client").get("fullname")), textPattern));
                criteriosBusca.add(cb.like(
                        cb.lower(root.get("client").get("nickname")), textPattern));
                var cpfDigits = normalizedSearch.replaceAll("\\D", "");
                if (!cpfDigits.isEmpty()) {
                    criteriosBusca.add(cb.like(
                            root.get("client").get("cpf"), cpfDigits + "%"));
                }
                predicates.add(cb.or(criteriosBusca.toArray(Predicate[]::new)));
            }
            if (commerceId != null) predicates.add(cb.equal(root.get("commerce").get("id"), commerceId));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (minValue != null) predicates.add(cb.greaterThanOrEqualTo(root.get("debtValue"), minValue));
            if (maxValue != null) predicates.add(cb.lessThanOrEqualTo(root.get("debtValue"), maxValue));
            adicionarFiltroDeAssinaturaAtiva(current, root, query, cb, predicates);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return debts.findAll(spec, pageable).map(divida -> map(divida, current));
    }

    /**
     * A rede só compartilha registros de gestores com assinatura realmente ativa.
     * O administrador mantém a visão completa para suporte e auditoria.
     */
    private void adicionarFiltroDeAssinaturaAtiva(Usuario current, Root<Divida> root,
            jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder cb, List<Predicate> predicates) {
        if (current.getPerfilAcesso() == PerfilAcesso.ADMIN_REDE) return;

        Subquery<UUID> assinaturasAtivas = query.subquery(UUID.class);
        Root<Assinatura> assinatura = assinaturasAtivas.from(Assinatura.class);
        assinaturasAtivas.select(assinatura.get("comerciante").get("id"));
        assinaturasAtivas.where(
                cb.equal(assinatura.get("status"), StatusAssinatura.ATIVA),
                cb.isNotNull(assinatura.get("proximaCobranca")),
                cb.greaterThanOrEqualTo(assinatura.get("proximaCobranca"), Instant.now()));

        predicates.add(root.get("commerce").get("comerciante").get("id").in(assinaturasAtivas));
    }

    @Transactional
    public DetalhesCliente clientDetail(Usuario current, UUID id) {
        assinaturas.exigirAcessoOperacional(current);
        commerceService.exigirComercioAprovadoParaConsulta(current);
        var c = clients.findById(id).orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Cliente não encontrado"));
        auditLogs.save(RegistroAuditoria.of(current, "VIEW_FULL_CPF", "ClienteInadimplente", id,
                c.getFullname() + " ", "Consultou os dados detalhados do cliente"));
        return new DetalhesCliente(c.getId(), c.getFullname(), c.getNickname(), mask(c.getCpf()),
                c.getTelephone(), c.getResidence(), c.getDescription());
    }

    @Transactional
    public RespostaDivida settle(Usuario current, UUID id) {
        assinaturas.exigirAcessoOperacional(current);
        var debt = debts.findById(id).orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Dívida não encontrada"));
        commerceService.requireAccess(current, debt.getComercio());
        if (debt.getStatus() == StatusDivida.PAID || debt.getStatus() == StatusDivida.CANCELED)
            throw new ExcecaoApi(HttpStatus.CONFLICT, "A dívida já está encerrada");
        debt.setStatus(StatusDivida.PAID);
        auditLogs.save(RegistroAuditoria.of(current, "DAR_BAIXA_DIVIDA", "Divida", debt.getId(),
                debt.getClient().getFullname(),
                "Deu baixa na dívida do comércio " + debt.getComercio().getComercioName()));
        return map(debt, current);
    }

    @Transactional
    public void delete(Usuario current, UUID id) {
        assinaturas.exigirAcessoOperacional(current);
        var debt = debts.findById(id)
                .orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Dívida não encontrada"));
        exigirGestorDaDivida(current, debt);

        String nomeCliente = debt.getClient().getFullname();
        String nomeComercio = debt.getComercio().getComercioName();
        entityManager.createNativeQuery("DELETE FROM notificacoes WHERE divida_id = :dividaId")
                .setParameter("dividaId", id)
                .executeUpdate();
        entityManager.createNativeQuery("DELETE FROM contestacoes WHERE divida_id = :dividaId")
                .setParameter("dividaId", id)
                .executeUpdate();
        debts.delete(debt);
        auditoriaExclusao(current, id, nomeCliente, nomeComercio);
    }

    private void auditoriaExclusao(
            Usuario current,
            UUID idDivida,
            String nomeCliente,
            String nomeComercio) {
        auditLogs.save(RegistroAuditoria.of(current, "EXCLUIR_DIVIDA", "Divida", idDivida,
                nomeCliente, "Excluiu permanentemente a dívida do comércio " + nomeComercio));
    }

    private void exigirGestorDaDivida(Usuario current, Divida debt) {
        if (current == null
                || current.getPerfilAcesso() != PerfilAcesso.MERCHANT_OWNER
                || !Objects.equals(debt.getComercio().getComerciante().getId(), current.getId())) {
            throw new ExcecaoApi(HttpStatus.FORBIDDEN,
                    "Apenas o gestor do comércio pode editar ou excluir esta dívida");
        }
    }

    private RespostaDivida map(Divida d, Usuario current) {
        var c = d.getClient();
        boolean eComercioDoGestor = current != null
                && current.getPerfilAcesso() == PerfilAcesso.MERCHANT_OWNER
                && Objects.equals(d.getComercio().getComerciante().getId(), current.getId());
        return new RespostaDivida(d.getId(),
                new ResumoCliente(c.getId(), c.getFullname(), c.getNickname(), mask(c.getCpf())),
                d.getComercio().getId(), d.getComercio().getComercioName(), d.getDividaValue(),
                d.getDateValue(), d.getCreatedAt(), d.getDescription(), d.isHasInterest(), d.getInterestRate(), d.getStatus(),
                eComercioDoGestor, eComercioDoGestor);
    }

    static String mask(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }
        return cpf.substring(0, 3) + ".***.***-" + cpf.substring(9, 11);
    }

}
