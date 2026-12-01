package br.com.nilma.portador.dados

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import br.com.nilma.portador.dominio.Geo
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** GPS do jeito do capturarPosicaoAtual_ (L4125): alta precisão 12 s, senão a de rede. */
object Localizacao {
    @SuppressLint("MissingPermission")
    suspend fun atual(contexto: Context): Geo? {
        val cliente = LocationServices.getFusedLocationProviderClient(contexto)
        suspend fun tentar(prioridade: Int, ms: Long): Geo? = withTimeoutOrNull(ms) {
            val cancelar = CancellationTokenSource()
            try {
                cliente.getCurrentLocation(prioridade, cancelar.token).await()
                    ?.let { Geo(it.latitude, it.longitude, it.accuracy.toDouble()) }
            } catch (_: Exception) {
                null
            } finally {
                cancelar.cancel()
            }
        }
        return try {
            tentar(Priority.PRIORITY_HIGH_ACCURACY, 12_000)
                ?: tentar(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 6_000)
                ?: cliente.lastLocation.await()?.let { Geo(it.latitude, it.longitude, it.accuracy.toDouble()) }
        } catch (_: SecurityException) {
            null
        }
    }
}

/** Imagens como data URL, igual ao site (o Firestore guarda; não há Storage). */
object Imagens {
    /** compressImage(file, 900, 0.6) (L3476): lado maior 900 px, JPEG 60%, já desvirada. */
    suspend fun fotoComoDataUrl(contexto: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = contexto.contentResolver
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
            val maior = max(limites.outWidth, limites.outHeight)
            if (maior <= 0) return@runCatching null
            var amostra = 1
            while (maior / (amostra * 2) >= 900) amostra *= 2
            val bruto = cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra })
            } ?: return@runCatching null
            val giro = cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
            val escala = minOf(1f, 900f / max(bruto.width, bruto.height))
            val m = Matrix().apply { postScale(escala, escala); postRotate(giro.toFloat()) }
            val pronto = Bitmap.createBitmap(bruto, 0, 0, bruto.width, bruto.height, m, true)
            "data:image/jpeg;base64," + base64(pronto, Bitmap.CompressFormat.JPEG, 60)
        }.getOrNull()
    }

    fun assinaturaComoDataUrl(b: Bitmap): String {
        // Assinatura grande demais não cabe ao lado da foto no limite de 1 MiB do documento.
        val escala = minOf(1f, 900f / b.width)
        val menor = if (escala < 1f) Bitmap.createScaledBitmap(b, (b.width * escala).roundToInt(), (b.height * escala).roundToInt(), true) else b
        return "data:image/png;base64," + base64(menor, Bitmap.CompressFormat.PNG, 100)
    }

    fun deDataUrl(dataUrl: String): Bitmap? = runCatching {
        val bytes = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

    private fun base64(b: Bitmap, f: Bitmap.CompressFormat, q: Int): String {
        val out = ByteArrayOutputStream()
        b.compress(f, q, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
