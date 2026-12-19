package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CargoPermissao(
    val code: String,
    val label: String,
) {
    DEV("DEV", "DEV"),
    ADMIN("ADMIN", "ADMIN"),
    USUARIO("USUARIO", "USUÁRIO");

    val canManageOtherAccounts: Boolean
        get() = this == DEV || this == ADMIN

    val canEditRoleTags: Boolean
        get() = this == DEV

    companion object {
        fun fromCode(code: String?): CargoPermissao = when (code?.trim()?.uppercase()) {
            "DEV" -> DEV
            "ADMIN" -> ADMIN
            else -> USUARIO
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CategoriaItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    val contaEstoqueCaixas: Boolean = false,
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SetorCadastrado(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nome: String = "",
    val categoriasPermitidas: List<String> = emptyList(),
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
)

object TurnoLogDefaults {
    const val DEV_EMAIL = "henrysilva1707@gmail.com"
    const val ADMIN_EMAIL = DEV_EMAIL
    const val DEFAULT_GITHUB_REPO = "byhenriquesilva/CrusoeFoods"
    const val DEFAULT_NUMERO_PRENSA = "01"

    const val CAT_LATAS_ID = "cat_latas"
    const val CAT_ROTULOS_ID = "cat_rotulos"
    const val CAT_CAIXAS_ID = "cat_caixas"
    const val CAT_INSUMOS_ID = "cat_insumos"
    const val CAT_TAMPAS_ID = "cat_tampas"
    const val CAT_OUTROS_ID = "cat_outros"

    val turnos = listOf("1º Turno", "2º Turno")
    val setoresPadrao = listOf("Despaletização", "Encaixotamento", "Cozinha")

    val categoriasPadrao = listOf(
        CategoriaItem(id = CAT_LATAS_ID, nome = "Latas", contaEstoqueCaixas = false),
        CategoriaItem(id = CAT_ROTULOS_ID, nome = "Rótulos", contaEstoqueCaixas = false),
        CategoriaItem(id = CAT_CAIXAS_ID, nome = "Caixas", contaEstoqueCaixas = true),
        CategoriaItem(id = CAT_INSUMOS_ID, nome = "Insumos", contaEstoqueCaixas = false),
        CategoriaItem(id = CAT_TAMPAS_ID, nome = "Tampas", contaEstoqueCaixas = false),
        CategoriaItem(id = CAT_OUTROS_ID, nome = "Outros", contaEstoqueCaixas = false),
    )

    fun categoriasPermitidasPadraoPorSetor(nomeSetor: String): List<String> =
        when (normalizarTextoBusca(nomeSetor)) {
            "despaletizacao" -> listOf(CAT_LATAS_ID, CAT_TAMPAS_ID)
            "encaixotamento" -> listOf(CAT_CAIXAS_ID, CAT_ROTULOS_ID, CAT_OUTROS_ID)
            "cozinha" -> listOf(CAT_INSUMOS_ID)
            else -> emptyList()
        }

    fun isDevEmail(email: String?): Boolean =
        email?.trim()?.equals(DEV_EMAIL, ignoreCase = true) == true

    fun isAdminEmail(email: String?): Boolean = isDevEmail(email)
}

object TurnoLogLimits {
    const val MAX_SKU_LENGTH = 64
    const val MAX_DESCRICAO_LENGTH = 160
    const val MAX_LOTE_LENGTH = 64
    const val MAX_PRODUTO_ID_LENGTH = 128
    const val MAX_MATERIA_PRIMA_LENGTH = 64
    const val MAX_NUMERO_PRENSA_LENGTH = 32
    const val MAX_NUMERO_ORDEM_LENGTH = 32
    const val MAX_DATA_FABRICACAO_LENGTH = 32
    const val MAX_HORA_CRIACAO_LENGTH = 32
    const val MAX_PALETE_MP_LENGTH = 64
    const val MAX_SSCC_LENGTH = 64
    const val MAX_CODIGO_BARRAS_LENGTH = 96
    const val MIN_QUANTIDADE = 1L
    const val MAX_QUANTIDADE = 10_000_000L
    const val MIN_PALETES = 0L
    const val MAX_PALETES = 100_000L
    const val MIN_REGISTRO_SETOR_LENGTH = 1
    const val MAX_REGISTRO_SETOR_LENGTH = 80
    const val MIN_SETOR_CADASTRADO_LENGTH = 2
    const val MAX_SETOR_CADASTRADO_LENGTH = 60
    const val MIN_CATEGORIA_NOME_LENGTH = 2
    const val MAX_CATEGORIA_NOME_LENGTH = 48
    const val MAX_CATEGORIAS_PERMITIDAS_POR_SETOR = 30
    const val MIN_RUA_NOME_LENGTH = 1
    const val MAX_RUA_NOME_LENGTH = 60
    const val MAX_OBSERVACAO_LENGTH = 160
    const val MAX_PALETES_POR_LANCAMENTO_CAIXAS = 50
}

fun mesclarCategoriasDisponiveis(
    categoriasFirestore: List<CategoriaItem>,
    seedConcluido: Boolean = false,
): List<CategoriaItem> {
    if (categoriasFirestore.isEmpty()) {
        return TurnoLogDefaults.categoriasPadrao
    }
    if (seedConcluido) {
        return categoriasFirestore.sortedBy { it.nome.trim().lowercase() }
    }
    val byId = LinkedHashMap<String, CategoriaItem>()
    categoriasFirestore.forEach { cat ->
        if (cat.id.isNotBlank()) byId[cat.id] = cat
    }
    val existingNames = byId.values.map { normalizarTextoBusca(it.nome) }.toSet()
    TurnoLogDefaults.categoriasPadrao.forEach { padrao ->
        if (!byId.containsKey(padrao.id) && normalizarTextoBusca(padrao.nome) !in existingNames) {
            byId[padrao.id] = padrao
        }
    }
    return byId.values.sortedBy { it.nome.trim().lowercase() }
}

fun resolverCategoriasPermitidasDoSetor(
    nomeSetor: String,
    setoresCadastrados: List<SetorCadastrado>,
): List<String> {
    val trimmed = nomeSetor.trim()
    if (trimmed.isBlank()) return emptyList()
    val cadastrado = setoresCadastrados.firstOrNull {
        it.nome.trim().equals(trimmed, ignoreCase = true)
    }
    val configured = cadastrado?.categoriasPermitidas
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        ?.distinct()
        .orEmpty()
    if (configured.isNotEmpty()) return configured
    return TurnoLogDefaults.categoriasPermitidasPadraoPorSetor(trimmed)
}

fun resolverCategoriaDoProduto(
    sku: String,
    produtoId: String,
    catalogoProdutos: List<ProdutoCatalogo>,
    categorias: List<CategoriaItem>,
): CategoriaItem? {
    val prod = catalogoProdutos.firstOrNull { p ->
        (produtoId.isNotBlank() && p.id == produtoId) ||
            (sku.isNotBlank() && p.sku.trim().equals(sku.trim(), ignoreCase = true))
    } ?: return null

    val catId = prod.categoriaId.trim()
    val catNome = prod.categoriaNome.trim()
    if (catId.isBlank() && catNome.isBlank()) return null

    if (catId.isNotBlank()) {
        categorias.firstOrNull { it.id == catId }?.let { return it }
        TurnoLogDefaults.categoriasPadrao.firstOrNull { it.id == catId }?.let { return it }
        val resolvedName = catNome.ifBlank { catId }
        val isCaixaFallback = catId == TurnoLogDefaults.CAT_CAIXAS_ID ||
            normalizarTextoBusca(resolvedName) == "caixas"
        return CategoriaItem(
            id = catId,
            nome = resolvedName,
            contaEstoqueCaixas = isCaixaFallback,
        )
    }

    val normNome = normalizarTextoBusca(catNome)
    categorias.firstOrNull { normalizarTextoBusca(it.nome) == normNome }?.let { return it }
    TurnoLogDefaults.categoriasPadrao.firstOrNull { normalizarTextoBusca(it.nome) == normNome }?.let { return it }
    return CategoriaItem(
        id = "",
        nome = catNome,
        contaEstoqueCaixas = normNome == "caixas",
    )
}

fun isItemCategoriaCaixa(
    sku: String,
    produtoId: String,
    catalogoProdutos: List<ProdutoCatalogo>,
    categorias: List<CategoriaItem>,
    estoqueCaixasPorSku: Map<String, Long> = emptyMap(),
): Boolean {
    val cat = resolverCategoriaDoProduto(
        sku = sku,
        produtoId = produtoId,
        catalogoProdutos = catalogoProdutos,
        categorias = categorias,
    )
    if (cat != null) {
        return cat.contaEstoqueCaixas
    }
    val skuKey = sku.trim().uppercase()
    if (skuKey.isNotBlank() && (estoqueCaixasPorSku[skuKey] ?: 0L) > 0L) {
        return true
    }
    return false
}

fun formatarNomesCategoriasPermitidas(
    categoriasIds: List<String>,
    categorias: List<CategoriaItem>,
): String {
    if (categoriasIds.isEmpty()) return "Todas"
    val allCats = mesclarCategoriasDisponiveis(categorias)
    val names = categoriasIds.mapNotNull { cid ->
        allCats.firstOrNull { it.id == cid }?.nome?.takeIf { it.isNotBlank() }
    }.distinct()
    return if (names.isEmpty()) "Configuradas (${categoriasIds.size})" else names.joinToString(", ")
}

fun validarProdutoNoSetor(
    setor: String,
    sku: String,
    produtoId: String,
    setoresCadastrados: List<SetorCadastrado>,
    catalogoProdutos: List<ProdutoCatalogo>,
    categorias: List<CategoriaItem>,
    estoqueCaixasPorSku: Map<String, Long> = emptyMap(),
): String? {
    val trimmedSetor = setor.trim()
    if (trimmedSetor.isBlank()) return null
    val permitidas = resolverCategoriasPermitidasDoSetor(trimmedSetor, setoresCadastrados)
    if (permitidas.isEmpty()) return null

    val allCats = mesclarCategoriasDisponiveis(categorias)
    val cat = resolverCategoriaDoProduto(
        sku = sku,
        produtoId = produtoId,
        catalogoProdutos = catalogoProdutos,
        categorias = allCats,
    )
    val effectiveCat = cat ?: run {
        val skuKey = sku.trim().uppercase()
        if (skuKey.isNotBlank() && (estoqueCaixasPorSku[skuKey] ?: 0L) > 0L) {
            allCats.firstOrNull { it.id == TurnoLogDefaults.CAT_CAIXAS_ID || it.contaEstoqueCaixas }
        } else {
            null
        }
    }

    if (effectiveCat != null && effectiveCat.id.isNotBlank() && effectiveCat.id !in permitidas) {
        val allowedLabel = formatarNomesCategoriasPermitidas(permitidas, allCats)
        return "O setor \"$trimmedSetor\" aceita apenas: $allowedLabel. O item pertence à categoria \"${effectiveCat.nome}\"."
    }
    if (effectiveCat != null && effectiveCat.id.isBlank()) {
        val allowedNormalizedNames = permitidas.mapNotNull { cid ->
            allCats.firstOrNull { it.id == cid }?.nome?.let(::normalizarTextoBusca)
        }.toSet()
        if (allowedNormalizedNames.isNotEmpty() &&
            normalizarTextoBusca(effectiveCat.nome) !in allowedNormalizedNames
        ) {
            val allowedLabel = formatarNomesCategoriasPermitidas(permitidas, allCats)
            return "O setor \"$trimmedSetor\" aceita apenas: $allowedLabel. O item pertence à categoria \"${effectiveCat.nome}\"."
        }
    }
    return null
}
