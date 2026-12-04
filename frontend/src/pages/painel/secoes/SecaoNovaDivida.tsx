import type { FormEvent } from 'react'
import { CampoFlutuante } from '../../../components/CampoFlutuante'
import type { Comercio, Divida } from '../../../types'
import { dataAtual, limitarAnoData, mascararCpf, mascararMoeda, mascararTelefone } from '../formatadores'

interface PropriedadesSecaoNovaDivida {
  comercios: Comercio[]
  salvar: (event: FormEvent<HTMLFormElement>) => void
  cancelar: () => void
  dividaEmEdicao: Divida | null
  gestor: boolean
  excluir: () => void
}

export function SecaoNovaDivida({ comercios, salvar, cancelar, dividaEmEdicao, gestor, excluir }: PropriedadesSecaoNovaDivida) {
  const comerciosAprovados = comercios.filter(comercio => comercio.status === 'APPROVED')
  const editando = dividaEmEdicao !== null

  return <section className="visualizacao-secao animar-entrada">
    <div className="titulo-secao"><div><p className="sobretitulo">{editando ? 'Edição' : 'Cadastro'}</p><h2>{editando ? 'Editar dívida' : 'Nova dívida'}</h2></div><p>{editando ? 'Atualize todos os dados deste registro.' : 'Registre uma dívida para um comércio aprovado.'}</p></div>
    <section className="painel-conteudo painel-formulario">
      <form onSubmit={salvar} className="formulario-compacto formulario-divida">
        <CampoFlutuante label="Comércio"><select name="idComercio" defaultValue={dividaEmEdicao?.idComercio ?? ''} required><option value="" disabled></option>{comerciosAprovados.map(comercio => <option key={comercio.id} value={comercio.id}>{comercio.nomeComercio}</option>)}</select></CampoFlutuante>
        <div className="grade-formulario">
          <CampoFlutuante label="Nome completo"><input name="nome" defaultValue={dividaEmEdicao?.cliente.nomeCompleto ?? ''} placeholder=" " required /></CampoFlutuante>
          <CampoFlutuante label="Apelido"><input name="apelido" maxLength={120} defaultValue={dividaEmEdicao?.cliente.apelido ?? ''} placeholder=" " required /></CampoFlutuante>
          <CampoFlutuante label={editando ? 'Novo CPF (opcional)' : 'CPF (opcional): 000.000.000-00'}><input name="cpf" inputMode="numeric" maxLength={14} placeholder=" " onInput={event => { event.currentTarget.value = mascararCpf(event.currentTarget.value) }} /></CampoFlutuante>
          <CampoFlutuante label="Telefone: (11) 99999-9999"><input name="telefone" inputMode="tel" maxLength={15} defaultValue={dividaEmEdicao?.cliente.telefone ?? ''} placeholder=" " onInput={event => { event.currentTarget.value = mascararTelefone(event.currentTarget.value) }} /></CampoFlutuante>
        </div>
        <CampoFlutuante label="Endereço do cliente"><input name="residencia" defaultValue={dividaEmEdicao?.cliente.residencia ?? ''} placeholder=" " /></CampoFlutuante>
        <div className="grade-formulario">
          <CampoFlutuante label="Valor: R$ 0,00"><input name="valorDivida" type="text" inputMode="numeric" defaultValue={dividaEmEdicao ? mascararMoeda(String(Math.round(dividaEmEdicao.valorDivida * 100))) : ''} placeholder=" " onInput={event => { event.currentTarget.value = mascararMoeda(event.currentTarget.value) }} required /></CampoFlutuante>
          <CampoFlutuante label="Data da dívida"><input name="dataDivida" type="date" defaultValue={dividaEmEdicao?.dataDivida ?? ''} placeholder=" " min="2000-01-01" max={dataAtual()} onInput={event => limitarAnoData(event.currentTarget)} required /></CampoFlutuante>
        </div>
        <CampoFlutuante label="Descrição da dívida"><textarea name="descricao" defaultValue={dividaEmEdicao?.descricao ?? ''} placeholder=" " /></CampoFlutuante>
        {editando && <p className="aviso-edicao-divida">Você pode alterar todos os dados. Para manter o CPF atual protegido, deixe o campo “Novo CPF” vazio; informe-o somente se quiser substituí-lo.</p>}
        <div className="acoes-formulario"><button type="submit">{editando ? 'Salvar alterações' : 'Cadastrar dívida'}</button><button type="button" className="botao-secundario" onClick={cancelar}>Cancelar</button>{editando && gestor && dividaEmEdicao.eComercioDoGestor && <button type="button" className="perigo" onClick={excluir}>Excluir dívida</button>}</div>
      </form>
    </section>
  </section>
}
