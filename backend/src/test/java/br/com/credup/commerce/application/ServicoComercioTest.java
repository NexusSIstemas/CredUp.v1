package br.com.credup.commerce.application;

import br.com.credup.audit.application.ServicoAuditoria;
import br.com.credup.billing.application.ServicoAssinatura;
import br.com.credup.billing.api.DtosAssinatura.RespostaAssinatura;
import br.com.credup.billing.domain.StatusAssinatura;
import br.com.credup.commerce.domain.Comercio;
import br.com.credup.commerce.domain.Endereco;
import br.com.credup.commerce.repository.RepositorioComercio;
import br.com.credup.commerce.repository.RepositorioSolicitacaoComercio;
import br.com.credup.defaults.repository.RepositorioDivida;
import br.com.credup.identity.domain.Comerciante;
import br.com.credup.identity.domain.Usuario;
import br.com.credup.shared.domain.PerfilAcesso;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ServicoComercioTest {
    @Test
    void includesSubscriptionStatusInAdminCommerceResponses() {
        var comercios = mock(RepositorioComercio.class);
        var solicitacoes = mock(RepositorioSolicitacaoComercio.class);
        var assinaturas = mock(ServicoAssinatura.class);
        var admin = mock(Usuario.class);
        var gestorComAssinaturaAtivaId = UUID.randomUUID();
        var gestorAguardandoPagamentoId = UUID.randomUUID();
        var listaComercios = List.of(
                comercioDoGestor(gestorComAssinaturaAtivaId),
                comercioDoGestor(gestorAguardandoPagamentoId));
        when(admin.getPerfilAcesso()).thenReturn(PerfilAcesso.ADMIN_REDE);
        when(comercios.findAll()).thenReturn(listaComercios);
        when(solicitacoes.findAll()).thenReturn(List.of());
        when(assinaturas.listarTodas()).thenReturn(List.of(
                assinatura(gestorComAssinaturaAtivaId, StatusAssinatura.ATIVA),
                assinatura(gestorAguardandoPagamentoId, StatusAssinatura.AGUARDANDO_PAGAMENTO)));

        var service = new ServicoComercio(
                comercios,
                solicitacoes,
                mock(RepositorioDivida.class),
                mock(ServicoAuditoria.class),
                assinaturas,
                Optional.empty());

        var respostas = service.list(admin, null);

        assertEquals(StatusAssinatura.ATIVA, respostas.get(0).statusAssinatura());
        assertEquals(StatusAssinatura.AGUARDANDO_PAGAMENTO, respostas.get(1).statusAssinatura());
    }

    private RespostaAssinatura assinatura(UUID gestorId, StatusAssinatura status) {
        return new RespostaAssinatura(null, gestorId, null, null, null, null,
                status, null, null, null, null, null, null, null, false, false);
    }

    private Comercio comercioDoGestor(UUID gestorId) {
        var gestor = mock(Comerciante.class);
        when(gestor.getId()).thenReturn(gestorId);
        var comercio = new Comercio();
        comercio.setComercioName("Comércio");
        comercio.setEndereco(new Endereco());
        comercio.setComerciante(gestor);
        return comercio;
    }
}
