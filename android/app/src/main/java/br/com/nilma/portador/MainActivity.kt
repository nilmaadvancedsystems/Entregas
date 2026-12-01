package br.com.nilma.portador

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.nilma.portador.dados.Firebase
import br.com.nilma.portador.ui.AppViewModel
import br.com.nilma.portador.ui.EstadoDoApp
import br.com.nilma.portador.ui.Tela
import br.com.nilma.portador.ui.confirmar.TelaConfirmar
import br.com.nilma.portador.ui.login.TelaEntrada
import br.com.nilma.portador.ui.parada.TelaParada
import br.com.nilma.portador.ui.parada.paradaAtual
import br.com.nilma.portador.ui.rota.TelaRota
import br.com.nilma.portador.ui.tema.TemaNilma

class AppPortador : Application() {
    override fun onCreate() {
        super.onCreate()
        Firebase.iniciar(this)
    }
}

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val rede = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { runOnUiThread { vm.sinalVoltou() } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(rede)
        setContent { TemaNilma { Surface(Modifier.fillMaxSize()) { App(vm) } } }
    }

    override fun onDestroy() {
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(rede) }
        super.onDestroy()
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val estado by vm.estado.collectAsState()
    val aviso by vm.aviso.collectAsState()
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(aviso) {
        aviso?.let { avisos.showSnackbar(it); vm.avisoMostrado() }
    }

    Box(Modifier.fillMaxSize()) {
        when (val e = estado) {
            EstadoDoApp.Abrindo -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is EstadoDoApp.Entrada -> TelaEntrada(e, vm::entrar, vm::entrarNaDemonstracao)
            is EstadoDoApp.Dentro -> {
                BackHandler(enabled = e.pilha.size > 1) { vm.voltar() }
                when (val t = e.atual) {
                    Tela.Rota -> TelaRota(
                        repo = e.repo,
                        aoAbrirParada = { vm.abrir(Tela.Parada(it.chave)) },
                        aoAssinar = { p -> vm.abrir(Tela.Confirmar(p.chave, p.entregas.map { it.id })) },
                        aoSair = vm::sair,
                        avisar = vm::avisar,
                    )
                    is Tela.Parada -> TelaParada(
                        repo = e.repo, chave = t.chave, aoVoltar = { vm.voltar() },
                        aoAssinar = { p -> vm.abrir(Tela.Confirmar(p.chave, p.entregas.map { it.id })) },
                    )
                    is Tela.Confirmar -> {
                        // A parada é lida uma vez ao abrir: a tela de confirmação não muda debaixo do dedo.
                        val parada = remember(t) { paradaAtual(e.repo, t.chave) }
                        if (parada == null) {
                            LaunchedEffect(t) { vm.avisar("Essa parada não está mais na rota."); vm.voltar() }
                        } else {
                            TelaConfirmar(
                                repo = e.repo, parada = parada, idsIniciais = t.ids,
                                aoVoltar = { vm.voltar() }, aoTerminar = vm::voltarPraRota, avisar = vm::avisar,
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
    }
}
