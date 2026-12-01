package br.com.nilma.portador.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class LoginTest {
    @Test fun nomeViraEmailComoNoSite() {
        assertEquals("joao.silva@nilma.local", Login.emailDoNome("João Silva"))
        assertEquals("maria.da.conceicao@nilma.local", Login.emailDoNome("  Maria da Conceição  "))
        assertEquals("ze@nilma.local", Login.emailDoNome("Zé!"))
    }

    @Test fun emailDigitadoPassaDireto() {
        assertEquals("alguem@exemplo.com", Login.emailParaEntrar(" alguem@exemplo.com "))
    }
}

class RotaTest {
    private fun e(id: String, cliente: String? = id, ordem: Double? = null, criado: String = "2026-12-01T10:00:00.000Z", zona: String = "") =
        Entrega(id, cliente, "Cliente $id", ordemRota = ordem, criadoEm = criado, zona = zona)

    @Test fun ordemArrastadaManda() {
        val lista = listOf(e("a", ordem = 2.0), e("b"), e("c", ordem = 1.0))
        assertEquals(listOf("c", "a", "b"), Rota.ordenar(lista, emptyMap(), RotaPadrao()).map { it.id })
    }

    @Test fun depoisARotaFixaDoEscritorioPorRegiao() {
        val padrao = RotaPadrao(zonas = mapOf("a" to "inferior", "b" to "superior"), ordem = mapOf("a" to 0.0, "b" to 5.0))
        val lista = listOf(e("x", criado = "2026-12-01T08:00:00.000Z"), e("a"), e("b"))
        // superior (b) antes de inferior (a); quem não está em nada vai depois
        assertEquals(listOf("b", "a", "x"), Rota.ordenar(lista, emptyMap(), padrao).map { it.id })
    }

    @Test fun porUltimoQuemEntrouPrimeiro() {
        val lista = listOf(e("b", criado = "2026-12-01T11:00:00.000Z"), e("a", criado = "2026-12-01T09:00:00.000Z"))
        assertEquals(listOf("a", "b"), Rota.ordenar(lista, emptyMap(), RotaPadrao()).map { it.id })
    }

    @Test fun soltoEntraDepoisDaParadaMaisPerto() {
        val clientes = mapOf(
            "a" to Cliente("a", "A", geo = Geo(0.0, 0.0, precisao = "rua")),
            "b" to Cliente("b", "B", geo = Geo(1.0, 1.0, precisao = "rua")),
            "x" to Cliente("x", "X", geo = Geo(1.0, 1.001, precisao = "rua")),
            "y" to Cliente("y", "Y", geo = Geo(0.0, 0.0, precisao = "cidade")),
        )
        val lista = listOf(e("a", ordem = 0.0), e("b", ordem = 1.0), e("x"), e("y"))
        // x está do lado de b; y só tem o centro da cidade e vai pro fim
        assertEquals(listOf("a", "b", "x", "y"), Rota.ordenar(lista, clientes, RotaPadrao()).map { it.id })
    }

    @Test fun empresasAglutinadasSaoUmaParada() {
        val clientes = mapOf(
            "p" to Cliente("p", "Principal"),
            "f" to Cliente("f", "Filial", grupoLocal = "p"),
        )
        val lista = listOf(e("1", "p", 0.0), e("2", "f", 1.0), e("3", null, 2.0))
        val paradas = Rota.paradas(lista, clientes)
        assertEquals(2, paradas.size)
        assertEquals(listOf("1", "2"), paradas[0].entregas.map { it.id })
        assertEquals("p", paradas[0].chave)
        assertEquals("Cliente 3", paradas[1].chave)
    }

    @Test fun avisos() {
        val terca10h = LocalDateTime.of(2026, 12, 1, 10, 0) // 01/12/2026 é terça
        val fechado = Cliente("c", "C", janela = Janela("13:00", "18:00"))
        assertEquals("atende 13:00–18:00", Rota.aviso(e("1"), fechado, terca10h))
        val soSegunda = Cliente("c", "C", diasEntrega = listOf("1", "3"))
        assertEquals("Recebe Seg, Qua", Rota.aviso(e("1"), soSegunda, terca10h))
        assertEquals("", Rota.aviso(e("1"), Cliente("c", "C", diasEntrega = listOf("2")), terca10h))
        val segunda = e("1").copy(tentativa = 2, motivoTentativaAnterior = "Cliente ausente")
        assertEquals("2ª tentativa — antes: Cliente ausente", Rota.aviso(segunda, null, terca10h))
    }

    @Test fun localDaEntrega() {
        val semPonto = Cliente("c", "C")
        assertTrue(Rota.avaliarLocal(semPonto, Geo(0.0, 0.0, 10.0)).aprender)
        val comPonto = Cliente("c", "C", geo = Geo(-15.8084, -42.2331, precisao = "rua"))
        val perto = Rota.avaliarLocal(comPonto, Geo(-15.8086, -42.2332, 15.0))
        assertTrue(perto.aprender); assertFalse(perto.divergente)
        val longe = Rota.avaliarLocal(comPonto, Geo(-15.8300, -42.2331, 15.0)) // ~2,4 km
        assertFalse(longe.aprender); assertTrue(longe.divergente)
        // GPS ruim (2 km de erro) não diz nada
        val ruim = Rota.avaliarLocal(comPonto, Geo(-15.8300, -42.2331, 2000.0))
        assertFalse(ruim.aprender); assertFalse(ruim.divergente); assertNull(ruim.distancia)
    }

    @Test fun distancia() {
        assertEquals(111.19, Rota.distanciaKm(Geo(0.0, 0.0), Geo(1.0, 0.0)), 0.01)
    }
}

class ConfirmacaoTest {
    private val das = Entrega("1", "c", "C", itens = listOf(Item("DAS", 10.0)))
    private val honorario = Entrega("2", "c", "C", itens = listOf(Item("Honorário", 500.0)))
    private val notas = Entrega("3", "c", "C", itens = listOf(Item("Notas", null)))
    private fun p(falha: Boolean = false, motivo: String = "", sem: Boolean = false, pix: Boolean = false, ass: Boolean = false, foto: Boolean = false) =
        Confirmacao.Pedido(falha, motivo, sem, pix, ass, foto)

    @Test fun naoEntregueExigeMotivoEFoto() {
        assertEquals(setOf(Confirmacao.Falta.MOTIVO, Confirmacao.Falta.FOTO), Confirmacao.oQueFalta(listOf(das), p(falha = true)))
        assertTrue(Confirmacao.oQueFalta(listOf(das), p(falha = true, motivo = "Fechado", foto = true)).isEmpty())
    }

    @Test fun normalExigeAssinaturaOuFoto() {
        assertEquals(setOf(Confirmacao.Falta.ASSINATURA_OU_FOTO), Confirmacao.oQueFalta(listOf(das), p()))
        assertTrue(Confirmacao.oQueFalta(listOf(das), p(ass = true)).isEmpty())
        assertTrue(Confirmacao.oQueFalta(listOf(das), p(foto = true)).isEmpty())
    }

    @Test fun semAssinaturaExigeFoto() {
        assertEquals(setOf(Confirmacao.Falta.FOTO), Confirmacao.oQueFalta(listOf(das), p(sem = true)))
    }

    @Test fun honorarioEmDinheiroENotasDispensam() {
        assertTrue(Confirmacao.oQueFalta(listOf(honorario), p()).isEmpty())
        assertTrue(Confirmacao.oQueFalta(listOf(notas), p()).isEmpty())
        assertEquals(setOf(Confirmacao.Falta.FOTO), Confirmacao.oQueFalta(listOf(honorario), p(pix = true)))
        // misturado com outro documento, não dispensa
        assertEquals(setOf(Confirmacao.Falta.ASSINATURA_OU_FOTO), Confirmacao.oQueFalta(listOf(honorario, das), p()))
    }

    @Test fun nenhumaEscolhida() {
        assertEquals(setOf(Confirmacao.Falta.NENHUMA_ENTREGA), Confirmacao.oQueFalta(emptyList(), p(ass = true)))
    }
}

class PixTest {
    @Test fun chaveNormalizada() {
        assertEquals("11222333000181", Pix.normalizarChave("11.222.333/0001-81"))
        assertEquals("+5538999990001", Pix.normalizarChave("(38) 99999-0001"))
        assertEquals("a@b.com", Pix.normalizarChave("A@B.com"))
        assertEquals("12345678901", Pix.normalizarChave("123.456.789-01"))
    }

    @Test fun crcDoBancoCentral() {
        // vetor conhecido do CRC-16/CCITT-FALSE
        assertEquals("29B1", Pix.crc16("123456789"))
    }

    @Test fun codigoValido() {
        val c = Pix.copiaECola("11222333000181", "Escritório Exemplo", "Cidade", 150.0)
        assertTrue(c.startsWith("000201"))
        assertTrue("5406150.00" in c)
        assertTrue("5918ESCRITORIO EXEMPLO" in c)
        assertEquals(Pix.crc16(c.dropLast(4)), c.takeLast(4))
        assertEquals("", Pix.copiaECola("", "x", "y"))
    }
}

class LinksTest {
    @Test fun trechosDeDezParadas() {
        val pontos = (1..23).map { "p$it" }
        val t = Links.trechos(null, pontos)
        assertEquals(3, t.size)
        assertTrue("destination=p10" in t[0])
        assertTrue("origin=p10" in t[1] && "destination=p20" in t[1])
        assertTrue("origin=p20" in t[2] && "destination=p23" in t[2])
        assertFalse("origin" in t[0])
    }

    @Test fun whatsappComoNoSite() {
        assertEquals("5538999990001", Links.numeroWhatsapp("(38) 99999-0001"))
        assertEquals("5538999990001", Links.numeroWhatsapp("55 38 99999-0001"))
        assertNull(Links.numeroWhatsapp("9999-0001"))
    }

    @Test fun pontoPrefereGeoConfiavel() {
        val e = Entrega("1", "c", "C")
        assertEquals("-1.5,2.5", Links.ponto(Cliente("c", "C", geo = Geo(-1.5, 2.5, precisao = "rua"), endereco = "Rua A"), e))
        assertEquals("Rua A, Centro", Links.ponto(Cliente("c", "C", geo = Geo(-1.5, 2.5, precisao = "cidade"), endereco = "Rua A", bairro = "Centro"), e))
    }
}

class PortalTest {
    @Test fun projecaoEAtualizacao() {
        val dono = Cliente("p", "PRINCIPAL", portalToken = "tok")
        val filial = Cliente("f", "FILIAL", nomeFantasia = "Filial", grupoLocal = "p")
        val clientes = mapOf("p" to dono, "f" to filial)
        assertEquals(listOf(dono), Portal.donosDoLink("f", clientes))
        val empresas = Portal.empresasDoLink(dono, clientes)
        assertEquals(2, empresas.size)

        val agora = LocalDateTime.of(2026, 12, 1, 10, 0)
        val todas = listOf(
            Entrega("1", "p", "P", competencia = "2026-12", status = "confirmada", confirmadoEm = "2026-12-01T12:00:00.000Z", itens = listOf(Item("Honorário", 500.0))),
            Entrega("2", "f", "F", competencia = "2026-01", status = "confirmada", confirmadoEm = "2026-01-05T12:00:00.000Z"), // velha: fora
            Entrega("3", "f", "F", competencia = "2025-01", status = "pendente", criadoEm = "2026-11-30T12:00:00.000Z"), // pendente: fica
        )
        val u = Portal.atualizacao(dono, empresas, todas, Escritorio(), "2026-12-01T13:00:00.000Z", agora)
        assertEquals("PRINCIPAL e mais 1 empresa", u["clienteNome"])
        @Suppress("UNCHECKED_CAST")
        val lista = (u["entregas"] as Map<String, Any?>)["lista"] as List<Map<String, Any?>>
        assertEquals(listOf("1", "3"), lista.map { it["id"] })
        assertEquals("Filial", lista[1]["empresa"])
        @Suppress("UNCHECKED_CAST")
        val esc = u["escritorio"] as Map<String, Any?>
        assertEquals("2026-12", esc["honorarioMes"])
        assertEquals(true, esc["honorarioEntregue"])
    }
}

/** Códigos gerados pelo pixCopiaECola_ do entregas.html (rodado no Node): o app tem que dar igual. */
class PixIgualAoSiteTest {
    @Test fun mesmoCodigoQueOSite() {
        assertEquals(
            "00020126360014BR.GOV.BCB.PIX0114112223330001815204000053039865406150.005802BR5918ESCRITORIO EXEMPLO6006CIDADE62070503***6304AD3F",
            Pix.copiaECola("11.222.333/0001-81", "Escritório Exemplo", "Cidade", 150.0),
        )
        assertEquals(
            "00020126360014BR.GOV.BCB.PIX0114+55389999900015204000053039865802BR5905NILMA6013GOV VALADARES62070503***6304A7CC",
            Pix.copiaECola("(38) 99999-0001", "Nilma", "Gov. Valadares"),
        )
    }
}
