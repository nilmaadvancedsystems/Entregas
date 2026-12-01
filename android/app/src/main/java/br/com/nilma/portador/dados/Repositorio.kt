package br.com.nilma.portador.dados

import br.com.nilma.portador.dominio.Cliente
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Escritorio
import br.com.nilma.portador.dominio.Geo
import br.com.nilma.portador.dominio.Lembrete
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.dominio.RotaPadrao
import br.com.nilma.portador.dominio.Usuario
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** O que a confirmação de uma parada (uma ou várias entregas) grava. */
data class PedidoDeConfirmacao(
    val entregas: List<Entrega>,
    val falha: Boolean,
    val motivoFalha: String,
    val recebedor: String,
    val semAssinatura: Boolean,
    val motivoSemAssinatura: String,
    val geo: Geo?,
    val avaliacao: Rota.AvaliacaoDoLocal,
    /** data:image/png;base64,… */
    val assinatura: String?,
    /** data:image/jpeg;base64,… */
    val foto: String?,
)

sealed interface ResultadoDaEscrita {
    /** O servidor confirmou. */
    data object NoServidor : ResultadoDaEscrita
    /** Sem sinal: ficou na fila do aparelho e sobe sozinho (escritaQueNaoTrava_). */
    data object NoAparelho : ResultadoDaEscrita
    data class Recusada(val mensagem: String) : ResultadoDaEscrita
}

/** Estado dos dados que a tela da Rota acompanha ao vivo. */
data class DadosDaRota(
    val carregando: Boolean = true,
    val pendentes: List<Entrega> = emptyList(),
    val clientes: Map<String, Cliente> = emptyMap(),
    val lembretes: List<Lembrete> = emptyList(),
    val rotaPadrao: RotaPadrao = RotaPadrao(),
    val escritorio: Escritorio = Escritorio(),
    val feitasHojePorMim: Int = 0,
    /** Os dados vieram do cache do aparelho (sem sinal). */
    val semSinal: Boolean = false,
    val erro: String? = null,
)

/**
 * A Rota vista pelo app. Duas implementações: o Firestore de verdade e a
 * demonstração (o ?demo=1 do site), que não grava nada.
 */
interface Repositorio {
    val usuario: Usuario
    val demo: Boolean
    val dados: StateFlow<DadosDaRota>
    /** Gravações que o servidor recusou depois que o app já tinha dito "salvo no aparelho". */
    val perdidas: StateFlow<List<String>>

    suspend fun sugestoesDeRecebedor(clienteId: String): List<String>
    suspend fun confirmar(p: PedidoDeConfirmacao): ResultadoDaEscrita
    suspend fun reagendar(entregas: List<Entrega>, motivo: String): ResultadoDaEscrita
    suspend fun resolverLembrete(l: Lembrete): ResultadoDaEscrita
    suspend fun novoLembrete(clienteId: String, clienteNome: String, texto: String): ResultadoDaEscrita
    /** Grava ordemRota = posição pra rota inteira (salvarOrdemIds_, L7536). */
    suspend fun salvarOrdem(idsNaOrdem: List<String>): ResultadoDaEscrita
    /** explicarRecusaDaConfirmacao_ (L10787): por que o servidor recusou a confirmação. */
    suspend fun explicarRecusa(entregaId: String): String
    fun esquecerPerdidas()
    fun fechar()
}

/** O mesmo formato do toISOString() do JavaScript (com milésimos), pra comparação de texto funcionar. */
object Iso {
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    fun de(i: Instant): String = fmt.format(i)
    fun agora(): String = de(Instant.now())
}
