package br.com.credup.commerce.application;

import br.com.credup.audit.application.ServicoAuditoria;
import br.com.credup.commerce.domain.Comercio;
import br.com.credup.commerce.domain.SolicitacaoComercio;
import br.com.credup.commerce.repository.RepositorioComercio;
import br.com.credup.commerce.repository.RepositorioSolicitacaoComercio;
import br.com.credup.defaults.repository.RepositorioClienteInadimplente;
import br.com.credup.identity.domain.Comerciante;
import br.com.credup.identity.domain.Usuario;
import br.com.credup.identity.repository.RepositorioComerciante;
import br.com.credup.shared.domain.PerfilAcesso;
import br.com.credup.shared.exception.ExcecaoApi;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ServicoExclusaoAdministrativaGestor {
    private final RepositorioComercio comercios;
    private final RepositorioSolicitacaoComercio solicitacoes;
    private final RepositorioComerciante comerciantes;
    private final RepositorioClienteInadimplente clientes;
    private final ServicoAuditoria auditoria;
    private final EntityManager entityManager;

    public ServicoExclusaoAdministrativaGestor(
            RepositorioComercio comercios,
            RepositorioSolicitacaoComercio solicitacoes,
            RepositorioComerciante comerciantes,
            RepositorioClienteInadimplente clientes,
            ServicoAuditoria auditoria,
            EntityManager entityManager) {
        this.comercios = comercios;
        this.solicitacoes = solicitacoes;
        this.comerciantes = comerciantes;
        this.clientes = clientes;
        this.auditoria = auditoria;
        this.entityManager = entityManager;
    }

    @Transactional
    public void excluirPorComercio(Usuario atual, UUID idComercioOuSolicitacao) {
        if (atual.getPerfilAcesso() != PerfilAcesso.ADMIN_REDE) {
            throw new ExcecaoApi(HttpStatus.FORBIDDEN, "Apenas o administrador pode excluir uma conta de gestor");
        }

        Comerciante gestor = obterGestor(idComercioOuSolicitacao);
        UUID gestorId = gestor.getId();
        String descricaoGestor = gestor.getFullname();
        List<UUID> clientesRelacionados = clientesRelacionadosAoGestor(gestorId);
        List<UUID> operadores = idsOperadores(gestorId);

        excluirDadosDeDividas(gestorId);
        excluirDadosDeAssinatura(gestorId);
        excluirDadosDeAcesso(gestorId, operadores);
        executar("DELETE FROM comentarios WHERE autor_id = :gestorId", gestorId);
        executar("DELETE FROM solicitacoes_comercio WHERE comerciante_id = :gestorId", gestorId);
        executar("DELETE FROM pagamentos WHERE comerciante_id = :gestorId", gestorId);
        executar("DELETE FROM comercios WHERE comerciante_id = :gestorId", gestorId);
        executar("DELETE FROM funcionarios_comercio WHERE responsavel_id = :gestorId", gestorId);
        excluirUsuarios(operadores);
        executar("DELETE FROM comerciantes WHERE id = :gestorId", gestorId);
        executar("DELETE FROM usuarios WHERE id = :gestorId", gestorId);
        excluirClientesSemDividas(clientesRelacionados);
        entityManager.clear();

        auditoria.registrar(
                atual,
                "EXCLUIR_CONTA_GESTOR",
                "Comerciante",
                gestorId,
                descricaoGestor,
                "Excluiu permanentemente a conta do gestor, seus operadores, comércios e dados vinculados");
    }

    private Comerciante obterGestor(UUID idComercioOuSolicitacao) {
        return comercios.findById(idComercioOuSolicitacao)
                .map(Comercio::getComerciante)
                .or(() -> solicitacoes.findById(idComercioOuSolicitacao)
                        .map(SolicitacaoComercio::getComerciante))
                .flatMap(gestor -> comerciantes.findByIdForUpdate(gestor.getId()))
                .orElseThrow(() -> new ExcecaoApi(HttpStatus.NOT_FOUND, "Comércio ou solicitação não encontrado"));
    }

    @SuppressWarnings("unchecked")
    private List<UUID> clientesRelacionadosAoGestor(UUID gestorId) {
        return entityManager.createNativeQuery("""
                        SELECT DISTINCT divida.cliente_id
                        FROM dividas divida
                        JOIN comercios comercio ON comercio.id = divida.comercio_id
                        WHERE comercio.comerciante_id = :gestorId
                        """)
                .setParameter("gestorId", gestorId)
                .getResultList();
    }

    @SuppressWarnings("unchecked")
    private List<UUID> idsOperadores(UUID gestorId) {
        return entityManager.createNativeQuery("""
                        SELECT id
                        FROM funcionarios_comercio
                        WHERE responsavel_id = :gestorId
                        """)
                .setParameter("gestorId", gestorId)
                .getResultList();
    }

    private void excluirDadosDeDividas(UUID gestorId) {
        String dividasDoGestor = "SELECT id FROM dividas WHERE comercio_id IN "
                + "(SELECT id FROM comercios WHERE comerciante_id = :gestorId)";
        executar("DELETE FROM notificacoes WHERE divida_id IN (" + dividasDoGestor + ")", gestorId);
        executar("DELETE FROM contestacoes WHERE divida_id IN (" + dividasDoGestor + ")", gestorId);
        executar("DELETE FROM dividas WHERE comercio_id IN "
                + "(SELECT id FROM comercios WHERE comerciante_id = :gestorId)", gestorId);
    }

    private void excluirDadosDeAssinatura(UUID gestorId) {
        String assinaturasDoGestor = "SELECT id FROM assinaturas WHERE comerciante_id = :gestorId";
        executar("DELETE FROM notificacoes_whatsapp_assinatura WHERE assinatura_id IN ("
                + assinaturasDoGestor + ")", gestorId);
        executar("DELETE FROM pagamentos_assinatura WHERE assinatura_id IN ("
                + assinaturasDoGestor + ")", gestorId);
        executar("DELETE FROM assinaturas WHERE comerciante_id = :gestorId", gestorId);
    }

    private void excluirDadosDeAcesso(UUID gestorId, List<UUID> operadores) {
        executar("DELETE FROM sessoes_atualizacao WHERE usuario_id = :gestorId", gestorId);
        executar("DELETE FROM solicitacoes_redefinicao_senha WHERE usuario_id = :gestorId", gestorId);
        executar("DELETE FROM registros_auditoria WHERE usuario_id = :gestorId", gestorId);
        for (UUID operadorId : operadores) {
            executar("DELETE FROM sessoes_atualizacao WHERE usuario_id = :id", operadorId);
            executar("DELETE FROM solicitacoes_redefinicao_senha WHERE usuario_id = :id", operadorId);
            executar("DELETE FROM registros_auditoria WHERE usuario_id = :id", operadorId);
        }
    }

    private void excluirUsuarios(List<UUID> idsUsuarios) {
        for (UUID idUsuario : idsUsuarios) {
            executar("DELETE FROM usuarios WHERE id = :id", idUsuario);
        }
    }

    private void excluirClientesSemDividas(List<UUID> idsClientes) {
        for (UUID idCliente : idsClientes) {
            boolean possuiOutraDivida = (boolean) entityManager.createNativeQuery("""
                            SELECT EXISTS (
                                SELECT 1
                                FROM dividas
                                WHERE cliente_id = :clienteId
                            )
                            """)
                    .setParameter("clienteId", idCliente)
                    .getSingleResult();
            if (!possuiOutraDivida) {
                clientes.deleteById(idCliente);
            }
        }
    }

    private void executar(String sql, UUID id) {
        entityManager.createNativeQuery(sql)
                .setParameter(sql.contains(":gestorId") ? "gestorId" : "id", id)
                .executeUpdate();
    }
}
