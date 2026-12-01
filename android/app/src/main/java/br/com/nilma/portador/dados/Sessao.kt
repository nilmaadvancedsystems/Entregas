package br.com.nilma.portador.dados

import android.content.Context
import br.com.nilma.portador.dominio.Login
import br.com.nilma.portador.dominio.Usuario
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.tasks.await

/**
 * Conecta no mesmo projeto Firebase do Entregas (entregas-2e5e2). A
 * configuração é a pública do site (a mesma que está no entregas.html):
 * quem protege os dados são as regras do Firestore, não a chave.
 */
object Firebase {
    fun iniciar(contexto: Context) {
        if (FirebaseApp.getApps(contexto).isNotEmpty()) return
        val opcoes = FirebaseOptions.Builder()
            .setApiKey("AIzaSyD6xg7XhX8dKTKmaYup4hRX5k9XFHEkb98")
            .setApplicationId("1:1009094556836:web:d3b6a9283e934db064fa31")
            .setProjectId("entregas-2e5e2")
            .setGcmSenderId("1009094556836")
            .setStorageBucket("entregas-2e5e2.firebasestorage.app")
            .build()
        FirebaseApp.initializeApp(contexto, opcoes)
        // Cache no aparelho: a rota abre e confirma sem sinal, e sobe depois.
        FirebaseFirestore.getInstance().firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(100L * 1024 * 1024).build())
            .build()
    }
}

class Sessao(private val contexto: Context) {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    val memoria = MemoriaLocal(contexto)

    sealed interface Resultado {
        data class Ok(val usuario: Usuario) : Resultado
        data class Erro(val mensagem: String) : Resultado
    }

    /** Já tinha entrado antes: a conta fica salva no aparelho (como no site). */
    suspend fun restaurar(): Resultado? {
        val u = auth.currentUser ?: return null
        return carregarUsuario(u.uid, u.email.orEmpty())
    }

    suspend fun entrar(nome: String, senha: String): Resultado {
        if (nome.isBlank() || senha.isEmpty()) return Resultado.Erro("Preencha o nome e a senha.")
        return try {
            val r = auth.signInWithEmailAndPassword(Login.emailParaEntrar(nome), senha).await()
            memoria.ultimoNome = nome.trim()
            val u = r.user ?: return Resultado.Erro("Nome ou senha inválidos.")
            carregarUsuario(u.uid, u.email.orEmpty())
        } catch (_: FirebaseTooManyRequestsException) {
            Resultado.Erro("Muitas tentativas. Espere um pouco e tente de novo.")
        } catch (_: FirebaseNetworkException) {
            Resultado.Erro("Sem internet agora. A entrada precisa de sinal só desta vez.")
        } catch (_: Exception) {
            Resultado.Erro("Nome ou senha inválidos.")
        }
    }

    private suspend fun carregarUsuario(uid: String, email: String): Resultado {
        val doc = try {
            db.document("usuarios/$uid").get().await()
        } catch (e: Exception) {
            return Resultado.Erro("Não consegui ler a sua conta: ${RepositorioFirestore.mensagemDeErro(e)}")
        }
        val usuario = usuarioDe(uid, email, if (doc.exists()) doc.data else null)
        if (!doc.exists()) {
            sair()
            return Resultado.Erro("Essa conta ainda não foi liberada na equipe. Peça pro administrador.")
        }
        if (!usuario.ehMembro) {
            sair()
            return Resultado.Erro("Essa conta está desativada. Fale com o administrador.")
        }
        return Resultado.Ok(usuario)
    }

    fun sair() = auth.signOut()
}
