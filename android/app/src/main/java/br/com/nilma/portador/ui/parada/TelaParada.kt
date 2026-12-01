package br.com.nilma.portador.ui.parada

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.nilma.portador.dados.Repositorio
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Formato
import br.com.nilma.portador.dominio.Links
import br.com.nilma.portador.dominio.Parada
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.dominio.Zonas
import br.com.nilma.portador.ui.comum.Pilula
import br.com.nilma.portador.ui.comum.abrirLink
import br.com.nilma.portador.ui.tema.Nilma

/** Acha a parada pela chave na rota de agora (ela pode ter mudado desde que a tela abriu). */
fun paradaAtual(repo: Repositorio, chave: String): Parada? {
    val d = repo.dados.value
    return Rota.paradas(Rota.ordenar(d.pendentes, d.clientes, d.rotaPadrao), d.clientes).firstOrNull { it.chave == chave }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaParada(repo: Repositorio, chave: String, aoVoltar: () -> Unit, aoAssinar: (Parada) -> Unit) {
    val dados by repo.dados.collectAsState()
    val parada = Rota.paradas(Rota.ordenar(dados.pendentes, dados.clientes, dados.rotaPadrao), dados.clientes)
        .firstOrNull { it.chave == chave }
    val contexto = LocalContext.current
    val s = Nilma.sinais

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(parada?.nome ?: "Parada", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = aoVoltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
            )
        },
        bottomBar = {
            if (parada != null) {
                Button(
                    onClick = { aoAssinar(parada) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
                ) { Text(if (parada.entregas.size > 1) "Assinar as ${parada.entregas.size}" else "Assinar / confirmar entrega") }
            }
        },
    ) { margem ->
        if (parada == null) {
            Column(Modifier.padding(margem).padding(24.dp)) {
                Text("Essa parada não está mais na rota (já foi confirmada ou tirada por alguém).")
                OutlinedButton(onClick = aoVoltar, modifier = Modifier.padding(top = 16.dp)) { Text("Voltar pra rota") }
            }
            return@Scaffold
        }
        val c = parada.cliente
        Column(
            Modifier.padding(margem).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- onde ----
            Secao("Onde") {
                val aviso = Rota.aviso(parada.primeira, c)
                if (aviso.isNotEmpty()) Text(aviso, color = s.aviso, fontWeight = FontWeight.Medium)
                if (c != null) {
                    val endereco = listOf(c.endereco, c.bairro, c.cidade).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(endereco.ifEmpty { "Sem endereço no cadastro." }, style = MaterialTheme.typography.bodyLarge)
                    if (c.pontoReferencia.isNotBlank()) Linha("Referência", c.pontoReferencia)
                    c.janela?.let { Linha("Atende", "${it.de} às ${it.ate}") }
                    if (c.diasEntrega.isNotEmpty()) Linha("Recebe", Rota.textoDiasDeEntrega(c))
                    if (parada.zona.isNotEmpty()) Linha("Região", Zonas.rotulo(parada.zona))
                } else {
                    Text(if (parada.primeira.banco != null) "Parada no banco: ${parada.primeira.banco}" else "Entrega avulsa (sem cadastro).")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Links.ponto(c, parada.primeira)?.let { ponto ->
                        OutlinedButton(onClick = { abrirLink(contexto, Links.trecho(null, listOf(ponto))) }) {
                            Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp)); Text(" Ir")
                        }
                    }
                    c?.telefone?.let(Links::telefone)?.let { tel ->
                        OutlinedButton(onClick = { abrirLink(contexto, tel) }) {
                            Icon(Icons.Filled.Call, null, Modifier.size(18.dp)); Text(" Ligar")
                        }
                    }
                    c?.telefone?.let { Links.whatsapp(it) }?.let { wa ->
                        OutlinedButton(onClick = { abrirLink(contexto, wa) }) {
                            Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp)); Text(" WhatsApp")
                        }
                    }
                }
                c?.contatos?.filter { it.telefone.isNotBlank() }?.forEach { ct ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${ct.nome}${if (ct.papel.isNotBlank()) " (${ct.papel})" else ""}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Links.telefone(ct.telefone)?.let { tel -> IconButton(onClick = { abrirLink(contexto, tel) }) { Icon(Icons.Filled.Call, "Ligar pra ${ct.nome}") } }
                    }
                }
            }

            // ---- lembretes (o sininho) ----
            val lembretes = Rota.lembretesDa(parada, dados.lembretes)
            if (lembretes.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().background(s.avisoSuave, MaterialTheme.shapes.large).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, null, tint = s.aviso, modifier = Modifier.size(18.dp))
                        Text(" Pra falar com o cliente", color = s.aviso, fontWeight = FontWeight.SemiBold)
                    }
                    lembretes.forEach { l ->
                        Text("• ${l.texto}", style = MaterialTheme.typography.bodyMedium)
                        if (l.criadoPorNome.isNotBlank()) Text("  por ${l.criadoPorNome}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // ---- o que entregar ----
            Secao(if (parada.entregas.size > 1) "${parada.entregas.size} entregas" else "O que entregar") {
                parada.entregas.forEach { CartaoDaEntrega(it, mostrarNome = parada.entregas.map { e -> e.clienteNome }.distinct().size > 1) }
            }
        }
    }
}

@Composable
private fun Secao(titulo: String, conteudo: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(titulo.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        conteudo()
    }
}

@Composable
private fun Linha(rotulo: String, valor: String) {
    Row {
        Text("$rotulo: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CartaoDaEntrega(e: Entrega, mostrarNome: Boolean) {
    val s = Nilma.sinais
    Column(
        Modifier.fillMaxWidth().border(1.dp, s.borda, MaterialTheme.shapes.large).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (mostrarNome) Text(e.clienteNome, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (e.competencia.isNotEmpty()) Text("Competência ${Formato.competencia(e.competencia)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.vencimento.isNotEmpty()) Text("· vence ${Formato.diaMes(e.vencimento)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.tentativa > 1) Pilula("${e.tentativa}ª vez", s.perigoSuave, s.perigo)
        }
        if (e.itens.isEmpty()) Text("Sem documento listado", color = MaterialTheme.colorScheme.onSurfaceVariant)
        e.itens.forEach { i ->
            Row {
                Text(i.tipo + (i.funcionario?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""), Modifier.weight(1f))
                i.valor?.let { Text(Formato.dinheiro(it), fontWeight = FontWeight.Medium) }
            }
        }
        if (e.observacao.isNotBlank()) Text(e.observacao, style = MaterialTheme.typography.bodySmall, color = s.aviso)
        if (e.motivoTentativaAnterior.isNotBlank()) Text("Antes: ${e.motivoTentativaAnterior}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
