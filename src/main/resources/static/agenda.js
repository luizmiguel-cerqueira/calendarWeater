const $ = id => document.getElementById(id)
const escrever = (id, texto) => $(id).textContent = texto
const elemento = (tag, texto) => {
  const el = document.createElement(tag)
  el.textContent = texto
  return el
}
let conta, tokens, renovando, selecionado, eventos = [], atual, localizacao
let versao = 0, consulta = 0
const caminho = id => '/eventos/' + id

function encerrar() {
  tokens = conta = atual = localizacao = null
  eventos = []
  versao++
  consulta++
  document.querySelectorAll('dialog').forEach(d => d.close())
  $('grade').replaceChildren()
  $('lista').replaceChildren()
  $('agenda').hidden = $('perfil').hidden = true
  $('acesso').hidden = false
  $('login').reset()
  $('evento').reset()
  for (const id of ['assunto','quando','texto','local','previsao','identidade','perfil','resultado','escolha','opcoes']) escrever(id,'')
  for (const id of ['destino','meuId','fuso']) $(id).value = ''
  cadastro(false)
}

async function api(rota, method = 'GET', dados, publico = false, repetir = true) {
  const acesso = tokens
  const sessao = conta?.id
  const headers = {}
  if (!publico) headers.Authorization = 'Bearer ' + acesso.tokenAcesso
  if (dados) headers['Content-Type'] = 'application/json'
  const r = await fetch('/api' + rota, {method, headers, body: JSON.stringify(dados)})
  if (!publico && sessao !== conta?.id) throw Error('Sessão encerrada.')
  if (!publico && r.status === 401 && repetir) {
    if (tokens === acesso) {
      renovando ??= api('/auth/renovar', 'POST', {tokenRenovacao: acesso.tokenRenovacao}, true)
        .then(novos => { if (tokens === acesso) tokens = novos })
        .catch(() => {
          if (tokens === acesso) encerrar()
          throw Error('Sessão expirada. Entre novamente.')
        }).finally(() => renovando = null)
      await renovando
    }
    if (tokens && sessao === conta?.id) return api(rota, method, dados, false, false)
    throw Error('Entre novamente.')
  }
  if (r.status === 204) return
  const corpo = await r.json().catch(() => ({}))
  if (!publico && sessao !== conta?.id) throw Error('Sessão encerrada.')
  if (!r.ok) throw Error(Object.values(corpo.erros || {}).join(' ') || corpo.detail || 'Falha na solicitação.')
  return corpo
}

function aviso(texto) {
  const area = document.querySelector('dialog[open]') || $('acesso').hidden && $('agenda') || $('acesso')
  area.querySelector('[role=alert]').textContent = texto
}
function executar(acao) {
  return async e => {
    e.preventDefault()
    const botao = e.submitter || e.currentTarget
    botao.disabled = true
    aviso('')
    try { await acao() }
    catch (erro) { aviso(erro instanceof TypeError ? 'Não foi possível concluir a operação. Verifique a conexão.' : erro.message) }
    finally { botao.disabled = false }
  }
}
function abrir(id) {
  $(id).showModal()
  aviso('')
}
document.querySelectorAll('.fechar').forEach(b => b.onclick = () => b.closest('dialog').close())

function cadastro(criar) {
  $('nomeCampo').hidden = !criar
  $('nome').required = criar
  $('senha').minLength = criar ? 12 : 1
  $('senha').autocomplete = criar ? 'new-password' : 'current-password'
  escrever('saudacao', criar ? 'Criar conta' : 'Boas-vindas')
  escrever('orientacao', criar ? 'Use uma senha com pelo menos 12 caracteres.' : 'Entre para acessar sua agenda.')
  escrever('entrar', criar ? 'Criar e entrar →' : 'Entrar →')
  escrever('alternar', criar ? 'Já tenho uma conta' : 'Criar uma conta')
  aviso('')
}
$('alternar').onclick = () => cadastro($('nomeCampo').hidden)
$('login').onsubmit = executar(async () => {
  const dados = {email: $('email').value, senha: $('senha').value}
  if ($('nome').required) {
    await api('/contas', 'POST', {...dados, nome: $('nome').value}, true)
    cadastro(false)
  }
  tokens = await api('/auth/login', 'POST', dados, true)
  $('senha').value = ''
  conta = await api('/contas/me')
  $('acesso').hidden = true
  $('agenda').hidden = $('perfil').hidden = false
  escrever('perfil', conta.nome + ' · Minha conta')
  await carregar(hoje())
})
$('perfil').onclick = () => {
  escrever('identidade', conta.email)
  $('meuId').value = conta.id
  $('fuso').value = conta.fusoHorario
  abrir('conta')
}
$('meuId').onclick = () => $('meuId').select()
for (const fuso of ['UTC', ...Intl.supportedValuesOf('timeZone')]) $('fusos').append(new Option(fuso))
$('preferencias').onsubmit = executar(async () => {
  conta = await api('/contas/me/fuso-horario', 'PUT', {fusoHorario: $('fuso').value})
  $('conta').close()
  await carregar(selecionado)
})
$('sair').onclick = executar(async () => {
  await api('/auth/sair', 'POST')
  encerrar()
})

// Datas de calendário usam UTC apenas para aritmética, sem deslocar dias inteiros.
const iso = data => data.toISOString().slice(0, 10)
const mover = (dia, n) => iso(new Date(Date.parse(dia) + n * 86400000))
const rotulo = (dia, opcoes) => new Date(dia).toLocaleDateString('pt-BR', {timeZone:'UTC', ...opcoes})
const formatos = new Map()
function civil(instante, timeZone = conta.fusoHorario) {
  if (!formatos.has(timeZone)) formatos.set(timeZone, new Intl.DateTimeFormat('sv-SE', {
    timeZone, year:'numeric', month:'2-digit', day:'2-digit', hour:'2-digit', minute:'2-digit', second:'2-digit'
  }))
  return formatos.get(timeZone).format(new Date(instante)).replace(' ', 'T')
}
const hoje = () => civil(Date.now()).slice(0,10)
function instante(campo, zona, original) {
  const valor = campo.value
  if (original && civil(original, zona).startsWith(valor)) return original
  const alvo = Date.parse(valor + 'Z')
  let ms = alvo
  for (let i = 0; i < 4; i++) {
    const ajuste = alvo - Date.parse(civil(ms, zona) + 'Z')
    if (!ajuste) return new Date(ms).toISOString()
    ms += ajuste
  }
  throw Error('Horário inexistente neste fuso. Escolha outro horário.')
}

function periodo(e) {
  if (e.dataDiaInteiro) return e.dataDiaInteiro.split('-').reverse().join('/') +
    (e.bloqueiaDia ? ' · Dia inteiro reservado' : ' · Dia inteiro livre')
  const dataHora = valor => new Date(valor).toLocaleString('pt-BR', {
    timeZone:conta.fusoHorario, dateStyle:'short', timeStyle:'short'
  })
  return dataHora(e.inicio) + ' – ' + dataHora(e.fim) + ' · ' + conta.fusoHorario
}
async function carregar(dia) {
  const pedido = ++versao
  selecionado = dia
  const primeiro = dia.slice(0,8) + '01'
  const inicio = mover(primeiro, -new Date(primeiro).getUTCDay())
  const ultimo = new Date(primeiro)
  ultimo.setUTCMonth(ultimo.getUTCMonth()+1, 0)
  const fim = mover(iso(ultimo), 6 - ultimo.getUTCDay())
  const mes = rotulo(primeiro, {month:'long', year:'numeric'})
  escrever('mes', mes[0].toUpperCase() + mes.slice(1))
  escrever('zona', conta.fusoHorario)
  eventos = []
  desenhar(inicio, fim)
  const lista = await api('/eventos?inicio=' + inicio + '&fim=' + fim)
  if (pedido !== versao) return
  eventos = lista.map(e => ({...e,
    de: e.dataDiaInteiro || civil(e.inicio).slice(0,10),
    ate: e.dataDiaInteiro || civil(Date.parse(e.fim)-1).slice(0,10),
    hora: e.dataDiaInteiro ? 'Dia inteiro' : civil(e.inicio).slice(11,16)
  }))
  desenhar(inicio, fim)
}
function desenhar(inicio, fim) {
  const grade = $('grade')
  grade.replaceChildren(...'Dom Seg Ter Qua Qui Sex Sáb'.split(' ').map(d => elemento('small',d)))
  const agora = hoje()
  for (let dia = inicio; dia <= fim; dia = mover(dia, 1)) {
    const itens = eventos.filter(e => e.de <= dia && dia <= e.ate)
    const b = elemento('button','')
    b.className = 'celula' + (dia === agora ? ' atual' : '') + (dia.slice(0,7) !== selecionado.slice(0,7) ? ' fora' : '')
    b.setAttribute('aria-pressed',dia === selecionado)
    b.setAttribute('aria-label',rotulo(dia,{dateStyle:'long'}) + ', eventos ' + itens.length)
    b.append(elemento('b', Number(dia.slice(-2))))
    itens.slice(0,2).forEach(e => {
      const marca = elemento('span', (e.compartilhadoComigo ? '↗ ' : '') + e.titulo)
      marca.style.setProperty('--cor',e.cor || '#16736b')
      b.append(marca)
    })
    if (itens.length > 2) b.append('+' + (itens.length-2))
    b.onclick = executar(() => carregar(dia))
    grade.append(b)
    if (dia !== selecionado) continue
    escrever('semana', rotulo(dia,{weekday:'long'}))
    escrever('dia',rotulo(dia,{day:'numeric',month:'long'}))
    const lista = $('lista')
    lista.replaceChildren()
    if (!itens.length) lista.append(elemento('p','Nenhum evento neste dia.'))
    for (const e of itens) {
      const item = elemento('button', e.titulo)
      item.className = 'item'
      item.style.setProperty('--cor', e.cor || '#16736b')
      item.append(elemento('span', (e.de < dia ? 'Em andamento' : e.hora) +
        (e.compartilhadoComigo ? ' · Compartilhado comigo' : '')))
      item.onclick = executar(() => detalhes(e.id))
      lista.append(item)
    }
  }
}
function mudarMes(n) {
  const data = new Date(selecionado)
  data.setUTCMonth(data.getUTCMonth()+n, 1)
  return carregar(iso(data))
}
$('anterior').onclick = executar(() => mudarMes(-1))
$('proximo').onclick = executar(() => mudarMes(1))
$('hoje').onclick = executar(() => carregar(hoje()))
$('atualizar').onclick = executar(() => carregar(selecionado))

const cidade = local => [local.cidade, local.estado, local.pais].filter(Boolean).join(', ')
function escolher(local) {
  consulta++
  localizacao = local
  $('cidade').value = ''
  $('opcoes').replaceChildren()
  escrever('escolha', local ? cidade(local) : '')
  $('remover').hidden = !local
}
$('remover').onclick = () => escolher(null)
$('cidade').oninput = () => {
  consulta++
  $('opcoes').replaceChildren()
}
$('cidade').onkeydown = e => {
  if (e.key === 'Enter') {
    e.preventDefault()
    $('buscar').click()
  }
}
$('buscar').onclick = executar(async () => {
  const pedido = ++consulta
  const termo = $('cidade').value.trim()
  if (!termo) throw Error('Digite o nome da cidade.')
  escrever('opcoes','Buscando…')
  try {
    const {cidades} = await api('/localizacoes?cidade=' + encodeURIComponent(termo))
    if (pedido !== consulta) return
    escrever('opcoes', cidades.length ? '' : 'Nenhuma cidade encontrada.')
    for (const local of cidades) {
      const b = elemento('button', cidade(local))
      b.type = 'button'
      b.onclick = () => escolher(local)
      $('opcoes').append(b)
    }
  } catch (erro) {
    if (pedido === consulta) escrever('opcoes', erro.message)
  }
})

function tipo() {
  const inteiro = $('inteiro').checked
  $('diario').hidden = !inteiro
  $('horario').hidden = inteiro
  $('data').disabled = !inteiro
  $('inicio').disabled = $('fim').disabled = inteiro
  $('data').required = inteiro
  $('inicio').required = $('fim').required = !inteiro
}
$('inteiro').onchange = tipo
const zonaEvento = () => atual?.fusoHorario || conta.fusoHorario
function editar(e) {
  atual = e
  $('evento').reset()
  escrever('acao', e ? 'Editar evento' : 'Novo evento')
  $('titulo').value = e?.titulo || ''
  $('descricao').value = e?.descricao || ''
  $('cor').value = e?.cor || '#16736b'
  $('inteiro').checked = !!e?.dataDiaInteiro
  $('bloquear').checked = !!e?.bloqueiaDia
  $('data').value = e?.dataDiaInteiro || selecionado
  $('inicio').value = e?.inicio ? civil(e.inicio,zonaEvento()) : selecionado + 'T09:00'
  $('fim').value = e?.fim ? civil(e.fim,zonaEvento()) : selecionado + 'T10:00'
  escrever('zonaEvento', zonaEvento())
  tipo()
  escolher(e?.localizacao)
  abrir('editor')
}
$('novo').onclick = () => editar(null)
$('editar').onclick = () => {
  $('detalhes').close()
  editar(atual)
}
$('evento').onsubmit = executar(async () => {
  if ($('cidade').value.trim()) throw Error('Escolha uma cidade nos resultados ou limpe a busca para continuar.')
  const dados = {
    titulo: $('titulo').value, descricao: $('descricao').value, cor: $('cor').value, localizacao
  }
  if ($('inteiro').checked) {
    dados.dataDiaInteiro = $('data').value
    dados.bloqueiaDia = $('bloquear').checked
  } else {
    dados.fusoHorario = zonaEvento()
    dados.inicio = instante($('inicio'), zonaEvento(), atual?.inicio)
    dados.fim = instante($('fim'), zonaEvento(), atual?.fim)
  }
  const salvo = await api(atual ? caminho(atual.id) : '/eventos', atual ? 'PUT' : 'POST', dados)
  $('editor').close()
  await carregar(salvo.dataDiaInteiro || civil(salvo.inicio).slice(0,10))
})

async function detalhes(id) {
  const e = await api(caminho(id))
  atual = e
  escrever('assunto',e.titulo)
  escrever('quando',periodo(e) + (e.compartilhadoComigo ? ' · Apenas leitura, sem reservar sua agenda' : ''))
  escrever('texto',e.descricao || '')
  $('dono').hidden = e.compartilhadoComigo
  $('destino').value = ''
  $('dono').querySelector('details').open = false
  escrever('resultado','')
  escrever('local',e.localizacao ? cidade(e.localizacao) : 'Previsão de chuva')
  escrever('previsao','Consultando…')
  abrir('detalhes')
  try {
    const p = await api(caminho(id) + '/previsao')
    if (atual !== e) return
    const valor = (n, unidade) => n == null ? 'indisponível' : n.toLocaleString('pt-BR') + unidade
    const faixa = h => h.inicio.slice(8,10) + '/' + h.inicio.slice(5,7) + ' · ' +
      h.inicio.slice(11,16) + '–' + h.fim.slice(11,16)
    const area = $('previsao')
    area.replaceChildren(elemento('strong','Máxima horária de precipitação (inclui neve) ' +
      valor(p.probabilidadeMaximaPercentual,'%')))
    if (p.pico) area.append(elemento('div','Pico em ' + faixa(p.pico)))
    area.append(elemento('p',p.fusoHorario + ' · Chuva e pancadas'))
    if (p.dataDiaInteiro) area.append(elemento('div','Total do dia · ' + valor(p.chuvaDiaMm,' mm')))
    else for (const h of p.horas) area.append(elemento('div',faixa(h) + ' · ' +
      valor(h.probabilidadePercentual,'%') + ' · ' + valor(h.chuvaMm,' mm')))
  } catch (erro) {
    if (atual === e) escrever('previsao',erro.message)
  }
}
$('excluir').onclick = executar(async () => {
  if (!confirm('Excluir este evento definitivamente?')) return
  await api(caminho(atual.id),'DELETE')
  $('detalhes').close()
  await carregar(selecionado)
})
async function compartilhar(method) {
  escrever('resultado','')
  const id = $('destino').value.trim()
  if (!/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(id)) throw Error('Informe um ID de conta válido.')
  await api(caminho(atual.id) + '/permissoes/' + id,method)
  escrever('resultado',method === 'PUT' ? 'Leitura concedida.' : 'Acesso revogado.')
}
$('conceder').onclick = executar(() => compartilhar('PUT'))
$('revogar').onclick = executar(() => compartilhar('DELETE'))
