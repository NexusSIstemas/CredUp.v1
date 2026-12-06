import type { Assinatura, Perfil, Sessao } from '../../types'
import {
  ROTULOS_PERFIL,
  ROTULOS_STATUS_ASSINATURA,
  type SecaoPainel
} from './constantes'

export interface PropriedadesNavegacao {
  sessao: Sessao
  perfil: Perfil | null
  assinatura: Assinatura | null
  secao: SecaoPainel
  quantidadeRecuperacoes: number
  dadosVisiveis?: boolean
  administrador: boolean
  dono: boolean
  funcionario: boolean
  barraLateralRecolhida?: boolean
  alternarBarraLateral?: () => void
  abrirSecao: (secao: SecaoPainel) => void
  alternarPrivacidade?: () => void
  iniciarTour?: () => void
  sair: () => void
}

export function BarraLateralPainel({
  sessao,
  perfil,
  assinatura,
  secao,
  quantidadeRecuperacoes,
  administrador,
  dono,
  funcionario,
  barraLateralRecolhida = false,
  alternarBarraLateral,
  abrirSecao,
  sair
}: PropriedadesNavegacao) {
  const nome = perfil?.nomeCompleto ?? sessao.nome

  return <aside className={barraLateralRecolhida ? 'barra-lateral-recolhida' : ''}>
      <div className="cabecalho-barra-lateral">
        <a className="marca" href="#" aria-label="CredUp"><span>C</span><b>CredUp</b></a>
        {alternarBarraLateral && <button
          type="button"
          className="alternar-barra-lateral"
          onClick={alternarBarraLateral}
          aria-label={barraLateralRecolhida ? 'Expandir menu lateral' : 'Recolher menu lateral'}
          aria-expanded={!barraLateralRecolhida}
          title={barraLateralRecolhida ? 'Expandir menu lateral' : 'Recolher menu lateral'}
        >
          <svg aria-hidden="true" viewBox="0 0 24 24" fill="none">
            <rect x="3.5" y="4.5" width="17" height="15" rx="2.5" />
            <path d="M10 4.5v15" />
          </svg>
        </button>}
      </div>
      <div className="mensagem-lateral"><small>Ambiente protegido</small><p>Gestão colaborativa para decisões de crédito mais seguras.</p></div>
      {!funcionario && <button data-tour="tour-assinatura" className={`botao-assinatura-lateral ${secao === 'assinatura' ? 'ativo' : ''}`} onClick={() => abrirSecao('assinatura')}>
        <span className="icone-assinatura-lateral">A</span>
        <span><strong>{administrador ? 'Assinaturas' : 'Minha assinatura'}</strong><small>{administrador ? 'Gerenciar planos' : assinatura ? ROTULOS_STATUS_ASSINATURA[assinatura.status] : 'Ver meu plano'}</small></span>
      </button>}
      <button data-tour="tour-perfil" className="perfil botao-perfil" onClick={() => abrirSecao('perfil')}><div className="avatar">{nome[0]}</div><div><strong>{nome}</strong><small>{ROTULOS_PERFIL[sessao.perfilAcesso]}</small></div></button>
      <button className="fantasma" onClick={sair}>Sair</button>
    </aside>
}

export function CabecalhoPainel({
  sessao,
  perfil,
  secao,
  quantidadeRecuperacoes,
  dadosVisiveis = false,
  administrador,
  dono,
  funcionario,
  abrirSecao,
  alternarPrivacidade,
  iniciarTour,
}: PropriedadesNavegacao) {
  const nome = perfil?.nomeCompleto ?? sessao.nome

  return <header className="cabecalho-painel">
      <div><p className="sobretitulo">Rede CredUp</p></div>
      <div className="acoes-cabecalho">
        <nav className="navegacao-superior" aria-label="Seções principais">
          <button data-tour="tour-visao-geral" className={secao === 'overview' ? 'ativo' : ''} onClick={() => abrirSecao('overview')}>Visão geral</button>
          {!funcionario && <button data-tour="tour-comercios" className={secao === 'commerces' ? 'ativo' : ''} onClick={() => abrirSecao('commerces')}>Comércios</button>}
          <button data-tour="tour-inadimplentes" className={secao === 'defaults' ? 'ativo' : ''} onClick={() => abrirSecao('defaults')}>Inadimplentes</button>
          {!funcionario && <button data-tour="tour-relatorios" className={secao === 'relatorios' ? 'ativo' : ''} onClick={() => abrirSecao('relatorios')}>Relatórios</button>}
          {dono && <button data-tour="tour-operadores" className={secao === 'staff' ? 'ativo' : ''} onClick={() => abrirSecao('staff')}>Operadores</button>}
          {administrador && <button data-tour="tour-recuperacao" className={secao === 'recovery' ? 'ativo' : ''} onClick={() => abrirSecao('recovery')}>
            Recuperação {quantidadeRecuperacoes > 0 && <span>{quantidadeRecuperacoes}</span>}
          </button>}
          {administrador && <button data-tour="tour-logs" className={secao === 'auditoria' ? 'ativo' : ''} onClick={() => abrirSecao('auditoria')}>Logs</button>}
          {secao !== 'defaults' && <button
            type="button"
            className={`alternar-privacidade controle-privacidade-global ${dadosVisiveis ? 'visivel' : ''}`}
            onClick={alternarPrivacidade}
            aria-label={dadosVisiveis ? 'Ocultar todos os dados sensíveis' : 'Exibir dados sensíveis'}
          >
            <svg aria-hidden="true" viewBox="0 0 24 24" fill="none">
              <path d="M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6Z" />
              <circle cx="12" cy="12" r="2.75" />
              {!dadosVisiveis && <path d="m4 4 16 16" />}
            </svg>
            {dadosVisiveis ? 'Ocultar dados' : 'Exibir dados'}
          </button>}
          {iniciarTour && <button type="button" className="botao-tour" onClick={iniciarTour} aria-label="Conhecer os recursos do CredUp" title="Conhecer os recursos">?</button>}
        </nav>
      </div>
    </header>
}
