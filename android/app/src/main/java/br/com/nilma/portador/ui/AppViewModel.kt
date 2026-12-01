package br.com.nilma.portador.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.nilma.portador.dados.Repositorio
import br.com.nilma.portador.dados.RepositorioDemo
import br.com.nilma.portador.dados.RepositorioFirestore
import br.com.nilma.portador.dados.Sessao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Para onde o app está olhando. A pilha é a do botão voltar. */
sealed interface Tela {
    data object Rota : Tela
    data class Parada(val chave: String) : Tela
    data class Confirmar(val chave: String, val ids: List<String>) : Tela
}

sealed interface EstadoDoApp {
    data object Abrindo : EstadoDoApp
    data class Entrada(val ultimoNome: String, val erro: String? = null, val entrando: Boolean = false) : EstadoDoApp
    data class Dentro(val repo: Repositorio, val pilha: List<Tela> = listOf(Tela.Rota)) : EstadoDoApp {
        val atual: Tela get() = pilha.last()
    }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val sessao = Sessao(app)
    private val _estado = MutableStateFlow<EstadoDoApp>(EstadoDoApp.Abrindo)
    val estado: StateFlow<EstadoDoApp> = _estado

    /** Mensagem curta no rodapé (o showToast do site). */
    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso
    fun avisar(texto: String) { _aviso.value = texto }
    fun avisoMostrado() { _aviso.value = null }

    init {
        viewModelScope.launch {
            when (val r = sessao.restaurar()) {
                is Sessao.Resultado.Ok -> _estado.value = EstadoDoApp.Dentro(RepositorioFirestore(app, r.usuario))
                is Sessao.Resultado.Erro -> _estado.value = EstadoDoApp.Entrada(sessao.memoria.ultimoNome, r.mensagem)
                null -> _estado.value = EstadoDoApp.Entrada(sessao.memoria.ultimoNome)
            }
        }
    }

    fun entrar(nome: String, senha: String) {
        val atual = _estado.value as? EstadoDoApp.Entrada ?: return
        _estado.value = atual.copy(entrando = true, erro = null)
        viewModelScope.launch {
            when (val r = sessao.entrar(nome, senha)) {
                is Sessao.Resultado.Ok -> _estado.value = EstadoDoApp.Dentro(RepositorioFirestore(getApplication(), r.usuario))
                is Sessao.Resultado.Erro -> _estado.value = atual.copy(ultimoNome = nome, erro = r.mensagem, entrando = false)
            }
        }
    }

    fun entrarNaDemonstracao() {
        _estado.value = EstadoDoApp.Dentro(RepositorioDemo())
        avisar("Modo demonstração: nada é gravado de verdade.")
    }

    fun sair() {
        val dentro = _estado.value as? EstadoDoApp.Dentro ?: return
        dentro.repo.fechar()
        if (!dentro.repo.demo) sessao.sair()
        _estado.value = EstadoDoApp.Entrada(sessao.memoria.ultimoNome)
    }

    fun abrir(t: Tela) = _estado.update { if (it is EstadoDoApp.Dentro) it.copy(pilha = it.pilha + t) else it }

    /** Volta uma tela. Devolve false quando já está na Rota (aí o Android fecha o app). */
    fun voltar(): Boolean {
        val d = _estado.value as? EstadoDoApp.Dentro ?: return false
        if (d.pilha.size <= 1) return false
        _estado.value = d.copy(pilha = d.pilha.dropLast(1))
        return true
    }

    /** Depois de confirmar: volta direto pra Rota (a parada já saiu dela). */
    fun voltarPraRota() = _estado.update { if (it is EstadoDoApp.Dentro) it.copy(pilha = listOf(Tela.Rota)) else it }

    /** O sinal voltou: sobe o que ficou na fila do link do cliente. */
    fun sinalVoltou() {
        ((_estado.value as? EstadoDoApp.Dentro)?.repo as? RepositorioFirestore)?.processarFilaDoPortal()
    }

    override fun onCleared() {
        (_estado.value as? EstadoDoApp.Dentro)?.repo?.fechar()
    }
}
