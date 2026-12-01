package br.com.nilma.portador.dominio

// Os documentos do Firestore do Entregas, do jeito que o entregas.html grava.
// Campo novo ou de formato antigo não derruba a leitura: tudo tem valor padrão.

data class Geo(
    val lat: Double,
    val lng: Double,
    val accuracy: Double? = null,
    /** 'rua', 'cidade'… Ponto com precisão 'cidade' não localiza ninguém. */
    val precisao: String? = null,
)

data class Item(val tipo: String, val valor: Double?, val funcionario: String? = null)

data class CodigoPagamento(val tipo: String, val codigo: String)

data class Entrega(
    val id: String,
    val clienteId: String?,
    val clienteNome: String,
    val avulso: Boolean = false,
    val banco: String? = null,
    val competencia: String = "",
    val vencimento: String = "",
    val itens: List<Item> = emptyList(),
    val zona: String = "",
    val status: String = "pendente",
    val criadoEm: String = "",
    val ordemRota: Double? = null,
    val tentativa: Int = 1,
    val motivoTentativaAnterior: String = "",
    val observacao: String = "",
    val codigoPagamento: CodigoPagamento? = null,
    val temGuia: Boolean = false,
    val canal: String = "",
    val recebidoPeloLink: Boolean = false,
    val recebedor: String = "",
    val temAssinatura: Boolean = false,
    val temFoto: Boolean = false,
    val motivoFalha: String = "",
    val confirmadoEm: String? = null,
    val entregadoPor: String = "",
    val entregadoPorNome: String = "",
) {
    val rotulos: List<String> get() = itens.map { it.tipo }
    val total: Double? get() = itens.mapNotNull { it.valor }.takeIf { it.isNotEmpty() }?.sum()
}

data class Janela(val de: String, val ate: String)

data class Contato(val nome: String, val papel: String, val telefone: String)

data class Cliente(
    val id: String,
    val nome: String,
    val nomeFantasia: String = "",
    val codigoOrigem: String = "",
    val telefone: String = "",
    val endereco: String = "",
    val bairro: String = "",
    val cidade: String = "",
    val pontoReferencia: String = "",
    val zona: String = "",
    val geo: Geo? = null,
    val grupoLocal: String? = null,
    val diasEntrega: List<String> = emptyList(),
    val janela: Janela? = null,
    val portalToken: String? = null,
    val ativo: Boolean = true,
    val contatos: List<Contato> = emptyList(),
) {
    /** Ponto que serve pra rota e pra comparar distância (centro da cidade não serve). */
    val geoConfiavel: Geo? get() = geo?.takeIf { it.precisao != "cidade" }
}

data class Lembrete(
    val id: String,
    val clienteId: String,
    val clienteNome: String,
    val texto: String,
    val criadoPorNome: String,
    val criadoEm: String,
)

data class RotaPadrao(val zonas: Map<String, String> = emptyMap(), val ordem: Map<String, Double> = emptyMap())

data class Escritorio(
    val pixChave: String = "",
    val pixNome: String = "",
    val pixCidade: String = "",
    val honorarioTexto: String = "",
    val whatsapp: String = "",
)

data class Usuario(
    val uid: String,
    val email: String,
    val nome: String,
    val roles: List<String>,
    val ativo: Boolean,
) {
    val ehMembro: Boolean get() = ativo && roles.isNotEmpty()
}

/** Uma parada = um lugar. Empresas aglutinadas (grupoLocal) e entregas repetidas do mesmo cliente contam como uma. */
data class Parada(
    val chave: String,
    val entregas: List<Entrega>,
    val cliente: Cliente?,
) {
    val primeira: Entrega get() = entregas.first()
    val nome: String get() = primeira.clienteNome
    val zona: String get() = primeira.zona.ifEmpty { cliente?.zona.orEmpty() }
}

object Zonas {
    val todas = listOf("superior", "central", "inferior")
    fun rotulo(z: String): String = when (z) {
        // os mesmos nomes do ZONA_LABEL do entregas.html
        "superior" -> "Parte superior"
        "central" -> "Central"
        "inferior" -> "Parte inferior"
        else -> "Sem região"
    }
}
