package br.com.credup.auth.application;

import br.com.credup.auth.api.DtosAutenticacao.SolicitacaoEntrada;
import br.com.credup.auth.domain.SessaoAtualizacao;
import br.com.credup.auth.repository.RepositorioSessaoAtualizacao;
import br.com.credup.audit.repository.RepositorioRegistroAuditoria;
import br.com.credup.billing.application.ServicoAssinatura;
import br.com.credup.commerce.repository.RepositorioComercio;
import br.com.credup.identity.domain.Usuario;
import br.com.credup.identity.repository.RepositorioComerciante;
import br.com.credup.identity.repository.RepositorioUsuario;
import br.com.credup.security.ServicoJwt;
import br.com.credup.shared.domain.PerfilAcesso;
import br.com.credup.auth.repository.RepositorioSolicitacaoRedefinicaoSenha;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.when;

@DataJpaTest
@Import({ServicoAutenticacao.class, ServicoSessaoAtualizacao.class})
class ServicoAutenticacaoSessaoTest {
    @Autowired
    private ServicoAutenticacao autenticacao;

    @Autowired
    private RepositorioUsuario usuarios;

    @Autowired
    private RepositorioSessaoAtualizacao sessoes;

    @MockBean
    private RepositorioComerciante comerciantes;

    @MockBean
    private PasswordEncoder codificador;

    @MockBean
    private ServicoJwt jwt;

    @MockBean
    private RepositorioComercio comercios;

    @MockBean
    private RepositorioSolicitacaoRedefinicaoSenha solicitacoesRedefinicao;

    @MockBean
    private ServicoAssinatura assinaturas;

    @MockBean
    private RepositorioRegistroAuditoria auditoria;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void loginPersistsRefreshSession() {
        var usuario = new Usuario();
        usuario.setFullname("Ana Silva");
        usuario.setCpf("12345678901");
        usuario.setEmail("ana@example.com");
        usuario.setSenha("hash");
        usuario.setPerfilAcesso(PerfilAcesso.MERCHANT_OWNER);
        usuarios.saveAndFlush(usuario);

        when(codificador.matches("senha", "hash")).thenReturn(true);
        when(jwt.generate(usuario)).thenReturn("access-token");

        var login = autenticacao.login(new SolicitacaoEntrada("ana@example.com", "senha"));

        assertEquals(1, sessoes.count());
        SessaoAtualizacao sessao = sessoes.findAll().get(0);
        assertEquals(usuario.getId(), sessao.getUsuario().getId());

        var renovada = autenticacao.atualizarSessao(login.refreshToken().valor());

        assertNotEquals(login.refreshToken().valor(), renovada.refreshToken().valor());
    }
}
