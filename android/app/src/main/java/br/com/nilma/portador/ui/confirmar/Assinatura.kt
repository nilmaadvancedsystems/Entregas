package br.com.nilma.portador.ui.confirmar

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as PathAndroid
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import br.com.nilma.portador.ui.tema.Nilma

/** Os traços da assinatura. Sobrevive a rolar a tela; vira PNG de fundo branco na hora de gravar. */
@Stable
class EstadoDaAssinatura {
    val tracos = mutableStateListOf<List<Offset>>()
    var atual by mutableStateOf<List<Offset>>(emptyList())
    var tamanho by mutableStateOf(IntSize.Zero)
    val temAssinatura: Boolean get() = tracos.any { it.isNotEmpty() }

    fun limpar() { tracos.clear(); atual = emptyList() }

    /** Igual ao canvas.toDataURL do site: fundo branco, traço escuro. */
    fun bitmap(espessuraPx: Float): Bitmap? {
        if (!temAssinatura || tamanho.width <= 0 || tamanho.height <= 0) return null
        val b = Bitmap.createBitmap(tamanho.width, tamanho.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawColor(android.graphics.Color.WHITE)
        val tinta = Paint().apply {
            color = android.graphics.Color.rgb(0x1D, 0x1C, 0x1F); style = Paint.Style.STROKE; strokeWidth = espessuraPx
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; isAntiAlias = true
        }
        tracos.forEach { t ->
            if (t.size == 1) { c.drawPoint(t[0].x, t[0].y, tinta); return@forEach }
            val p = PathAndroid()
            t.forEachIndexed { i, o -> if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            c.drawPath(p, tinta)
        }
        return b
    }
}

@Composable
fun QuadroDeAssinatura(estado: EstadoDaAssinatura, modifier: Modifier = Modifier) {
    val espessura = with(LocalDensity.current) { 2.5.dp.toPx() }
    val s = Nilma.sinais
    Box(
        modifier
            .background(Color.White, MaterialTheme.shapes.large)
            .border(1.dp, s.borda, MaterialTheme.shapes.large)
            .onSizeChanged { estado.tamanho = it },
        contentAlignment = Alignment.Center,
    ) {
        if (!estado.temAssinatura && estado.atual.isEmpty()) {
            Text("Assine aqui com o dedo", color = Color(0xFF8C8C92), style = MaterialTheme.typography.bodyMedium)
        }
        Canvas(
            Modifier.matchParentSize()
                .pointerInput(estado) {
                    detectTapGestures { o -> estado.tracos.add(listOf(o)) }
                }
                .pointerInput(estado) {
                    detectDragGestures(
                        onDragStart = { o -> estado.atual = listOf(o) },
                        onDrag = { ch, _ -> ch.consume(); estado.atual = estado.atual + ch.position },
                        onDragEnd = { estado.tracos.add(estado.atual); estado.atual = emptyList() },
                        onDragCancel = { estado.tracos.add(estado.atual); estado.atual = emptyList() },
                    )
                },
        ) {
            val traco = Stroke(width = espessura, cap = StrokeCap.Round, join = StrokeJoin.Round)
            (estado.tracos + listOf(estado.atual)).forEach { t ->
                if (t.isEmpty()) return@forEach
                if (t.size == 1) { drawCircle(Color(0xFF1D1C1F), espessura / 2, t[0]); return@forEach }
                val p = Path().apply { t.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                drawPath(p, Color(0xFF1D1C1F), style = traco)
            }
        }
    }
}
