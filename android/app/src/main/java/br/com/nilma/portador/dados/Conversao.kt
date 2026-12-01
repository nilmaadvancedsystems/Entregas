package br.com.nilma.portador.dados

import br.com.nilma.portador.dominio.Cliente
import br.com.nilma.portador.dominio.CodigoPagamento
import br.com.nilma.portador.dominio.Contato
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Escritorio
import br.com.nilma.portador.dominio.Geo
import br.com.nilma.portador.dominio.Item
import br.com.nilma.portador.dominio.Janela
import br.com.nilma.portador.dominio.Lembrete
import br.com.nilma.portador.dominio.RotaPadrao
import br.com.nilma.portador.dominio.Usuario

// Documento do Firestore (Map) → modelo. Leitura tolerante: o banco tem
// documento de todas as épocas do Entregas (itens como texto, número como
// Long ou Double, campos que não existiam).

private fun Map<String, Any?>.texto(k: String): String = when (val v = this[k]) {
    is String -> v
    null -> ""
    else -> v.toString()
}

private fun Map<String, Any?>.textoOuNulo(k: String): String? = (this[k] as? String)?.takeIf { it.isNotEmpty() }
private fun Map<String, Any?>.bool(k: String): Boolean = this[k] == true
private fun Map<String, Any?>.num(k: String): Double? = (this[k] as? Number)?.toDouble()

@Suppress("UNCHECKED_CAST")
private fun Any?.comoMapa(): Map<String, Any?>? = this as? Map<String, Any?>

fun geoDe(v: Any?): Geo? {
    val m = v.comoMapa() ?: return null
    val lat = m.num("lat") ?: return null
    val lng = m.num("lng") ?: return null
    return Geo(lat, lng, m.num("accuracy"), m.textoOuNulo("precisao"))
}

fun entregaDe(id: String, d: Map<String, Any?>): Entrega = Entrega(
    id = id,
    clienteId = d.textoOuNulo("clienteId"),
    clienteNome = d.texto("clienteNome"),
    avulso = d.bool("avulso"),
    banco = d.textoOuNulo("banco"),
    competencia = d.texto("competencia"),
    vencimento = d.texto("vencimento"),
    itens = (d["itens"] as? List<*>).orEmpty().mapNotNull { i ->
        when (i) {
            is String -> Item(i, null)
            is Map<*, *> -> i.comoMapa()?.let { m -> Item(m.texto("tipo"), m.num("valor"), m.textoOuNulo("funcionario")) }
            else -> null
        }
    },
    zona = d.texto("zona"),
    status = d.texto("status").ifEmpty { "pendente" },
    criadoEm = d.texto("criadoEm"),
    ordemRota = d.num("ordemRota"),
    tentativa = d.num("tentativa")?.toInt() ?: 1,
    motivoTentativaAnterior = d.texto("motivoTentativaAnterior"),
    observacao = d.texto("observacao"),
    codigoPagamento = d["codigoPagamento"].comoMapa()?.let { CodigoPagamento(it.texto("tipo"), it.texto("codigo")) },
    temGuia = d.bool("temGuia"),
    canal = d.texto("canal"),
    recebidoPeloLink = d.bool("recebidoPeloLink"),
    recebedor = d.texto("recebedor"),
    temAssinatura = d.bool("temAssinatura"),
    temFoto = d.bool("temFoto"),
    motivoFalha = d.texto("motivoFalha"),
    confirmadoEm = d.textoOuNulo("confirmadoEm"),
    entregadoPor = d.texto("entregadoPor"),
    entregadoPorNome = d.texto("entregadoPorNome"),
)

fun clienteDe(id: String, d: Map<String, Any?>): Cliente = Cliente(
    id = id,
    nome = d.texto("nome"),
    nomeFantasia = d.texto("nomeFantasia"),
    codigoOrigem = d.texto("codigoOrigem"),
    telefone = d.texto("telefone"),
    endereco = d.texto("endereco"),
    bairro = d.texto("bairro"),
    cidade = d.texto("cidade"),
    pontoReferencia = d.texto("pontoReferencia"),
    zona = d.texto("zona"),
    geo = geoDe(d["geo"]),
    grupoLocal = d.textoOuNulo("grupoLocal"),
    diasEntrega = (d["diasEntrega"] as? List<*>).orEmpty().map { it.toString() },
    janela = d["janela"].comoMapa()?.let { j ->
        val de = j.texto("de")
        val ate = j.texto("ate")
        if (de.isNotEmpty() && ate.isNotEmpty()) Janela(de, ate) else null
    },
    portalToken = d.textoOuNulo("portalToken"),
    ativo = d["ativo"] != false,
    contatos = (d["contatos"] as? List<*>).orEmpty().mapNotNull { c ->
        c.comoMapa()?.let { Contato(it.texto("nome"), it.texto("papel"), it.texto("telefone")) }
    },
)

fun lembreteDe(id: String, d: Map<String, Any?>) = Lembrete(
    id = id,
    clienteId = d.texto("clienteId"),
    clienteNome = d.texto("clienteNome"),
    texto = d.texto("texto"),
    criadoPorNome = d.texto("criadoPorNome"),
    criadoEm = d.texto("criadoEm"),
)

fun rotaPadraoDe(d: Map<String, Any?>?): RotaPadrao {
    if (d == null) return RotaPadrao()
    val zonas = d["zonas"].comoMapa().orEmpty().mapValues { it.value?.toString().orEmpty() }
    val ordem = d["ordem"].comoMapa().orEmpty().mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toDouble() } }.toMap()
    return RotaPadrao(zonas, ordem)
}

fun escritorioDe(d: Map<String, Any?>?): Escritorio = if (d == null) Escritorio() else Escritorio(
    pixChave = d.texto("pixChave"),
    pixNome = d.texto("pixNome"),
    pixCidade = d.texto("pixCidade"),
    honorarioTexto = d.texto("honorarioTexto"),
    whatsapp = d.texto("whatsapp"),
)

/** papeisDoDoc_ (L12258): roles; senão o role antigo; senão só 'staff'. */
fun usuarioDe(uid: String, emailDaConta: String, d: Map<String, Any?>?): Usuario {
    if (d == null) return Usuario(uid, emailDaConta, emailDaConta, emptyList(), false)
    val roles = (d["roles"] as? List<*>)?.map { it.toString() }?.takeIf { it.isNotEmpty() }
        ?: d.textoOuNulo("role")?.let { listOf(it) }
        ?: listOf("staff")
    return Usuario(
        uid = uid,
        // O e-mail da CONTA (o do login), não o do cadastro: as regras conferem
        // entregadoPor == request.auth.token.email, como o auth.currentUser.email do site.
        email = emailDaConta.ifEmpty { d.textoOuNulo("email").orEmpty() },
        nome = d.textoOuNulo("nome") ?: emailDaConta,
        roles = roles,
        ativo = d["ativo"] != false,
    )
}
