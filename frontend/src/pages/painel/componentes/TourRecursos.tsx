import { useEffect, useMemo, useState } from 'react'
import type { SecaoPainel } from '../constantes'

interface PassoTour {
  alvo: string
  secao: SecaoPainel
  titulo: string
  descricao: string
  disponivel: boolean
}

interface PropriedadesTourRecursos {
  administrador: boolean
  dono: boolean
  funcionario: boolean
  abrirSecao: (secao: SecaoPainel) => void
  fechar: () => void
}

export function TourRecursos({
  administrador,
  dono,
  funcionario,
  abrirSecao,
  fechar
}: PropriedadesTourRecursos) {
  const passos = useMemo(() => {
    const todosOsPassos: PassoTour[] = [
    {
      alvo: 'tour-visao-geral',
      secao: 'overview',
      titulo: 'Visão geral',
      descricao: 'É o resumo da sua operação. Os cartões mostram rapidamente a situação da rede e os atalhos levam às ações mais usadas.',
      disponivel: true
    },
    {
      alvo: 'tour-comercios',
      secao: 'commerces',
      titulo: 'Comércios',
      descricao: 'O gestor solicita e acompanha os seus pontos de venda. O administrador analisa, aprova ou recusa as solicitações.',
      disponivel: !funcionario
    },
    {
      alvo: 'tour-inadimplentes',
      secao: 'defaults',
      titulo: 'Inadimplentes',
      descricao: 'Aqui você consulta por nome, apelido ou CPF, cadastra novas dívidas e, quando a dívida é do seu comércio, pode editá-la, baixá-la ou excluí-la.',
      disponivel: true
    },
    {
      alvo: 'tour-relatorios',
      secao: 'relatorios',
      titulo: 'Relatórios',
      descricao: 'Filtre as dívidas pelo período de registro, comércio e situação. Primeiro visualize; depois imprima ou salve o PDF quando precisar.',
      disponivel: !funcionario
    },
    {
      alvo: 'tour-operadores',
      secao: 'staff',
      titulo: 'Operadores',
      descricao: 'O gestor cadastra operadores para trabalharem na sua rede. Eles consultam e cadastram clientes, sem administrar assinatura ou comércio.',
      disponivel: dono
    },
    {
      alvo: 'tour-assinatura',
      secao: 'assinatura',
      titulo: administrador ? 'Assinaturas da rede' : 'Minha assinatura',
      descricao: administrador
        ? 'Acompanhe todas as assinaturas, pagamentos e acessos da rede.'
        : 'Escolha o plano, gere a cobrança Pix e acompanhe seu histórico. Depois da confirmação do pagamento, o acesso é liberado automaticamente.',
      disponivel: !funcionario
    },
    {
      alvo: 'tour-recuperacao',
      secao: 'recovery',
      titulo: 'Recuperação de acesso',
      descricao: 'Somente o administrador pode localizar uma pessoa e gerar uma senha temporária para recuperação de acesso.',
      disponivel: administrador
    },
    {
      alvo: 'tour-logs',
      secao: 'auditoria',
      titulo: 'Logs da rede',
      descricao: 'Somente o administrador vê o histórico de ações: quem fez, o que fez e quando aconteceu.',
      disponivel: administrador
    },
    {
      alvo: 'tour-perfil',
      secao: 'perfil',
      titulo: 'Meu perfil e privacidade',
      descricao: 'Atualize seus dados e o PIN de recuperação. Use também o botão de exibir dados para mostrar ou ocultar informações sensíveis.',
      disponivel: true
    }
    ]

    return todosOsPassos.filter(passo => passo.disponivel)
  }, [administrador, dono, funcionario])

  const [indice, setIndice] = useState(0)
  const passo = passos[indice]

  useEffect(() => {
    if (!passo) return
    abrirSecao(passo.secao)
    const animacao = window.requestAnimationFrame(() => {
      const elemento = document.querySelector<HTMLElement>(`[data-tour="${passo.alvo}"]`)
      elemento?.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' })
      elemento?.classList.add('tour-destaque')
    })
    return () => {
      window.cancelAnimationFrame(animacao)
      document.querySelectorAll('.tour-destaque').forEach(elemento => elemento.classList.remove('tour-destaque'))
    }
  }, [abrirSecao, passo])

  if (!passo) return null
  const ultimo = indice === passos.length - 1

  return <div className="tour-recursos" role="dialog" aria-modal="true" aria-labelledby="titulo-tour-recursos">
    <div className="tour-recursos-sombra" aria-hidden="true" />
    <section className="cartao-tour-recursos">
      <button className="fechar-tour-recursos" type="button" onClick={fechar} aria-label="Fechar visita guiada">×</button>
      <p className="sobretitulo">Visita guiada · {indice + 1} de {passos.length}</p>
      <h2 id="titulo-tour-recursos">{passo.titulo}</h2>
      <p>{passo.descricao}</p>
      <div className="progresso-tour-recursos" aria-label={`Passo ${indice + 1} de ${passos.length}`}>
        {passos.map((item, posicao) => <span key={item.alvo} className={posicao === indice ? 'atual' : posicao < indice ? 'concluido' : ''} />)}
      </div>
      <footer>
        <button className="botao-texto-tour" type="button" onClick={fechar}>Pular tour</button>
        <div>
          {indice > 0 && <button className="botao-secundario" type="button" onClick={() => setIndice(atual => atual - 1)}>Voltar</button>}
          <button className="botao-primario" type="button" onClick={() => ultimo ? fechar() : setIndice(atual => atual + 1)}>
            {ultimo ? 'Concluir' : 'Próximo'}
          </button>
        </div>
      </footer>
    </section>
  </div>
}
