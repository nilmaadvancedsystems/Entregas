package br.com.nilma.portador.dominio

import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale

/** Login por nome: emailFromNome (entregas.html L1442) e resolveLoginEmail (L1450). */
object Login {
    fun emailDoNome(nome: String): String {
        val semAcento = Normalizer.normalize(nome.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        val base = semAcento.replace(Regex("[^a-z0-9]+"), ".").trim('.')
        return "$base@nilma.local"
    }

    fun emailParaEntrar(digitado: String): String =
        if ('@' in digitado) digitado.trim() else emailDoNome(digitado)
}

/**
 * O que a confirmação exige (openConfirmPendingModal_, L10681-10706):
 * - não entregue: motivo e foto;
 * - entregue sem assinatura: foto (motivo opcional);
 * - só honorário pago por Pix: foto (o comprovante);
 * - só honorário em dinheiro, ou só notas: nada;
 * - o resto: assinatura OU foto.
 */
object Confirmacao {
    val MOTIVOS_DE_FALHA = listOf(
        "Estabelecimento fechado", "Cliente ausente", "Ninguém atendeu", "Recusou receber",
        "Endereço errado", "Mudou de endereço", "Pediu pra voltar outro dia",
    )

    fun soDoTipo(entregas: List<Entrega>, rotulo: String): Boolean {
        val rotulos = entregas.flatMap { it.rotulos }
        return rotulos.isNotEmpty() && rotulos.all { it == rotulo }
    }

    data class Pedido(
        val falha: Boolean,
        val motivoFalha: String,
        val semAssinatura: Boolean,
        val pagouPorPix: Boolean,
        val temAssinatura: Boolean,
        val temFoto: Boolean,
    )

    enum class Falta { MOTIVO, FOTO, ASSINATURA_OU_FOTO, NENHUMA_ENTREGA }

    fun oQueFalta(entregas: List<Entrega>, p: Pedido): Set<Falta> {
        if (entregas.isEmpty()) return setOf(Falta.NENHUMA_ENTREGA)
        val soHonorario = soDoTipo(entregas, "Honorário")
        val soNotas = soDoTipo(entregas, "Notas")
        val comPix = soHonorario && p.pagouPorPix
        val dispensa = !p.falha && ((soHonorario && !comPix) || soNotas)
        return buildSet {
            when {
                p.falha -> {
                    if (p.motivoFalha.isBlank()) add(Falta.MOTIVO)
                    if (!p.temFoto) add(Falta.FOTO)
                }
                p.semAssinatura -> if (!p.temFoto) add(Falta.FOTO)
                comPix -> if (!p.temFoto) add(Falta.FOTO)
                !dispensa && !p.temAssinatura && !p.temFoto -> add(Falta.ASSINATURA_OU_FOTO)
            }
        }
    }
}

/** Pix copia-e-cola estático do escritório (pixCopiaECola_, L2578). */
object Pix {
    fun normalizarChave(chave: String): String {
        val t = chave.trim()
        if (t.isEmpty()) return ""
        if ('@' in t) return t.lowercase()
        if (Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE).matches(t)) return t.lowercase()
        val digitos = t.replace(Regex("\\D"), "")
        if (digitos.isEmpty()) return t
        val pareceTelefone = t.startsWith("+") || Regex("\\(\\s*\\d{2}\\s*\\)").containsMatchIn(t)
        if (pareceTelefone) return "+55" + digitos.removePrefix("55")
        if (digitos.length == 11 || digitos.length == 14) return digitos
        return t
    }

    fun crc16(texto: String): String {
        var crc = 0xFFFF
        for (ch in texto) {
            crc = crc xor (ch.code shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x1021) and 0xFFFF else (crc shl 1) and 0xFFFF }
        }
        return "%04X".format(crc)
    }

    private fun limpa(t: String, n: Int): String {
        val s = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .uppercase().replace(Regex("[^A-Z0-9 ]"), "").trim().take(n)
        return s.ifEmpty { "NA" }
    }

    private fun campo(id: String, valor: String) = id + "%02d".format(valor.length) + valor

    fun copiaECola(chave: String, nome: String, cidade: String, valor: Double? = null): String {
        val k = normalizarChave(chave)
        if (k.isEmpty()) return ""
        val conta = campo("00", "BR.GOV.BCB.PIX") + campo("01", k.trim())
        val comValor = if (valor != null && valor > 0 && valor.isFinite()) campo("54", String.format(Locale.US, "%.2f", valor)) else ""
        val payload = campo("00", "01") + campo("26", conta) + campo("52", "0000") + campo("53", "986") +
            comValor + campo("58", "BR") + campo("59", limpa(nome, 25)) + campo("60", limpa(cidade, 15)) +
            campo("62", campo("05", "***")) + "6304"
        return payload + crc16(payload)
    }
}

object Formato {
    private val real = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))

    fun dinheiro(v: Double): String = real.format(v).replace(' ', ' ')

    /** "2026-11" → "11/2026". */
    fun competencia(c: String): String =
        Regex("^(\\d{4})-(\\d{2})$").find(c)?.destructured?.let { (a, m) -> "$m/$a" } ?: c

    /** "2026-12-20" → "20/12". */
    fun diaMes(d: String): String =
        Regex("^\\d{4}-(\\d{2})-(\\d{2})").find(d)?.destructured?.let { (m, dd) -> "$dd/$m" } ?: d

    fun item(i: Item): String = buildString {
        append(i.tipo)
        i.funcionario?.takeIf { it.isNotBlank() }?.let { append(" ($it)") }
        i.valor?.let { append(" · ").append(dinheiro(it)) }
    }

    fun resumo(e: Entrega): String = buildList {
        if (e.competencia.isNotEmpty()) add(competencia(e.competencia))
        if (e.itens.isNotEmpty()) add(e.rotulos.joinToString(", "))
        e.total?.let { add(dinheiro(it)) }
    }.joinToString(" · ")

    fun soDigitos(t: String) = t.replace(Regex("\\D"), "")
}

/** Links de navegação e contato (urlDoTrecho_, L7567; whatsAppUrl_, L1402). */
object Links {
    const val MAX_PARADAS_MAPS = 10

    fun ponto(c: Cliente?, e: Entrega): String? {
        val g = c?.geoConfiavel
        if (g != null) return "${g.lat},${g.lng}"
        val end = listOf(c?.endereco, c?.bairro, c?.cidade).filter { !it.isNullOrBlank() }.joinToString(", ")
        return end.ifEmpty { if (e.banco != null) e.clienteNome else null }
    }

    /** Igual ao encodeURIComponent: espaço vira %20, não "+". */
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun trecho(origem: String?, pontos: List<String>): String {
        val sb = StringBuilder("https://www.google.com/maps/dir/?api=1&travelmode=driving")
        if (origem != null) sb.append("&origin=").append(enc(origem))
        sb.append("&destination=").append(enc(pontos.last()))
        if (pontos.size > 1) sb.append("&waypoints=").append(enc(pontos.dropLast(1).joinToString("|")))
        return sb.toString()
    }

    /** Pedaços de até 10 paradas; cada um começa onde o anterior terminou. */
    fun trechos(origem: String?, pontos: List<String>): List<String> {
        if (pontos.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var inicio = origem
        pontos.chunked(MAX_PARADAS_MAPS).forEach { pedaco ->
            out += trecho(inicio, pedaco)
            inicio = pedaco.last()
        }
        return out
    }

    /** whatsAppNumero_ (L1402): 55 + DDD + número, ou null quando o número não dá pé. */
    fun numeroWhatsapp(telefone: String): String? {
        val d = Formato.soDigitos(telefone)
        if (d.startsWith("55") && (d.length == 12 || d.length == 13)) return d
        if (d.length == 10 || d.length == 11) return "55$d"
        return null
    }

    fun whatsapp(telefone: String, texto: String = ""): String? {
        val num = numeroWhatsapp(telefone) ?: return null
        return "https://wa.me/$num" + if (texto.isNotEmpty()) "?text=" + enc(texto) else ""
    }

    fun telefone(telefone: String): String? = Formato.soDigitos(telefone).takeIf { it.length >= 8 }?.let { "tel:$it" }
}
