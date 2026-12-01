package br.com.nilma.portador.dominio

import java.time.LocalDateTime

/**
 * A página do cliente (portais/{token}) mostra uma cópia das entregas dele.
 * Quem confirma uma entrega regrava essa cópia — no entregas.html isso é o
 * portalMudou_ + atualizarPortalDoCliente_ (L14706). Aqui é a mesma conta.
 */
object Portal {
    const val MESES_NO_PORTAL = 4

    /** donosDoLinkDe_ (L14697): o próprio cliente e a principal do grupo, os que têm link. */
    fun donosDoLink(clienteId: String?, clientes: Map<String, Cliente>): List<Cliente> {
        val c = clienteId?.let { clientes[it] } ?: return emptyList()
        val donos = mutableListOf<Cliente>()
        if (!c.portalToken.isNullOrEmpty()) donos += c
        val principal = c.grupoLocal?.let { clientes[it] }
        if (principal != null && !principal.portalToken.isNullOrEmpty()) donos += principal
        return donos
    }

    /** empresasDoLink_ (L14688): quem segue outra empresa só responde por si; a principal leva o grupo. */
    fun empresasDoLink(dono: Cliente, clientes: Map<String, Cliente>): List<Cliente> {
        if (!dono.grupoLocal.isNullOrEmpty()) return listOf(dono)
        return listOf(dono) + clientes.values.filter { it.id != dono.id && it.grupoLocal == dono.id && it.ativo }
    }

    /** projecaoDaEntrega_ (L14655). */
    fun projecao(e: Entrega): Map<String, Any?> = mapOf(
        "id" to e.id,
        "competencia" to e.competencia,
        "itens" to e.itens.map { mapOf("tipo" to it.tipo, "valor" to it.valor) },
        "vencimento" to e.vencimento,
        "temGuia" to e.temGuia,
        "pagamento" to e.codigoPagamento?.takeIf { it.codigo.isNotEmpty() }
            ?.let { mapOf("tipo" to it.tipo.ifEmpty { "boleto" }, "codigo" to it.codigo) },
        "status" to e.status.ifEmpty { "pendente" },
        "quando" to (e.confirmadoEm ?: e.criadoEm),
        "recebedor" to e.recebedor,
        "temAssinatura" to e.temAssinatura,
        "temFoto" to e.temFoto,
        "motivoFalha" to if (e.status == "falha") e.motivoFalha else "",
        "peloLink" to (e.canal == "link" || e.recebidoPeloLink),
    )

    /**
     * O que vai no update de portais/{token}: clienteNome, entregas e escritorio.
     * [todas] são as entregas das empresas do link, lidas do SERVIDOR.
     */
    fun atualizacao(
        dono: Cliente,
        empresas: List<Cliente>,
        todas: List<Entrega>,
        escritorio: Escritorio,
        agoraIso: String,
        agora: LocalDateTime = LocalDateTime.now(),
    ): Map<String, Any?> {
        val comps = Rota.ultimasCompetencias(MESES_NO_PORTAL, agora)
        val nomeDe = empresas.associate { it.id to it.nomeFantasia.ifEmpty { it.nome } }
        val lista = todas
            .filter { it.clienteId in nomeDe }
            .distinctBy { it.id }
            .filter { it.status == "pendente" || it.competencia in comps }
            .sortedByDescending { it.confirmadoEm ?: it.criadoEm }
            .take(80)
            .map { e ->
                val p = projecao(e).toMutableMap()
                if (empresas.size > 1) p["empresa"] = nomeDe[e.clienteId].orEmpty()
                p
            }
        val comp = Rota.competenciaAtual(agora)
        val doHonorario = todas.filter { e ->
            e.competencia == comp && e.rotulos.any { t -> t.lowercase().let { "honor" in it || "boleto" in it } }
        }
        val entregue = doHonorario.any { it.status == "confirmada" }
        val extra = empresas.size - 1
        val nome = dono.nome + if (extra > 0) " e mais $extra " + if (extra == 1) "empresa" else "empresas" else ""
        return mapOf(
            "clienteNome" to nome,
            "entregas" to mapOf("atualizadoEm" to agoraIso, "lista" to lista),
            "escritorio" to mapOf(
                "pix" to Pix.copiaECola(escritorio.pixChave, escritorio.pixNome, escritorio.pixCidade),
                "nome" to escritorio.pixNome,
                "honorarioTexto" to escritorio.honorarioTexto,
                "whatsapp" to escritorio.whatsapp,
                "honorarioMes" to if (doHonorario.isNotEmpty()) comp else "",
                "honorarioEntregue" to entregue,
            ),
        )
    }
}
