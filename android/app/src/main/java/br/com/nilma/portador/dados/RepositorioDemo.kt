package br.com.nilma.portador.dados

import br.com.nilma.portador.dominio.Cliente
import br.com.nilma.portador.dominio.CodigoPagamento
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Escritorio
import br.com.nilma.portador.dominio.Geo
import br.com.nilma.portador.dominio.Item
import br.com.nilma.portador.dominio.Janela
import br.com.nilma.portador.dominio.Lembrete
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.dominio.Usuario
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Modo demonstração (o ?demo=1 do site): dados de exemplo, nada vai pro
 * banco. Serve pra treinar alguém novo e pra testar o app sem conta.
 */
class RepositorioDemo : Repositorio {
    override val demo = true
    override val usuario = Usuario("demo", "demo@nilma.local", "Demonstração", listOf("staff", "office_boy"), true)

    private val comp = Rota.competenciaAtual()

    // Os mesmos clientes fictícios do semearDemonstracao_ do site (L2281).
    private val clientes = listOf(
        Cliente(
            "demo1", "PADARIA PÃO DOURADO LTDA", codigoOrigem = "101", telefone = "38999990001",
            endereco = "Rua das Flores, 120", pontoReferencia = "Ao lado da farmácia", zona = "central",
            geo = Geo(-15.8084, -42.2331, precisao = "rua"), janela = Janela("07:00", "18:00"),
        ),
        Cliente(
            "demo2", "MERCEARIA BOA VISTA ME", codigoOrigem = "102", telefone = "38999990002",
            endereco = "Av. Brasil, 900", zona = "superior", geo = Geo(-15.8020, -42.2280, precisao = "rua"),
            diasEntrega = listOf("2", "4"),
        ),
        Cliente(
            "demo3", "OFICINA IRMÃOS SILVA", codigoOrigem = "103", telefone = "38999990003",
            endereco = "Rua do Comércio, 45", zona = "inferior", geo = Geo(-15.8150, -42.2400, precisao = "rua"),
        ),
    ).associateBy { it.id }

    private var pendentes = listOf(
        Entrega(
            "dem1", "demo1", "101 - PADARIA PÃO DOURADO LTDA", competencia = comp, vencimento = "$comp-20",
            itens = listOf(Item("DAS", 480.90)), zona = "central", ordemRota = 0.0, criadoEm = Iso.agora(),
            codigoPagamento = CodigoPagamento("boleto", "0".repeat(47)),
        ),
        Entrega(
            "dem1b", "demo1", "101 - PADARIA PÃO DOURADO LTDA", competencia = comp,
            itens = listOf(Item("FGTS", 210.00), Item("Guia INSS", 132.50, "Maria")), zona = "central", ordemRota = 1.0, criadoEm = Iso.agora(),
        ),
        Entrega(
            "dem2", "demo2", "102 - MERCEARIA BOA VISTA ME", competencia = comp, vencimento = "$comp-20",
            itens = listOf(Item("Guia INSS", 132.50)), zona = "superior", ordemRota = 2.0, criadoEm = Iso.agora(),
            tentativa = 2, motivoTentativaAnterior = "Estabelecimento fechado",
        ),
        Entrega(
            "dem3", "demo3", "103 - OFICINA IRMÃOS SILVA", competencia = comp,
            itens = listOf(Item("Honorário", 650.00)), zona = "inferior", ordemRota = 3.0, criadoEm = Iso.agora(),
        ),
        Entrega(
            "dem4", null, "Banco: Banco Exemplo", avulso = true, banco = "Banco Exemplo", competencia = comp,
            itens = listOf(Item("DARF", 98.30)), ordemRota = 4.0, criadoEm = Iso.agora(),
            observacao = "Pagar no caixa e trazer o comprovante.",
        ),
    )

    private val lembretes = mutableListOf(
        Lembrete("lem1", "demo1", "101 - PADARIA PÃO DOURADO LTDA", "Pedir o extrato do mês passado.", "Treino", Iso.agora()),
    )

    private val _dados = MutableStateFlow(
        DadosDaRota(
            carregando = false, pendentes = pendentes, clientes = clientes, lembretes = lembretes.toList(),
            escritorio = Escritorio("11222333000181", "Escritorio Exemplo", "Cidade"),
        )
    )
    override val dados: StateFlow<DadosDaRota> = _dados
    override val perdidas: StateFlow<List<String>> = MutableStateFlow(emptyList())

    private fun publicar() = _dados.update { it.copy(pendentes = pendentes, lembretes = lembretes.toList()) }

    override suspend fun sugestoesDeRecebedor(clienteId: String) = if (clienteId == "demo1") listOf("Joana", "Seu Antônio") else emptyList()

    override suspend fun confirmar(p: PedidoDeConfirmacao): ResultadoDaEscrita {
        delay(300)
        val ids = p.entregas.map { it.id }.toSet()
        pendentes = pendentes.filterNot { it.id in ids }
        _dados.update { it.copy(feitasHojePorMim = it.feitasHojePorMim + if (p.falha) 0 else p.entregas.size) }
        publicar()
        return ResultadoDaEscrita.NoServidor
    }

    override suspend fun reagendar(entregas: List<Entrega>, motivo: String): ResultadoDaEscrita {
        pendentes = pendentes + entregas.map {
            it.copy(id = it.id + "-t", tentativa = it.tentativa + 1, motivoTentativaAnterior = motivo, ordemRota = null, criadoEm = Iso.agora())
        }
        publicar()
        return ResultadoDaEscrita.NoServidor
    }

    override suspend fun resolverLembrete(l: Lembrete): ResultadoDaEscrita {
        lembretes.removeAll { it.id == l.id }; publicar(); return ResultadoDaEscrita.NoServidor
    }

    override suspend fun novoLembrete(clienteId: String, clienteNome: String, texto: String): ResultadoDaEscrita {
        lembretes += Lembrete("lem" + System.nanoTime(), clienteId, clienteNome, texto, usuario.nome, Iso.agora())
        publicar(); return ResultadoDaEscrita.NoServidor
    }

    override suspend fun salvarOrdem(idsNaOrdem: List<String>): ResultadoDaEscrita {
        val pos = idsNaOrdem.withIndex().associate { it.value to it.index.toDouble() }
        pendentes = pendentes.map { it.copy(ordemRota = pos[it.id] ?: it.ordemRota) }
        publicar(); return ResultadoDaEscrita.NoServidor
    }

    override suspend fun explicarRecusa(entregaId: String) = "Modo demonstração."
    override fun esquecerPerdidas() {}
    override fun fechar() {}
}
