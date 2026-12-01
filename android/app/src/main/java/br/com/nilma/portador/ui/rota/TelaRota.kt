package br.com.nilma.portador.ui.rota

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.nilma.portador.dados.Repositorio
import br.com.nilma.portador.dados.ResultadoDaEscrita
import br.com.nilma.portador.dominio.Formato
import br.com.nilma.portador.dominio.Links
import br.com.nilma.portador.dominio.Parada
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.dominio.Zonas
import br.com.nilma.portador.ui.comum.Faixa
import br.com.nilma.portador.ui.comum.Pilula
import br.com.nilma.portador.ui.comum.TipoFaixa
import br.com.nilma.portador.ui.comum.abrirLink
import br.com.nilma.portador.ui.tema.Nilma
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaRota(
    repo: Repositorio,
    aoAbrirParada: (Parada) -> Unit,
    aoAssinar: (Parada) -> Unit,
    aoSair: () -> Unit,
    avisar: (String) -> Unit,
) {
    val dados by repo.dados.collectAsState()
    val perdidas by repo.perdidas.collectAsState()
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()

    var busca by rememberSaveable { mutableStateOf("") }
    var zonas by rememberSaveable { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }
    var trechos by remember { mutableStateOf<List<String>?>(null) }
    // Organizar: a ordem em edição (chaves das paradas); null = fora do modo.
    var organizando by remember { mutableStateOf<List<String>?>(null) }

    val todas = remember(dados.pendentes, dados.clientes, dados.rotaPadrao) {
        Rota.paradas(Rota.ordenar(dados.pendentes, dados.clientes, dados.rotaPadrao), dados.clientes)
    }
    // Enquanto organiza, a rota pode mudar (alguém confirmou ou entrou parada nova):
    // some quem saiu, quem chegou vai pro fim.
    val emOrdem = organizando?.let { ordem ->
        ordem.mapNotNull { k -> todas.firstOrNull { it.chave == k } } + todas.filter { it.chave !in ordem }
    } ?: todas
    val visiveis = if (organizando != null) emOrdem else Rota.filtrar(emOrdem, busca, zonas)
    val totalEntregas = todas.sumOf { it.entregas.size }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (organizando != null) "Organizar a rota" else "Rota", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${todas.size} paradas · $totalEntregas entregas · ${dados.feitasHojePorMim} feitas hoje",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (organizando == null) {
                        IconButton(onClick = {
                            val pontos = visiveis.mapNotNull { Links.ponto(it.cliente, it.primeira) }
                            if (pontos.isEmpty()) avisar("Nenhuma parada com endereço pra abrir no mapa.")
                            else Links.trechos(null, pontos).let { if (it.size == 1) abrirLink(contexto, it[0]) else trechos = it }
                        }) { Icon(Icons.Filled.LocationOn, "Abrir a rota no Google Maps") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Organizar a ordem") },
                                    onClick = { menu = false; organizando = todas.map { it.chave } },
                                    enabled = todas.size > 1,
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text("Sair")
                                            Text(repo.usuario.nome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) },
                                    onClick = { menu = false; aoSair() },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (organizando != null) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = { organizando = null }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    Button(onClick = {
                        val ids = emOrdem.flatMap { p -> p.entregas.map { it.id } }
                        organizando = null
                        escopo.launch {
                            when (val r = repo.salvarOrdem(ids)) {
                                ResultadoDaEscrita.NoServidor -> avisar("Ordem da rota salva.")
                                ResultadoDaEscrita.NoAparelho -> avisar("Ordem salva no aparelho. Sobe sozinha quando voltar o sinal.")
                                is ResultadoDaEscrita.Recusada -> avisar("Não deu pra salvar a ordem: ${r.mensagem}")
                            }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Salvar ordem") }
                }
            }
        },
    ) { margem ->
        Column(Modifier.padding(margem).fillMaxSize()) {
            if (dados.carregando) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (repo.demo) Faixa("Modo demonstração: nada é gravado de verdade.", TipoFaixa.AVISO)
            if (dados.semSinal && !repo.demo) Faixa("Sem sinal. O que você confirmar fica salvo no aparelho e sobe sozinho quando o sinal voltar.")
            dados.erro?.let { Faixa("Não consegui ler a rota: $it", TipoFaixa.ERRO) }
            if (perdidas.isNotEmpty()) {
                Faixa(
                    "O servidor recusou ${perdidas.size} gravação(ões) feitas sem sinal: " + perdidas.joinToString("; "),
                    TipoFaixa.ERRO, "Entendi", repo::esquecerPerdidas,
                )
            }

            if (organizando == null) {
                Filtros(busca, { busca = it }, zonas, { zonas = it })
            } else {
                Text(
                    "Use as setas pra mudar a ordem. A nova ordem vale pra toda a equipe.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (!dados.carregando && visiveis.isEmpty()) {
                Vazio(if (todas.isEmpty()) "Nenhuma entrega na rota." else "Nada encontrado com esse filtro.")
            }

            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(visiveis, key = { _, p -> p.chave }) { i, p ->
                    LinhaDaParada(
                        posicao = i + 1, parada = p,
                        lembretes = Rota.lembretesDa(p, dados.lembretes).size,
                        organizando = organizando != null,
                        aoAbrir = { aoAbrirParada(p) }, aoAssinar = { aoAssinar(p) },
                        aoSubir = { organizando = mover(emOrdem.map { it.chave }, i, i - 1) },
                        aoDescer = { organizando = mover(emOrdem.map { it.chave }, i, i + 1) },
                        primeiro = i == 0, ultimo = i == visiveis.lastIndex,
                    )
                    HorizontalDivider(color = Nilma.sinais.borda)
                }
            }
        }
    }

    trechos?.let { lista ->
        AlertDialog(
            onDismissRequest = { trechos = null },
            title = { Text("Rota em trechos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("O Google Maps aceita ${Links.MAX_PARADAS_MAPS} paradas por vez. Abra um trecho de cada vez:")
                    lista.forEachIndexed { i, url ->
                        val de = i * Links.MAX_PARADAS_MAPS + 1
                        val ate = minOf((i + 1) * Links.MAX_PARADAS_MAPS, visiveis.size)
                        FilledTonalButton(onClick = { abrirLink(contexto, url) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Trecho ${i + 1}: paradas $de a $ate")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { trechos = null }) { Text("Fechar") } },
        )
    }
}

private fun <T> mover(l: List<T>, de: Int, para: Int): List<T> {
    if (para !in l.indices) return l
    return l.toMutableList().also { val x = it.removeAt(de); it.add(para, x) }
}

@Composable
private fun Filtros(busca: String, aoBuscar: (String) -> Unit, zonas: Set<String>, aoZonas: (Set<String>) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = busca, onValueChange = aoBuscar, singleLine = true,
            placeholder = { Text("Buscar cliente") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
            modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(Zonas.todas.size) { i ->
                val z = Zonas.todas[i]
                FilterChip(
                    selected = z in zonas, onClick = { aoZonas(if (z in zonas) zonas - z else zonas + z) },
                    label = { Text(Zonas.rotulo(z)) },
                )
            }
        }
    }
}

@Composable
private fun Vazio(texto: String) {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LinhaDaParada(
    posicao: Int,
    parada: Parada,
    lembretes: Int,
    organizando: Boolean,
    aoAbrir: () -> Unit,
    aoAssinar: () -> Unit,
    aoSubir: () -> Unit,
    aoDescer: () -> Unit,
    primeiro: Boolean,
    ultimo: Boolean,
) {
    val s = Nilma.sinais
    val e = parada.primeira
    val aviso = Rota.aviso(e, parada.cliente)
    val qtd = parada.entregas.size
    val total = parada.entregas.mapNotNull { it.total }.takeIf { it.isNotEmpty() }?.sum()
    val subtitulo = buildList {
        if (e.competencia.isNotEmpty()) add(Formato.competencia(e.competencia))
        add(parada.entregas.flatMap { it.rotulos }.distinct().joinToString(", ").ifEmpty { "sem documento" })
        total?.let { add(Formato.dinheiro(it)) }
        if (parada.zona.isNotEmpty()) add(Zonas.rotulo(parada.zona))
    }.joinToString(" · ")

    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = !organizando, onClick = aoAbrir)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$posicao", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    parada.nome, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (lembretes > 0) {
                    Icon(Icons.Filled.Notifications, "Lembrete pra falar com o cliente", tint = s.aviso, modifier = Modifier.size(16.dp))
                    if (lembretes > 1) Text("$lembretes", style = MaterialTheme.typography.labelSmall, color = s.aviso)
                }
            }
            Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (aviso.isNotEmpty()) Text(aviso, style = MaterialTheme.typography.bodySmall, color = s.aviso, fontWeight = FontWeight.Medium)
            if (e.tentativa > 1) Pilula("${e.tentativa}ª vez", s.perigoSuave, s.perigo)
        }
        Spacer(Modifier.width(8.dp))
        if (organizando) {
            IconButton(onClick = aoSubir, enabled = !primeiro) { Icon(Icons.Filled.KeyboardArrowUp, "Subir") }
            IconButton(onClick = aoDescer, enabled = !ultimo) { Icon(Icons.Filled.KeyboardArrowDown, "Descer") }
        } else {
            FilledTonalButton(onClick = aoAssinar, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text(if (qtd > 1) "Assinar as $qtd" else "Assinar")
            }
        }
    }
}
