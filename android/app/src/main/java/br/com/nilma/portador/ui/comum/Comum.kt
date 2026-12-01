package br.com.nilma.portador.ui.comum

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.nilma.portador.ui.tema.Nilma

enum class TipoFaixa { INFO, AVISO, ERRO }

/** Faixa de aviso no topo (sem sinal, demonstração, gravação perdida). */
@Composable
fun Faixa(texto: String, tipo: TipoFaixa = TipoFaixa.INFO, acao: String? = null, aoAgir: (() -> Unit)? = null) {
    val s = Nilma.sinais
    val (fundo, tinta) = when (tipo) {
        TipoFaixa.INFO -> s.poco to MaterialTheme.colorScheme.onSurfaceVariant
        TipoFaixa.AVISO -> s.avisoSuave to s.aviso
        TipoFaixa.ERRO -> s.perigoSuave to s.perigo
    }
    Row(
        Modifier.fillMaxWidth().background(fundo).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (tipo == TipoFaixa.INFO) Icons.Filled.Info else Icons.Filled.Warning, null, tint = tinta, modifier = Modifier.size(18.dp))
        Text(texto, style = MaterialTheme.typography.bodySmall, color = tinta, modifier = Modifier.weight(1f))
        if (acao != null && aoAgir != null) TextButton(onClick = aoAgir) { Text(acao) }
    }
}

/** Etiqueta pequena ("2ª vez", "Central"). */
@Composable
fun Pilula(texto: String, fundo: Color, tinta: Color) {
    Text(
        texto, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = tinta,
        modifier = Modifier.background(fundo, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun PilulaContorno(texto: String) {
    Text(
        texto, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.border(1.dp, Nilma.sinais.borda, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

fun abrirLink(contexto: Context, url: String) {
    try {
        contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(contexto, "Nenhum app abre esse link.", Toast.LENGTH_SHORT).show()
    }
}
