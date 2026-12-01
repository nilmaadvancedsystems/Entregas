package br.com.nilma.portador.dominio

import java.time.LocalDateTime
import java.time.OffsetDateTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * As regras da Rota, iguais às do entregas.html (o número da linha de lá vai
 * em cada função). Se mudar lá, muda aqui — os testes em src/test conferem.
 */
object Rota {

    private val ORDEM_DAS_ZONAS = mapOf("superior" to 0, "central" to 1, "inferior" to 2)

    /** chaveDaParada_ (L7774): grupoLocal || clienteId || clienteNome. */
    fun chaveDaParada(e: Entrega, clientes: Map<String, Cliente>): String {
        val c = e.clienteId?.takeIf { it.isNotEmpty() }?.let { clientes[it] }
        return c?.grupoLocal?.takeIf { it.isNotEmpty() }
            ?: e.clienteId?.takeIf { it.isNotEmpty() }
            ?: e.clienteNome.ifEmpty { "?" }
    }

    /** posicaoNaRotaFixa_ (L7793). */
    fun posicaoNaRotaFixa(e: Entrega, padrao: RotaPadrao): Double? {
        val id = e.clienteId?.takeIf { it.isNotEmpty() } ?: return null
        val pos = padrao.ordem[id] ?: return null
        val zona = padrao.zonas[id] ?: e.zona.ifEmpty { "central" }
        return (ORDEM_DAS_ZONAS[zona] ?: 1) * 1000.0 + pos
    }

    /** ordenarPendentes_ (L7801) + encaixarPorProximidade_ (L7823). */
    fun ordenar(lista: List<Entrega>, clientes: Map<String, Cliente>, padrao: RotaPadrao): List<Entrega> {
        val ordenada = lista.sortedWith { a, b ->
            val ao = a.ordemRota
            val bo = b.ordemRota
            when {
                ao != null && bo != null && ao != bo -> ao.compareTo(bo)
                ao != null && bo == null -> -1
                ao == null && bo != null -> 1
                else -> {
                    val af = posicaoNaRotaFixa(a, padrao)
                    val bf = posicaoNaRotaFixa(b, padrao)
                    when {
                        af != null && bf != null && af != bf -> af.compareTo(bf)
                        af != null && bf == null -> -1
                        af == null && bf != null -> 1
                        else -> instante(a.criadoEm).compareTo(instante(b.criadoEm))
                    }
                }
            }
        }
        return encaixarPorProximidade(ordenada, clientes, padrao)
    }

    private fun encaixarPorProximidade(ordenada: List<Entrega>, clientes: Map<String, Cliente>, padrao: RotaPadrao): List<Entrega> {
        fun geoDe(e: Entrega) = e.clienteId?.let { clientes[it] }?.geoConfiavel
        fun zonaDe(e: Entrega) = e.zona.ifEmpty { e.clienteId?.let { clientes[it] }?.zona.orEmpty() }
        val base = mutableListOf<Entrega>()
        val soltos = mutableListOf<Entrega>()
        ordenada.forEach { e -> if (e.ordemRota != null || posicaoNaRotaFixa(e, padrao) != null) base += e else soltos += e }
        if (soltos.isEmpty() || base.isEmpty()) return ordenada
        val semLugar = mutableListOf<Entrega>()
        soltos.forEach { e ->
            val g = geoDe(e)
            if (g == null) { semLugar += e; return@forEach }
            val z = zonaDe(e)
            var melhor = -1
            var dist = Double.MAX_VALUE
            base.forEachIndexed { i, b ->
                val gb = geoDe(b) ?: return@forEachIndexed
                if (z.isNotEmpty() && zonaDe(b).isNotEmpty() && zonaDe(b) != z) return@forEachIndexed
                val d = distanciaKm(g, gb)
                if (d < dist) { dist = d; melhor = i }
            }
            if (melhor == -1) semLugar += e else base.add(melhor + 1, e)
        }
        return base + semLugar
    }

    /** Junta as entregas já ordenadas em paradas, na ordem da primeira entrega de cada uma. */
    fun paradas(ordenadas: List<Entrega>, clientes: Map<String, Cliente>): List<Parada> {
        val grupos = LinkedHashMap<String, MutableList<Entrega>>()
        ordenadas.forEach { e -> grupos.getOrPut(chaveDaParada(e, clientes)) { mutableListOf() } += e }
        return grupos.map { (chave, lista) ->
            val c = lista.firstNotNullOfOrNull { e -> e.clienteId?.let { clientes[it] } }
            val principal = c?.grupoLocal?.let { clientes[it] } ?: c
            Parada(chave, lista, principal)
        }
    }

    /** Busca por nome/código (clienteNome) e filtro de região, como o rotaBusca e o filtro de zona do site. */
    fun filtrar(paradas: List<Parada>, busca: String, zonas: Set<String>): List<Parada> {
        val q = semAcento(busca.trim())
        return paradas.filter { p ->
            (zonas.isEmpty() || p.zona in zonas || (p.zona.isEmpty() && "" in zonas)) &&
                (q.isEmpty() || p.entregas.any { semAcento(it.clienteNome).contains(q) } ||
                    p.cliente?.let { semAcento(it.nomeFantasia).contains(q) || semAcento(it.endereco).contains(q) } == true)
        }
    }

    fun lembretesDa(p: Parada, todos: List<Lembrete>): List<Lembrete> {
        val ids = (p.entregas.mapNotNull { it.clienteId } + listOfNotNull(p.cliente?.id)).toSet()
        return todos.filter { it.clienteId in ids }
    }

    fun semAcento(t: String): String =
        java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    // ---------- avisos (L7857) ----------

    private val DIAS = listOf("1" to "Seg", "2" to "Ter", "3" to "Qua", "4" to "Qui", "5" to "Sex")

    fun foraDaJanela(c: Cliente, agora: LocalDateTime = LocalDateTime.now()): Boolean {
        val j = c.janela ?: return false
        val hhmm = "%02d:%02d".format(agora.hour, agora.minute)
        return hhmm < j.de || hhmm > j.ate
    }

    fun textoDaJanela(c: Cliente): String = c.janela?.let { "atende ${it.de}–${it.ate}" }.orEmpty()

    /** getDay() do JS: domingo = 0. */
    fun recebeHoje(c: Cliente, agora: LocalDateTime = LocalDateTime.now()): Boolean {
        if (c.diasEntrega.isEmpty()) return true
        val dia = (agora.dayOfWeek.value % 7).toString()
        return dia in c.diasEntrega
    }

    fun textoDiasDeEntrega(c: Cliente): String =
        c.diasEntrega.joinToString(", ") { d -> DIAS.firstOrNull { it.first == d }?.second ?: d }

    fun aviso(e: Entrega, c: Cliente?, agora: LocalDateTime = LocalDateTime.now()): String {
        if (c != null && foraDaJanela(c, agora)) return textoDaJanela(c)
        if (c != null && !recebeHoje(c, agora)) return "Recebe " + textoDiasDeEntrega(c)
        if (e.tentativa > 1) {
            return "${e.tentativa}ª tentativa" + if (e.motivoTentativaAnterior.isNotEmpty()) " — antes: ${e.motivoTentativaAnterior}" else ""
        }
        return ""
    }

    // ---------- distância (L8231) e local da entrega (L8125) ----------

    fun distanciaKm(a: Geo, b: Geo): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) + sin(dLng / 2) * sin(dLng / 2) * cos(lat1) * cos(lat2)
        return 2 * r * asin(sqrt(h))
    }

    data class AvaliacaoDoLocal(val aprender: Boolean, val divergente: Boolean, val distancia: Double?)

    private const val RAIO_CONFIRMACAO_KM = 0.3
    private const val ACCURACY_INUTIL_KM = 1.0

    fun avaliarLocal(cliente: Cliente?, geo: Geo?): AvaliacaoDoLocal {
        val vazio = AvaliacaoDoLocal(false, false, null)
        if (cliente == null || geo == null) return vazio
        val accKm = (geo.accuracy ?: 0.0) / 1000.0
        if (accKm > ACCURACY_INUTIL_KM) return vazio
        val raio = minOf(ACCURACY_INUTIL_KM, maxOf(RAIO_CONFIRMACAO_KM, accKm * 1.5))
        val atual = cliente.geoConfiavel ?: return AvaliacaoDoLocal(true, false, null)
        val d = distanciaKm(atual, geo)
        return if (d <= raio) AvaliacaoDoLocal(true, false, d) else AvaliacaoDoLocal(false, true, d)
    }

    // ---------- datas ----------

    /** criadoEm/confirmadoEm são ISO do toISOString(); texto ruim vai pro fim. */
    fun instante(iso: String?): Long = try {
        if (iso.isNullOrEmpty()) Long.MAX_VALUE else OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    } catch (_: Exception) {
        Long.MAX_VALUE
    }

    fun competenciaAtual(agora: LocalDateTime = LocalDateTime.now()) = "%04d-%02d".format(agora.year, agora.monthValue)

    /** ultimasCompetencias_ (L9103). */
    fun ultimasCompetencias(n: Int, agora: LocalDateTime = LocalDateTime.now()): List<String> =
        (0 until n).map { i -> agora.minusMonths(i.toLong()).let { "%04d-%02d".format(it.year, it.monthValue) } }
}
