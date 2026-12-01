package br.com.nilma.portador.ui

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import br.com.nilma.portador.dados.RepositorioDemo
import br.com.nilma.portador.dominio.Rota
import br.com.nilma.portador.ui.confirmar.TelaConfirmar
import br.com.nilma.portador.ui.login.TelaEntrada
import br.com.nilma.portador.ui.parada.TelaParada
import br.com.nilma.portador.ui.rota.TelaRota
import br.com.nilma.portador.ui.tema.TemaNilma
import org.junit.Rule
import org.junit.Test

/**
 * Prints das telas com os dados da demonstração, sem emulador.
 * ./gradlew recordPaparazziDebug → app/src/test/snapshots/images
 */
class TelasTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 0.1)

    private val semCamera = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {}
        }
    }

    private fun tela(escuro: Boolean = false, conteudo: @Composable () -> Unit) = paparazzi.snapshot {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides semCamera) {
            TemaNilma(escuro) { Surface { conteudo() } }
        }
    }

    private val repo = RepositorioDemo()
    private fun paradas() = repo.dados.value.let { d -> Rota.paradas(Rota.ordenar(d.pendentes, d.clientes, d.rotaPadrao), d.clientes) }

    @Test fun entrada() = tela { TelaEntrada(EstadoDoApp.Entrada("João Silva"), { _, _ -> }, {}) }

    @Test fun rota() = tela { TelaRota(repo, {}, {}, {}, {}) }

    @Test fun rotaEscura() = tela(escuro = true) { TelaRota(repo, {}, {}, {}, {}) }

    @Test fun parada() = tela { TelaParada(repo, "demo1", {}, {}) }

    @Test fun confirmarDuas() {
        val p = paradas().first { it.chave == "demo1" }
        tela { TelaConfirmar(repo, p, p.entregas.map { it.id }, {}, {}, {}) }
    }

    @Test fun confirmarHonorario() {
        val p = paradas().first { it.chave == "demo3" }
        tela { TelaConfirmar(repo, p, p.entregas.map { it.id }, {}, {}, {}) }
    }
}
