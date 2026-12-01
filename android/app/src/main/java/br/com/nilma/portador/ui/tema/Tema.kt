package br.com.nilma.portador.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Tokens do nilma-ui.css / DESIGN.md: superfície neutra, a cor da marca em
// menos de 10% da tela, verde/laranja/vermelho com significado fixo.

@Immutable
data class Sinais(
    val sucesso: Color, val sucessoSuave: Color, val sucessoTinta: Color,
    val aviso: Color, val avisoSuave: Color,
    val perigo: Color, val perigoSuave: Color,
    val tintaSuave: Color, val borda: Color, val poco: Color,
)

private val SinaisClaro = Sinais(
    sucesso = Color(0xFF1A7F37), sucessoSuave = Color(0xFFDAFBE1), sucessoTinta = Color(0xFF116329),
    aviso = Color(0xFF9A6700), avisoSuave = Color(0xFFFFF8C5),
    perigo = Color(0xFFBC4C00), perigoSuave = Color(0xFFFFF1E5),
    tintaSuave = Color(0xFF5E5D64), borda = Color(0xFFDADADF), poco = Color(0xFFF7F7F8),
)

private val SinaisEscuro = Sinais(
    sucesso = Color(0xFF3FB950), sucessoSuave = Color(0x263FB950), sucessoTinta = Color(0xFF56D364),
    aviso = Color(0xFFD29922), avisoSuave = Color(0x26D29922),
    perigo = Color(0xFFF0883E), perigoSuave = Color(0x26F0883E),
    tintaSuave = Color(0xFFA1A1AA), borda = Color(0xFF34343A), poco = Color(0xFF17171A),
)

val LocalSinais = staticCompositionLocalOf { SinaisClaro }

private val Claro = lightColorScheme(
    primary = Color(0xFFB0262D), onPrimary = Color.White,
    primaryContainer = Color(0xFFF9E7E7), onPrimaryContainer = Color(0xFFA1232A),
    secondary = Color(0xFF5E5D64), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEEEF0), onSecondaryContainer = Color(0xFF1D1C1F),
    background = Color.White, onBackground = Color(0xFF1D1C1F),
    surface = Color.White, onSurface = Color(0xFF1D1C1F),
    surfaceVariant = Color(0xFFF7F7F8), onSurfaceVariant = Color(0xFF5E5D64),
    surfaceContainer = Color(0xFFF7F7F8), surfaceContainerHigh = Color(0xFFEEEEF0),
    surfaceContainerLow = Color(0xFFFAFAFB), surfaceContainerLowest = Color.White,
    outline = Color(0xFFDADADF), outlineVariant = Color(0xFFDADADF),
    error = Color(0xFFCF222E), onError = Color.White, errorContainer = Color(0xFFFFEBE9),
)

private val Escuro = darkColorScheme(
    primary = Color(0xFFF0626A), onPrimary = Color.White,
    primaryContainer = Color(0x33F0626A), onPrimaryContainer = Color(0xFFFF8A90),
    secondary = Color(0xFFA1A1AA), onSecondary = Color(0xFF0E0E10),
    secondaryContainer = Color(0xFF222226), onSecondaryContainer = Color(0xFFEDEDEF),
    background = Color(0xFF0E0E10), onBackground = Color(0xFFEDEDEF),
    surface = Color(0xFF0E0E10), onSurface = Color(0xFFEDEDEF),
    surfaceVariant = Color(0xFF17171A), onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainer = Color(0xFF17171A), surfaceContainerHigh = Color(0xFF222226),
    surfaceContainerLow = Color(0xFF131315), surfaceContainerLowest = Color(0xFF0E0E10),
    outline = Color(0xFF34343A), outlineVariant = Color(0xFF34343A),
    error = Color(0xFFFF7B72), onError = Color(0xFF0E0E10), errorContainer = Color(0x33FF7B72),
)

/** Cartão para em 10 px; o resto 6–8 px (DESIGN.md, "Forma"). */
private val Formas = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
)

@Composable
fun TemaNilma(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalSinais provides if (escuro) SinaisEscuro else SinaisClaro) {
        MaterialTheme(colorScheme = if (escuro) Escuro else Claro, shapes = Formas, content = conteudo)
    }
}

object Nilma {
    val sinais: Sinais @Composable get() = LocalSinais.current
}
