package br.com.nilma.portador.ui.confirmar

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import br.com.nilma.portador.dados.Imagens
import br.com.nilma.portador.dados.Localizacao
import br.com.nilma.portador.dados.PedidoDeConfirmacao
import br.com.nilma.portador.dados.Repositorio
import br.com.nilma.portador.dados.ResultadoDaEscrita
import br.com.nilma.portador.dominio.Confirmacao
import br.com.nilma.portador.dominio.Confirmacao.Falta
import br.com.nilma.portador.dominio.Entrega
import br.com.nilma.portador.dominio.Formato
import br.com.nilma.portador.dominio.Geo
import br.com.nilma.portador.dominio.Lembrete
import br.com.nilma.portador.dominio.Parada
import br.com.nilma.portador.dominio.Pix
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.ui.tema.Nilma
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import java.io.File

/** O que aparece depois de gravar, antes de voltar pra rota. */
private sealed interface Depois {
    data class Lembretes(val lista: List<Lembrete>, val clienteId: String, val clienteNome: String) : Depois
    data class Reagendar(val entregas: List<Entrega>, val motivo: String) : Depois
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TelaConfirmar(
    repo: Repositorio,
    parada: Parada,
    idsIniciais: List<String>,
    aoVoltar: () -> Unit,
    aoTerminar: () -> Unit,
    avisar: (String) -> Unit,
) {
    val contexto = LocalContext.current
    val densidade = LocalDensity.current
    val escopo = rememberCoroutineScope()
    val s = Nilma.sinais
    val dados = repo.dados.value

    // ---- estado do formulário ----
    val marcadas = remember { mutableStateMapOf<String, Boolean>().apply { parada.entregas.forEach { put(it.id, it.id in idsIniciais) } } }
    val escolhidas = parada.entregas.filter { marcadas[it.id] == true }
    var falha by remember { mutableStateOf(false) }
    var motivoFalha by remember { mutableStateOf("") }
    var recebedor by remember { mutableStateOf("") }
    var semAssinatura by remember { mutableStateOf(false) }
    var motivoSemAssinatura by remember { mutableStateOf("") }
    var pagouPorPix by remember { mutableStateOf(false) }
    var valorPix by remember { mutableStateOf("") }
    var foto by remember { mutableStateOf<String?>(null) }
    var fotoPrevia by remember { mutableStateOf<Bitmap?>(null) }
    var lendoFoto by remember { mutableStateOf(false) }
    var geo by remember { mutableStateOf<Geo?>(null) }
    var buscandoGeo by remember { mutableStateOf(true) }
    var sugestoes by remember { mutableStateOf<List<String>>(emptyList()) }
    var faltas by remember { mutableStateOf<Set<Falta>>(emptySet()) }
    var gravando by remember { mutableStateOf(false) }
    var depois by remember { mutableStateOf<Depois?>(null) }
    val assinatura = remember { EstadoDaAssinatura() }

    val soHonorario = Confirmacao.soDoTipo(escolhidas.ifEmpty { parada.entregas }, "Honorário")
    val clienteId = parada.entregas.firstNotNullOfOrNull { it.clienteId }
    val lembretes = Rota.lembretesDa(parada, dados.lembretes)

    // ---- GPS: pede permissão e lê a posição ao abrir ----
    val pedirLocal = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) escopo.launch { geo = Localizacao.atual(contexto); buscandoGeo = false } else buscandoGeo = false
    }
    LaunchedEffect(Unit) {
        pedirLocal.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        if (clienteId != null) sugestoes = repo.sugestoesDeRecebedor(clienteId)
    }

    // ---- foto: câmera ou galeria ----
    val arquivoDaFoto = remember { File(contexto.cacheDir, "fotos").apply { mkdirs() }.let { File(it, "comprovante.jpg") } }
    var uriDaFoto by remember { mutableStateOf<Uri?>(null) }
    fun usarFoto(uri: Uri) {
        lendoFoto = true
        escopo.launch {
            foto = Imagens.fotoComoDataUrl(contexto, uri)
            fotoPrevia = foto?.let(Imagens::deDataUrl)
            lendoFoto = false
            if (foto == null) avisar("Não consegui ler a foto. Tente de novo.")
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) uriDaFoto?.let(::usarFoto) }
    fun tirarFoto() {
        val u = uriDaFoto ?: FileProvider.getUriForFile(contexto, contexto.packageName + ".arquivos", arquivoDaFoto).also { uriDaFoto = it }
        camera.launch(u)
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) usarFoto(uri) }

    fun confirmar() {
        val pedido = Confirmacao.Pedido(falha, motivoFalha, semAssinatura, pagouPorPix, assinatura.temAssinatura, foto != null)
        faltas = Confirmacao.oQueFalta(escolhidas, pedido)
        if (faltas.isNotEmpty()) return
        gravando = true
        val avaliacao = if (falha) Rota.AvaliacaoDoLocal(false, false, null) else Rota.avaliarLocal(parada.cliente, geo)
        val png = if (!falha && !semAssinatura) assinatura.bitmap(with(densidade) { 2.5.dp.toPx() })?.let(Imagens::assinaturaComoDataUrl) else null
        escopo.launch {
            val r = repo.confirmar(
                PedidoDeConfirmacao(
                    entregas = escolhidas, falha = falha, motivoFalha = motivoFalha, recebedor = recebedor,
                    semAssinatura = semAssinatura, motivoSemAssinatura = motivoSemAssinatura,
                    geo = geo, avaliacao = avaliacao, assinatura = png, foto = foto,
                )
            )
            gravando = false
            val texto = when {
                falha -> "Entrega não realizada registrada."
                semAssinatura -> "Entrega confirmada com foto, sem assinatura."
                escolhidas.size > 1 -> "${escolhidas.size} entregas confirmadas."
                else -> "Entrega confirmada."
            }
            when (r) {
                is ResultadoDaEscrita.Recusada -> {
                    avisar(if ("permiss" in r.mensagem) repo.explicarRecusa(escolhidas.first().id) else "Não foi possível confirmar: ${r.mensagem}")
                    return@launch
                }
                ResultadoDaEscrita.NoAparelho -> avisar("$texto Salvo no aparelho. Sobe sozinho quando voltar o sinal.")
                ResultadoDaEscrita.NoServidor -> avisar(texto)
            }
            if (!falha && avaliacao.divergente && avaliacao.distancia != null) {
                avisar(
                    "Você estava a ${Math.round(avaliacao.distancia * 1000)} m de onde ${parada.nome} está cadastrado. " +
                        "A entrega foi registrada e o local do cliente NÃO foi alterado."
                )
            }
            depois = when {
                falha -> Depois.Reagendar(escolhidas, motivoFalha.trim())
                lembretes.isNotEmpty() && clienteId != null -> Depois.Lembretes(lembretes, clienteId, parada.nome)
                else -> null
            }
            if (depois == null) aoTerminar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (falha) "Não consegui entregar" else "Confirmar entrega", fontWeight = FontWeight.SemiBold)
                        Text(parada.nome, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = aoVoltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
            )
        },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                if (faltas.isNotEmpty()) {
                    Text(textoDasFaltas(faltas), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
                Button(
                    onClick = ::confirmar, enabled = !gravando && !lendoFoto && escolhidas.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = if (falha) ButtonDefaults.buttonColors(containerColor = s.perigo) else ButtonDefaults.buttonColors(),
                ) {
                    if (gravando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text(
                        when {
                            falha -> "Registrar entrega não realizada"
                            escolhidas.size > 1 -> "Confirmar as ${escolhidas.size}"
                            else -> "Confirmar entrega"
                        }
                    )
                }
            }
        },
    ) { margem ->
        Column(
            Modifier.padding(margem).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- quais entregas ----
            if (parada.entregas.size > 1) {
                Column {
                    Text("Entregas desta parada", fontWeight = FontWeight.SemiBold)
                    parada.entregas.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = marcadas[e.id] == true, onCheckedChange = { marcadas[e.id] = it })
                            Column(Modifier.weight(1f)) {
                                if (parada.entregas.map { it.clienteNome }.distinct().size > 1) Text(e.clienteNome, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(Formato.resumo(e), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                val e = parada.primeira
                Column {
                    e.itens.forEach { i -> Text(Formato.item(i), style = MaterialTheme.typography.bodyLarge) }
                    if (e.competencia.isNotEmpty()) Text("Competência ${Formato.competencia(e.competencia)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (lembretes.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().background(s.avisoSuave, MaterialTheme.shapes.large).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, null, tint = s.aviso, modifier = Modifier.size(16.dp))
                        Text(" Pra falar com o cliente", color = s.aviso, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    }
                    lembretes.forEach { Text("• ${it.texto}", style = MaterialTheme.typography.bodyMedium) }
                }
            }

            // ---- não entregue ----
            Interruptor("Cliente ausente / entrega não realizada", falha) { falha = it; faltas = emptySet() }
            if (falha) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Confirmacao.MOTIVOS_DE_FALHA.forEach { m -> AssistChip(onClick = { motivoFalha = m }, label = { Text(m) }) }
                    }
                    OutlinedTextField(
                        value = motivoFalha, onValueChange = { motivoFalha = it }, label = { Text("Motivo (obrigatório)") },
                        isError = Falta.MOTIVO in faltas, modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                // ---- quem recebeu ----
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = recebedor, onValueChange = { recebedor = it }, label = { Text("Quem recebeu (opcional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                    )
                    if (sugestoes.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sugestoes.forEach { n -> AssistChip(onClick = { recebedor = n }, label = { Text(n) }) }
                        }
                    }
                }

                // ---- honorário por Pix ----
                if (soHonorario) {
                    Interruptor("Pagou o honorário por Pix (a foto do comprovante vira obrigatória)", pagouPorPix) { pagouPorPix = it }
                    if (pagouPorPix) BlocoDoPix(dados.escritorio.pixChave, dados.escritorio.pixNome, dados.escritorio.pixCidade, valorPix) { valorPix = it }
                }

                // ---- assinatura ----
                Interruptor("Entreguei, mas o cliente não assinou", semAssinatura) { semAssinatura = it; faltas = emptySet() }
                if (semAssinatura) {
                    OutlinedTextField(
                        value = motivoSemAssinatura, onValueChange = { motivoSemAssinatura = it },
                        label = { Text("Por que não assinou? (opcional)") }, modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Assinatura", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (assinatura.temAssinatura) TextButton(onClick = assinatura::limpar) { Text("Limpar") }
                        }
                        QuadroDeAssinatura(assinatura, Modifier.fillMaxWidth().height(220.dp))
                    }
                }
            }

            // ---- foto ----
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val fotoObrigatoria = falha || semAssinatura || (soHonorario && pagouPorPix)
                Text(
                    if (fotoObrigatoria) "Foto (obrigatória)" else "Foto (opcional se colher assinatura)",
                    fontWeight = FontWeight.SemiBold, color = if (Falta.FOTO in faltas) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                fotoPrevia?.let {
                    Image(
                        it.asImageBitmap(), "Foto do comprovante", contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).background(s.poco, MaterialTheme.shapes.large),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = ::tirarFoto, enabled = !lendoFoto) { Text(if (foto == null) "Tirar foto" else "Tirar outra") }
                    OutlinedButton(onClick = { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !lendoFoto) { Text("Da galeria") }
                    if (foto != null) IconButton(onClick = { foto = null; fotoPrevia = null }) { Icon(Icons.Filled.Clear, "Tirar a foto") }
                }
                if (lendoFoto) Text("Preparando a foto…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // ---- local ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(
                    when {
                        buscandoGeo -> " Pegando a localização…"
                        geo == null -> " Sem localização (a entrega vale do mesmo jeito)"
                        else -> " Localização registrada (±${Math.round(geo!!.accuracy ?: 0.0)} m)"
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    // ---- depois de gravar ----
    when (val d = depois) {
        is Depois.Reagendar -> AlertDialog(
            onDismissRequest = { depois = null; aoTerminar() },
            title = { Text("Tentar de novo?") },
            text = {
                Text(
                    "Volta pra rota com os mesmos documentos e valores, marcada como ${(d.entregas.maxOfOrNull { it.tentativa } ?: 1) + 1}ª tentativa. " +
                        "A entrega de hoje continua registrada como não realizada."
                )
            },
            confirmButton = {
                Button(onClick = {
                    escopo.launch {
                        val r = repo.reagendar(d.entregas, d.motivo)
                        avisar(if (r is ResultadoDaEscrita.Recusada) "Não deu pra recolocar: ${r.mensagem}" else "De volta na rota.")
                        depois = null; aoTerminar()
                    }
                }) { Text("Colocar de volta na rota") }
            },
            dismissButton = { TextButton(onClick = { depois = null; aoTerminar() }) { Text("Agora não") } },
        )
        is Depois.Lembretes -> DialogoDeLembretes(repo, d.lista, d.clienteId, d.clienteNome, avisar) { depois = null; aoTerminar() }
        null -> Unit
    }
}

@Composable
private fun Interruptor(texto: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = ligado, onCheckedChange = aoMudar)
    }
}

private fun textoDasFaltas(f: Set<Falta>): String = buildList {
    if (Falta.NENHUMA_ENTREGA in f) add("Escolha ao menos uma entrega.")
    if (Falta.MOTIVO in f) add("Escreva o motivo.")
    if (Falta.FOTO in f) add("Tire a foto.")
    if (Falta.ASSINATURA_OU_FOTO in f) add("Colha a assinatura ou tire uma foto.")
}.joinToString(" ")

/** QR do Pix do escritório: é na porta que o cliente pergunta "qual a chave?". */
@Composable
private fun BlocoDoPix(chave: String, nome: String, cidade: String, valor: String, aoValor: (String) -> Unit) {
    val numero = valor.replace(".", "").replace(",", ".").toDoubleOrNull()
    val codigo = remember(chave, nome, cidade, numero) { Pix.copiaECola(chave, nome, cidade, numero) }
    val qr = remember(codigo) { if (codigo.isEmpty()) null else qrCode(codigo, 512) }
    Column(
        Modifier.fillMaxWidth().background(Nilma.sinais.poco, MaterialTheme.shapes.large).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (qr == null) {
            Text("O escritório ainda não cadastrou a chave Pix (Ajustes do Entregas).", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            OutlinedTextField(
                value = valor, onValueChange = aoValor, label = { Text("Valor (opcional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            Image(qr.asImageBitmap(), "QR do Pix do escritório", Modifier.size(200.dp))
            Text("Mostre pro cliente ler no app do banco.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun qrCode(texto: String, lado: Int): Bitmap {
    val m = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado, mapOf(EncodeHintType.MARGIN to 1))
    val px = IntArray(lado * lado) { i -> if (m.get(i % lado, i / lado)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888)
}

/** "Não esqueça de falar com o cliente" (L6311): Falei / Deixar pra próxima / lembrete novo. */
@Composable
private fun DialogoDeLembretes(
    repo: Repositorio,
    lista: List<Lembrete>,
    clienteId: String,
    clienteNome: String,
    avisar: (String) -> Unit,
    aoFechar: () -> Unit,
) {
    val escopo = rememberCoroutineScope()
    val feitos = remember { mutableStateMapOf<String, String>() }
    var novo by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Não esqueça de falar com o cliente") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                lista.forEach { l ->
                    Column {
                        Text(l.texto, style = MaterialTheme.typography.bodyLarge)
                        if (l.criadoPorNome.isNotBlank()) Text("por ${l.criadoPorNome}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when (val f = feitos[l.id]) {
                            null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = {
                                    feitos[l.id] = "…"
                                    escopo.launch {
                                        val r = repo.resolverLembrete(l)
                                        if (r is ResultadoDaEscrita.Recusada) { feitos.remove(l.id); avisar("Não foi possível marcar: ${r.mensagem}") }
                                        else feitos[l.id] = "Falei"
                                    }
                                }) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)); Text(" Falei") }
                                OutlinedButton(onClick = { feitos[l.id] = "Fica pra próxima" }) { Text("Deixar pra próxima") }
                            }
                            else -> Text(f, color = Nilma.sinais.sucessoTinta, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(Modifier.padding(top = 8.dp))
                    }
                }
                OutlinedTextField(
                    value = novo, onValueChange = { if (it.length <= 500) novo = it },
                    label = { Text("Novo lembrete pra próxima vez (opcional)") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val t = novo.trim()
                if (t.isEmpty()) { aoFechar(); return@Button }
                escopo.launch {
                    val r = repo.novoLembrete(clienteId, clienteNome, t)
                    avisar(if (r is ResultadoDaEscrita.Recusada) "Não foi possível salvar o lembrete: ${r.mensagem}" else "Lembrete salvo pra próxima entrega.")
                    aoFechar()
                }
            }) { Text("Pronto") }
        },
    )
}
