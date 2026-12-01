package br.com.nilma.portador.dados

import android.content.Context
import br.com.nilma.portador.dominio.Cliente
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Lembrete
import br.com.nilma.portador.dominio.Portal
import br.com.nilma.portador.dominio.Usuario
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/**
 * A Rota no Firestore do Entregas (projeto entregas-2e5e2), com as mesmas
 * consultas e gravações do entregas.html. Tudo que grava vai em lote
 * (batch): lote entra na fila do aparelho sem sinal e sobe inteiro depois.
 */
class RepositorioFirestore(
    contexto: Context,
    override val usuario: Usuario,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : Repositorio {

    override val demo = false
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val registros = mutableListOf<ListenerRegistration>()
    private val memoria = MemoriaLocal(contexto)

    private val _dados = MutableStateFlow(DadosDaRota())
    override val dados: StateFlow<DadosDaRota> = _dados
    override val perdidas: StateFlow<List<String>> = memoria.perdidas

    init {
        ouvirPendentes()
        ouvirClientes()
        ouvirLembretes()
        ouvirFeitasHoje()
        escopo.launch { lerConfig() }
        escopo.launch { delay(4000); processarFilaDoPortal() }
    }

    // ---------- leituras ----------

    private fun erro(e: Exception) {
        _dados.update { it.copy(erro = mensagemDeErro(e)) }
    }

    /** A rota inteira: tudo que está pendente, de qualquer dia (L5293). */
    private fun ouvirPendentes() {
        registros += db.collection("entregas").whereEqualTo("status", "pendente").limit(500)
            .addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
                if (e != null) { erro(e); return@addSnapshotListener }
                if (s == null) return@addSnapshotListener
                val lista = s.documents.map { entregaDe(it.id, it.data.orEmpty()) }
                _dados.update {
                    it.copy(pendentes = lista, semSinal = s.metadata.isFromCache, carregando = false, erro = null)
                }
            }
    }

    /** clientes com entrega == true; se não vier nenhum, todos por nome (L13066). */
    private fun ouvirClientes() {
        var reserva: ListenerRegistration? = null
        registros += db.collection("clientes").whereEqualTo("entrega", true).limit(1000)
            .addSnapshotListener { s, e ->
                if (e != null) { erro(e); return@addSnapshotListener }
                if (s == null) return@addSnapshotListener
                if (s.isEmpty && !s.metadata.isFromCache) {
                    if (reserva == null) {
                        reserva = db.collection("clientes").orderBy("nome").limit(1000)
                            .addSnapshotListener { s2, e2 ->
                                if (e2 != null) { erro(e2); return@addSnapshotListener }
                                if (s2 != null) publicarClientes(s2.documents.associate { it.id to clienteDe(it.id, it.data.orEmpty()) })
                            }
                        registros += reserva!!
                    }
                    return@addSnapshotListener
                }
                if (!s.isEmpty) publicarClientes(s.documents.associate { it.id to clienteDe(it.id, it.data.orEmpty()) })
            }
    }

    private fun publicarClientes(m: Map<String, Cliente>) {
        _dados.update { it.copy(clientes = m) }
    }

    private fun ouvirLembretes() {
        registros += db.collection("lembretesCliente").whereEqualTo("ativo", true).limit(500)
            .addSnapshotListener { s, e ->
                if (e != null) return@addSnapshotListener // sem lembrete não impede a rota
                if (s != null) _dados.update { d -> d.copy(lembretes = s.documents.map { lembreteDe(it.id, it.data.orEmpty()) }) }
            }
    }

    private fun ouvirFeitasHoje() {
        val meiaNoite = Iso.de(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant())
        registros += db.collection("entregas").whereGreaterThanOrEqualTo("confirmadoEm", meiaNoite)
            .addSnapshotListener { s, e ->
                if (e != null || s == null) return@addSnapshotListener
                val minhas = s.documents.count { it.getString("entregadoPor") == usuario.email && it.getString("status") == "confirmada" }
                _dados.update { it.copy(feitasHojePorMim = minhas) }
            }
    }

    private suspend fun lerConfig() {
        runCatching {
            val padrao = db.document("config/rotaPadrao").get().await()
            _dados.update { it.copy(rotaPadrao = rotaPadraoDe(padrao.data)) }
        }
        runCatching {
            val esc = db.document("config/escritorio").get().await()
            _dados.update { it.copy(escritorio = escritorioDe(esc.data)) }
        }
    }

    /** Os 3 nomes que mais assinaram por esse cliente viram botão (L4646). */
    override suspend fun sugestoesDeRecebedor(clienteId: String): List<String> = runCatching {
        db.collection("entregas").whereEqualTo("clienteId", clienteId).limit(40).get().await()
            .documents.mapNotNull { it.getString("recebedor")?.trim()?.takeIf { r -> r.isNotEmpty() } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
    }.getOrDefault(emptyList())

    // ---------- gravações ----------

    /**
     * escritaQueNaoTrava_ (L1551): espera o servidor por 1,5 s; depois disso
     * diz "salvo no aparelho" e segue. Se o servidor recusar mais tarde, a
     * perda fica registrada e aparece na tela.
     */
    private suspend fun aguardar(tarefa: Task<Void>, descricao: String): ResultadoDaEscrita {
        var jaRespondeu = false
        tarefa.addOnFailureListener { e ->
            if (jaRespondeu) memoria.registrarPerda("$descricao: ${mensagemDeErro(e)}")
        }
        val r = withTimeoutOrNull(1500) {
            try {
                tarefa.await(); ResultadoDaEscrita.NoServidor
            } catch (e: Exception) {
                ResultadoDaEscrita.Recusada(mensagemDeErro(e))
            }
        }
        jaRespondeu = true
        return r ?: ResultadoDaEscrita.NoAparelho
    }

    override suspend fun confirmar(p: PedidoDeConfirmacao): ResultadoDaEscrita {
        val agora = Iso.agora()
        val clientes = _dados.value.clientes
        val lote = db.batch()
        p.entregas.forEach { e ->
            val ref = db.collection("entregas").document(e.id)
            lote.update(
                ref, mapOf(
                    "recebedor" to if (p.falha) "" else p.recebedor.trim(),
                    "geo" to p.geo?.let { g -> mapOf("lat" to g.lat, "lng" to g.lng, "accuracy" to g.accuracy) },
                    "temAssinatura" to (!p.falha && !p.semAssinatura && p.assinatura != null),
                    "temFoto" to (p.foto != null),
                    "semComprovante" to false,
                    "semAssinatura" to (!p.falha && p.semAssinatura),
                    "motivoSemAssinatura" to if (!p.falha && p.semAssinatura) p.motivoSemAssinatura.trim() else "",
                    "localDivergente" to (!p.falha && p.avaliacao.divergente),
                    "distanciaDoClienteKm" to p.avaliacao.distancia,
                    "falha" to p.falha,
                    "motivoFalha" to if (p.falha) p.motivoFalha.trim() else "",
                    "entregadoPor" to usuario.email,
                    "entregadoPorNome" to usuario.nome.ifEmpty { usuario.email },
                    "status" to if (p.falha) "falha" else "confirmada",
                    "confirmadoEm" to agora,
                )
            )
            // Só o que existe: gravar null apagaria a imagem da guia que já está lá.
            val comprovante = buildMap {
                if (!p.falha && !p.semAssinatura && p.assinatura != null) put("assinatura", p.assinatura)
                if (p.foto != null) put("foto", p.foto)
            }
            if (comprovante.isNotEmpty()) lote.set(ref.collection("anexos").document("comprovante"), comprovante, SetOptions.merge())
        }

        // A assinatura vai pro link do cliente num documento à parte, fora do lote:
        // se essa gravação for recusada, a confirmação não pode cair junto.
        if (!p.falha && !p.semAssinatura && p.assinatura != null) {
            p.entregas.forEach { e ->
                Portal.donosDoLink(e.clienteId, clientes).forEach { dono ->
                    db.document("portais/${dono.portalToken}/comprovantes/${e.id}")
                        .set(mapOf("assinatura" to p.assinatura, "recebedor" to p.recebedor.trim(), "confirmadoEm" to agora))
                }
            }
        }
        p.entregas.forEach { portalMudou(it.clienteId) }

        val tarefa = lote.commit()
        tarefa.addOnSuccessListener {
            p.entregas.forEach { portalMudou(it.clienteId) }
            if (!p.falha && p.geo != null && p.avaliacao.aprender) {
                // guardarLocalDoCliente_ (L8148): aprende onde o cliente está de verdade
                p.entregas.mapNotNull { it.clienteId }.distinct().forEach { id ->
                    val g = p.geo
                    db.document("clientes/$id").update(
                        "geo", mapOf("lat" to g.lat, "lng" to g.lng, "origem" to "entrega", "precisao" to "rua", "accuracy" to g.accuracy)
                    )
                }
            }
        }
        val nome = p.entregas.firstOrNull()?.clienteNome ?: "uma entrega"
        return aguardar(tarefa, "a confirmação de $nome")
    }

    override suspend fun reagendar(entregas: List<Entrega>, motivo: String): ResultadoDaEscrita {
        val lote = db.batch()
        val criadoEm = Iso.agora()
        entregas.forEach { e ->
            lote.set(
                db.collection("entregas").document(), mapOf(
                    "clienteId" to (e.clienteId ?: ""),
                    "clienteNome" to e.clienteNome,
                    "competencia" to e.competencia,
                    "itens" to e.itens.map { i ->
                        buildMap {
                            put("tipo", i.tipo); put("valor", i.valor)
                            i.funcionario?.let { put("funcionario", it) }
                        }
                    },
                    "zona" to e.zona,
                    "observacao" to e.observacao,
                    "status" to "pendente",
                    "tentativa" to e.tentativa + 1,
                    "motivoTentativaAnterior" to motivo,
                    "entregadoPor" to usuario.email,
                    "entregadoPorNome" to usuario.nome.ifEmpty { usuario.email },
                    "criadoEm" to criadoEm,
                )
            )
        }
        entregas.forEach { portalMudou(it.clienteId) }
        val tarefa = lote.commit()
        tarefa.addOnSuccessListener { entregas.forEach { portalMudou(it.clienteId) } }
        return aguardar(tarefa, "recolocar ${entregas.firstOrNull()?.clienteNome ?: "a entrega"} na rota")
    }

    override suspend fun resolverLembrete(l: Lembrete): ResultadoDaEscrita {
        val lote = db.batch()
        lote.update(
            db.document("lembretesCliente/${l.id}"), mapOf(
                "ativo" to false, "resolvidoEm" to Iso.agora(),
                "resolvidoPor" to usuario.email, "resolvidoPorNome" to usuario.nome,
            )
        )
        return aguardar(lote.commit(), "marcar o lembrete de ${l.clienteNome}")
    }

    override suspend fun novoLembrete(clienteId: String, clienteNome: String, texto: String): ResultadoDaEscrita {
        val lote = db.batch()
        lote.set(
            db.collection("lembretesCliente").document(), mapOf(
                "clienteId" to clienteId, "clienteNome" to clienteNome, "texto" to texto.take(500), "ativo" to true,
                "criadoPor" to usuario.email, "criadoPorNome" to usuario.nome, "criadoEm" to Iso.agora(),
            )
        )
        return aguardar(lote.commit(), "o lembrete de $clienteNome")
    }

    override suspend fun salvarOrdem(idsNaOrdem: List<String>): ResultadoDaEscrita {
        fun lote(ids: List<String>) = db.batch().also { b ->
            ids.forEachIndexed { i, id -> b.update(db.document("entregas/$id"), "ordemRota", i) }
        }
        val r = aguardar(lote(idsNaOrdem).commit(), "a nova ordem da rota")
        if (r is ResultadoDaEscrita.Recusada) {
            // L7550: se o lote todo for recusado, tenta só com as paradas que são minhas
            val minhas = _dados.value.pendentes.filter { it.entregadoPor == usuario.email }.map { it.id }.toSet()
            val soMinhas = idsNaOrdem.filter { it in minhas }
            if (soMinhas.isNotEmpty()) {
                val b = db.batch()
                idsNaOrdem.forEachIndexed { i, id -> if (id in minhas) b.update(db.document("entregas/$id"), "ordemRota", i) }
                return aguardar(b.commit(), "a nova ordem da rota")
            }
        }
        return r
    }

    override suspend fun explicarRecusa(entregaId: String): String = runCatching {
        val doc = db.document("entregas/$entregaId").get(Source.SERVER).await()
        if (!doc.exists()) return@runCatching "Essa parada já foi tirada da rota por outra pessoa."
        val status = doc.getString("status")
        val quem = doc.getString("entregadoPorNome").orEmpty().ifEmpty { doc.getString("entregadoPor").orEmpty() }
        when (status) {
            "confirmada" -> "Essa entrega já foi confirmada" + if (quem.isNotEmpty()) " por $quem." else "."
            "falha" -> "Essa entrega já foi registrada como não realizada" + if (quem.isNotEmpty()) " por $quem." else "."
            else -> "O servidor recusou a confirmação. Confira se a sua conta está ativa."
        }
    }.getOrDefault("Não foi possível confirmar agora.")

    // ---------- link do cliente (portais) ----------

    private var relogioPortal: Job? = null

    /** portalMudou_ (L14772): entra na fila ANTES de tentar; a fila fica no aparelho. */
    private fun portalMudou(clienteId: String?) {
        val donos = Portal.donosDoLink(clienteId, _dados.value.clientes)
        if (donos.isEmpty()) return
        memoria.enfileirarPortal(donos.map { it.id })
        relogioPortal?.cancel()
        relogioPortal = escopo.launch { delay(3000); processarFilaDoPortal() }
    }

    /** Chamado também quando o sinal volta (App). */
    fun processarFilaDoPortal() {
        val fila = memoria.filaDoPortal()
        if (fila.isEmpty()) return
        escopo.launch {
            val clientes = _dados.value.clientes
            if (clientes.isEmpty()) return@launch
            fila.forEach { id ->
                val dono = clientes[id] ?: run { memoria.tirarDoPortal(id); return@forEach }
                val ok = runCatching { atualizarPortal(dono, clientes) }.isSuccess
                if (ok) memoria.tirarDoPortal(id)
            }
        }
    }

    private suspend fun atualizarPortal(dono: Cliente, clientes: Map<String, Cliente>) {
        val token = dono.portalToken ?: return
        val empresas = Portal.empresasDoLink(dono, clientes)
        // Do SERVIDOR, de propósito: metade do cache gravada por cima faria entrega sumir do link.
        val todas = empresas.flatMap { x ->
            db.collection("entregas").whereEqualTo("clienteId", x.id).get(Source.SERVER).await()
                .documents.map { entregaDe(it.id, it.data.orEmpty()) }
        }
        val dados = Portal.atualizacao(dono, empresas, todas, _dados.value.escritorio, Iso.agora())
        db.document("portais/$token").update(dados).await()
    }

    override fun esquecerPerdidas() = memoria.limparPerdas()

    override fun fechar() {
        registros.forEach { it.remove() }
        registros.clear()
        escopo.cancel()
    }

    companion object {
        fun mensagemDeErro(e: Throwable): String = when ((e as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "o servidor recusou (sem permissão)"
            FirebaseFirestoreException.Code.UNAVAILABLE -> "sem conexão com o servidor"
            else -> e.message ?: "erro desconhecido"
        }
    }
}
