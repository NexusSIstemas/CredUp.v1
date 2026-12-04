import type { FormEvent } from 'react'
import { CampoFlutuante } from '../../../components/CampoFlutuante'
import type { Divida } from '../../../types'
import { CLASSES_STATUS_DIVIDA, ROTULOS_STATUS_DIVIDA } from '../constantes'

interface PropriedadesSecaoInadimplentes {
  dividas: Divida[]
  busca: string
  dadosVisiveis: boolean
  alternarPrivacidade: () => void
  gestor: boolean
  operador: boolean
  alterarBusca: (busca: string) => void
  buscar: (event: FormEvent<HTMLFormElement>) => void
  darBaixa: (id: string) => void
  abrirCadastro: () => void
  abrirEdicao: (divida: Divida) => void
}

export function SecaoInadimplentes({
  dividas, busca, dadosVisiveis, alternarPrivacidade, gestor, operador, alterarBusca, buscar, darBaixa, abrirCadastro, abrirEdicao
}: PropriedadesSecaoInadimplentes) {
  return <section className="visualizacao-secao animar-entrada">
    <div className="titulo-secao"><div><p className="sobretitulo">Rede compartilhada</p><h2>Inadimplentes</h2></div><p>Consulte registros e gerencie dívidas sem expor o CPF completo.</p></div>
    <section className="painel-conteudo consulta-rede">
      <div className="cabecalho-painel-conteudo"><div><h2>Consulta da rede</h2><p>{dadosVisiveis ? 'Dados visíveis nesta listagem.' : 'Os dados sensíveis estão protegidos nesta listagem.'}</p></div>
        <form className="busca" onSubmit={buscar}><CampoFlutuante label="Insira o nome, CPF ou apelido"><input value={busca} maxLength={120} onChange={event => alterarBusca(event.target.value)} placeholder=" " /></CampoFlutuante><button>Buscar</button>{(gestor || operador) && <button type="button" className="botao-secundario" onClick={abrirCadastro}>Cadastrar nova dívida</button>}</form>
      </div>
      <p className="ajuda-tabela">Role para baixo para ver mais registros ou para o lado quando necessário.</p>
      <button
        type="button"
        className={`alternar-privacidade controle-privacidade-listagem ${dadosVisiveis ? 'visivel' : ''}`}
        onClick={alternarPrivacidade}
        aria-label={dadosVisiveis ? 'Ocultar todos os dados sensíveis' : 'Exibir dados sensíveis'}
      >
        <svg aria-hidden="true" viewBox="0 0 24 24" fill="none">
          <path d="M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6Z" />
          <circle cx="12" cy="12" r="2.75" />
          {!dadosVisiveis && <path d="m4 4 16 16" />}
        </svg>
        {dadosVisiveis ? 'Ocultar dados' : 'Exibir dados'}
      </button>
      <div className="envoltorio-tabela tabela-inadimplentes" tabIndex={0} role="region" aria-labelledby="titulo-tabela-inadimplentes">
        <table>
          <caption id="titulo-tabela-inadimplentes">Registros de inadimplência encontrados na rede</caption>
          <thead><tr><th scope="col">Cliente</th><th scope="col">CPF</th><th scope="col">Comércio</th><th scope="col">Datas</th><th scope="col">Valor</th><th scope="col" className="coluna-situacao">Situação</th><th scope="col" className="coluna-operacoes">Operações</th></tr></thead>
          <tbody>{dividas.map(divida => <tr key={divida.id} className={`linha-divida ${CLASSES_STATUS_DIVIDA[divida.status]}`}>
            <th scope="row"><strong className={!dadosVisiveis ? 'oculto' : ''}>{dadosVisiveis ? divida.cliente.nomeCompleto : 'Cliente protegido'}</strong>{dadosVisiveis && <small>Apelido: {divida.cliente.apelido}</small>}</th>
            <td className={!dadosVisiveis ? 'oculto' : ''}>{dadosVisiveis ? divida.cliente.cpfMascarado ?? 'Não informado' : '***.***.***-**'}</td>
            <td>{divida.nomeComercio}</td>
            <td className="datas-divida"><span><small>Dívida</small>{new Date(`${divida.dataDivida}T12:00:00`).toLocaleDateString('pt-BR')}</span><span><small>Cadastro</small>{new Date(divida.dataCadastro).toLocaleString('pt-BR')}</span></td>
            <td className={!dadosVisiveis ? 'oculto' : ''}><strong>{dadosVisiveis ? divida.valorDivida.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }) : 'R$ •••••'}</strong></td>
            <td className="coluna-situacao"><div className="situacao-divida"><span className={`indicador ${CLASSES_STATUS_DIVIDA[divida.status]}`}>{ROTULOS_STATUS_DIVIDA[divida.status]}</span>{divida.status !== 'PAID' && divida.podeDarBaixa && <button className="pequeno" onClick={() => darBaixa(divida.id)}>Dar baixa</button>}</div></td>
            <td className="coluna-operacoes">
              {gestor && divida.eComercioDoGestor && <button
                type="button"
                className="botao-icone-tabela"
                onClick={() => abrirEdicao(divida)}
                aria-label="Editar dívida"
                title="Editar dívida"
              >
                <svg aria-hidden="true" viewBox="0 0 24 24" fill="none">
                  <path d="m4 16.5-.8 4.3 4.3-.8L18.3 9.2l-3.5-3.5L4 16.5Z" />
                  <path d="m12.8 7.7 3.5 3.5" />
                  <path d="m15.5 5 1.1-1.1a2.1 2.1 0 0 1 3 3L18.3 8" />
                </svg>
              </button>}
            </td>
          </tr>)}
            {!dividas.length && <tr><td colSpan={7} className="vazio">Nenhum registro encontrado.</td></tr>}</tbody>
        </table>
      </div>
    </section>
  </section>
}
