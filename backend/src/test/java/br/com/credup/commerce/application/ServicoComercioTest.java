package br.com.credup.commerce.application;

import br.com.credup.audit.application.ServicoAuditoria;
import br.com.credup.billing.application.ServicoAssinatura;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ServicoComercioTest {
    @Test
    void includesGestorActiveStatusInCommerceResponses() {
        var comercios = mock(RepositorioComercio.class);
        var solicitacoes = mock(RepositorioSolicitacaoComercio.class);
        var admin = mock(Usuario.class);
        var listaComercios = List.of(comercioComGestorAtivo(true), comercioComGestorAtivo(false));
        when(admin.getPerfilAcesso()).thenReturn(PerfilAcesso.ADMIN_REDE);
        when(comercios.findAll()).thenReturn(listaComercios);
        when(solicitacoes.findAll()).thenReturn(List.of());

        var service = new ServicoComercio(
                comercios,
                solicitacoes,
                mock(RepositorioDivida.class),
                mock(ServicoAuditoria.class),
                mock(ServicoAssinatura.class),
                Optional.empty());

        var respostas = service.list(admin, null);

        assertTrue(respostas.get(0).gestorAtivo());
        assertFalse(respostas.get(1).gestorAtivo());
    }

    private Comercio comercioComGestorAtivo(boolean ativo) {
        var gestor = mock(Comerciante.class);
        when(gestor.isEnabled()).thenReturn(ativo);
        var comercio = new Comercio();
        comercio.setComercioName("Comércio");
        comercio.setEndereco(new Endereco());
        comercio.setComerciante(gestor);
        return comercio;
    }
}
