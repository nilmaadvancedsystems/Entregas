package br.com.nilma.portador.dados

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * O que fica guardado no aparelho (o localStorage do site): o último nome
 * que entrou, a fila de links de cliente pra atualizar e as gravações que o
 * servidor recusou depois. A senha nunca é guardada.
 */
class MemoriaLocal(contexto: Context) {
    private val prefs = contexto.getSharedPreferences("nilma_portador", Context.MODE_PRIVATE)

    var ultimoNome: String
        get() = prefs.getString(ULTIMO_NOME, "").orEmpty()
        set(v) = prefs.edit().putString(ULTIMO_NOME, v).apply()

    private fun lista(chave: String): List<String> = runCatching {
        val a = JSONArray(prefs.getString(chave, "[]"))
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    private fun gravar(chave: String, l: List<String>) = prefs.edit().putString(chave, JSONArray(l).toString()).apply()

    // ---------- fila do link do cliente ----------

    @Synchronized fun filaDoPortal(): List<String> = lista(FILA_PORTAL)

    @Synchronized fun enfileirarPortal(ids: List<String>) {
        val atual = lista(FILA_PORTAL)
        gravar(FILA_PORTAL, atual + ids.filter { it !in atual })
    }

    @Synchronized fun tirarDoPortal(id: String) = gravar(FILA_PORTAL, lista(FILA_PORTAL) - id)

    // ---------- gravações perdidas ----------

    private val _perdidas = MutableStateFlow(lista(PERDIDAS))
    val perdidas: StateFlow<List<String>> = _perdidas

    @Synchronized fun registrarPerda(texto: String) {
        val l = (lista(PERDIDAS) + texto).takeLast(20)
        gravar(PERDIDAS, l)
        _perdidas.value = l
    }

    @Synchronized fun limparPerdas() {
        gravar(PERDIDAS, emptyList())
        _perdidas.value = emptyList()
    }

    private companion object {
        const val ULTIMO_NOME = "ultimo_nome"
        const val FILA_PORTAL = "fila_portal"
        const val PERDIDAS = "escritas_perdidas"
    }
}
