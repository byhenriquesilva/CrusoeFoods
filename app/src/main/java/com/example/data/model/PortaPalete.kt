package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class StatusVagaWms(val code: String, val label: String) {
    LIVRE("LIVRE", "Livre"),
    OCUPADA("OCUPADA", "Ocupada"),
    BLOQUEADA("BLOQUEADA", "Bloqueada");

    companion object {
        fun fromCode(code: String?): StatusVagaWms =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: LIVRE
    }
}

enum class EstadoPosicaoWms(val label: String) {
    LIVRE("Livre"),
    PARCIAL("Parcial"),
    OCUPADA("Ocupada"),
    BLOQUEADA("Bloqueada"),
}

enum class FiltroStatusVaga(val label: String) {
    TODOS("Todos"),
    LIVRES("Livres"),
    OCUPADAS("Ocupadas"),
    PARCIAIS("Parciais"),
    BLOQUEADAS("Bloqueadas"),
}

enum class ModoDensidadeWms(val label: String) {
    MINIMAPA("Minimapa"),
    COMPACTO("Compacto"),
    DETALHADO("Detalhado"),
}

enum class ModuloWms(
    val code: String,
    val label: String,
    val docPrefix: String,
) {
    ROTULOS("ROTULOS", "Rótulos", "pp_"),
    INSUMOS("INSUMOS", "Insumos", "ins_pp_");

    companion object {
        fun fromCode(code: String?): ModuloWms =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: ROTULOS
    }
}

enum class TipoMovimentacaoWms(val code: String, val label: String) {
    ENTRADA("ENTRADA", "Entrada"),
    SAIDA("SAIDA", "Saída"),
    TRANSFERENCIA("TRANSFERENCIA", "Transferência"),
    AJUSTE("AJUSTE", "Ajuste de saldo"),
    BLOQUEIO("BLOQUEIO", "Bloqueio"),
    DESBLOQUEIO("DESBLOQUEIO", "Desbloqueio");

    companion object {
        fun fromCode(code: String?): TipoMovimentacaoWms =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: ENTRADA
    }
}

data class PaletaPortaPalete(
    val id: String,
    val nome: String,
    val corMontantesHex: String,
    val corLongarinasHex: String,
)

object PaletasPortaPalete {
    val AZUL_INDUSTRIAL = PaletaPortaPalete(
        id = "azul_industrial",
        nome = "Azul Industrial",
        corMontantesHex = "#1E40AF",
        corLongarinasHex = "#F97316",
    )
    val GRAFITE_AMBAR = PaletaPortaPalete(
        id = "grafite_ambar",
        nome = "Grafite / Âmbar",
        corMontantesHex = "#334155",
        corLongarinasHex = "#F59E0B",
    )
    val ACO_GALVANIZADO = PaletaPortaPalete(
        id = "aco_galvanizado",
        nome = "Aço Galvanizado",
        corMontantesHex = "#64748B",
        corLongarinasHex = "#94A3B8",
    )
    val VERDE_LOGISTICA = PaletaPortaPalete(
        id = "verde_logistica",
        nome = "Verde Logística",
        corMontantesHex = "#15803D",
        corLongarinasHex = "#22C55E",
    )

    val presets: List<PaletaPortaPalete> = listOf(
        AZUL_INDUSTRIAL,
        GRAFITE_AMBAR,
        ACO_GALVANIZADO,
        VERDE_LOGISTICA,
    )
}

/**
 * Generates bijective spreadsheet-style labels with no upper limit:
 * 0 -> A, 1 -> B, ..., 25 -> Z, 26 -> AA, 27 -> AB, etc.
 */
fun formatVagaLabel(indexZeroBased: Int): String {
    var n = indexZeroBased
    if (n < 0) return "A"
    val sb = StringBuilder()
    while (n >= 0) {
        val rem = n % 26
        sb.append(('A'.code + rem).toChar())
        n = (n / 26) - 1
    }
    return sb.reverse().toString()
}

fun formatColunaY(colunaY: Int): String =
    if (colunaY < 100) String.format(Locale.US, "%02d", colunaY) else colunaY.toString()

fun formatEnderecoPosicao(numeroPP: Int, colunaY: Int, nivelZ: Int): String =
    "$numeroPP-${formatColunaY(colunaY)}-$nivelZ"

fun formatEnderecoCompleto(numeroPP: Int, colunaY: Int, nivelZ: Int, vagaCodigo: String): String =
    "${formatEnderecoPosicao(numeroPP, colunaY, nivelZ)}-${vagaCodigo.uppercase(Locale.ROOT)}"

fun buildPortaPaleteDocId(numero: Int, modulo: ModuloWms = ModuloWms.ROTULOS): String =
    "${modulo.docPrefix}${formatColunaY(numero)}"

fun buildVagaDocId(colunaY: Int, nivelZ: Int, vagaCodigo: String): String =
    "pos_${formatColunaY(colunaY)}_${nivelZ}_${vagaCodigo.lowercase(Locale.ROOT)}"

fun normalizeHexColor(raw: String, fallback: String): String {
    val cleaned = raw.trim().uppercase(Locale.ROOT).let {
        if (it.startsWith("#")) it else "#$it"
    }
    return if (cleaned.matches(Regex("^#[0-9A-F]{6}$"))) cleaned else fallback
}

fun parseHexColorToLong(hex: String, fallback: Long = 0xFF1E40AF): Long {
    val clean = hex.trim().removePrefix("#")
    return if (clean.length == 6) {
        runCatching { ("FF$clean").toLong(16) }.getOrDefault(fallback)
    } else {
        fallback
    }
}

fun formatPercentPtBr(percent: Double): String =
    String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", percent.coerceIn(0.0, 100.0))

fun formatQuantidadeWms(quantidade: Double): String {
    return if (quantidade % 1.0 == 0.0) {
        String.format(Locale.forLanguageTag("pt-BR"), "%,.0f", quantidade)
    } else {
        String.format(Locale.forLanguageTag("pt-BR"), "%,.2f", quantidade)
    }
}

@Keep
@IgnoreExtraProperties
data class PortaPaleteEstrutura(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modulo: String = ModuloWms.ROTULOS.code,
    val numero: Int = 1,
    val nome: String = "",
    val quantidadeColunas: Int = 1,
    val quantidadeNiveis: Int = 1,
    val vagasPorPosicao: Int = 2,
    val widthM: Double? = null,
    val heightM: Double? = null,
    val depthM: Double? = null,
    val levelSpacingM: Double? = null,
    val paletaNome: String = PaletasPortaPalete.AZUL_INDUSTRIAL.nome,
    val corMontantesHex: String = PaletasPortaPalete.AZUL_INDUSTRIAL.corMontantesHex,
    val corLongarinasHex: String = PaletasPortaPalete.AZUL_INDUSTRIAL.corLongarinasHex,
    val vagasOcupadasCount: Int = 0,
    val vagasBloqueadasCount: Int = 0,
    val criadoPorNome: String = "",
    val criadoPorEmail: String = "",
    val excluido: Boolean = false,
    val excluidoEm: Timestamp? = null,
    val excluidoPorUid: String = "",
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
) {
    val resolvedModulo: ModuloWms
        get() = ModuloWms.fromCode(modulo)

    val totalPosicoes: Int
        get() = (quantidadeColunas.coerceAtLeast(1)) * (quantidadeNiveis.coerceAtLeast(1))

    val totalVagas: Int
        get() = totalPosicoes * (vagasPorPosicao.coerceAtLeast(1))

    val primeiroEndereco: String
        get() = formatEnderecoCompleto(numero, 1, 1, formatVagaLabel(0))

    val ultimoEndereco: String
        get() = formatEnderecoCompleto(
            numero,
            quantidadeColunas.coerceAtLeast(1),
            quantidadeNiveis.coerceAtLeast(1),
            formatVagaLabel((vagasPorPosicao.coerceAtLeast(1)) - 1),
        )

    val displayCurto: String
        get() = "PP ${formatColunaY(numero)}"

    val displayTitulo: String
        get() = if (nome.isBlank()) displayCurto else "$displayCurto — $nome"

    val percentualOcupacaoEstimado: Double
        get() {
            val total = totalVagas
            if (total <= 0) return 0.0
            return (vagasOcupadasCount.coerceIn(0, total).toDouble() / total.toDouble()) * 100.0
        }
}

@Keep
@IgnoreExtraProperties
data class VagaPortaPalete(
    @DocumentId val id: String = "",
    val userId: String = "",
    val portaPaleteId: String = "",
    val numeroPP: Int = 1,
    val colunaY: Int = 1,
    val nivelZ: Int = 1,
    val vagaCodigo: String = "A",
    val enderecoPosicao: String = "",
    val enderecoCompleto: String = "",
    val status: String = StatusVagaWms.LIVRE.code,
    val produtoNome: String = "",
    val sku: String = "",
    val quantidade: Double = 0.0,
    val unidade: String = "UN",
    val lote: String = "",
    val validade: String = "",
    val dataEntrada: String = "",
    val observacao: String = "",
    val atualizadoPorUid: String = "",
    val atualizadoPorNome: String = "",
    val atualizadoPorEmail: String = "",
    @ServerTimestamp val atualizadoEm: Timestamp? = null,
) {
    val statusEnum: StatusVagaWms
        get() = StatusVagaWms.fromCode(status)

    val resolvedEnderecoPosicao: String
        get() = enderecoPosicao.ifBlank { formatEnderecoPosicao(numeroPP, colunaY, nivelZ) }

    val resolvedEnderecoCompleto: String
        get() = enderecoCompleto.ifBlank { formatEnderecoCompleto(numeroPP, colunaY, nivelZ, vagaCodigo) }

    val isOcupada: Boolean get() = statusEnum == StatusVagaWms.OCUPADA
    val isBloqueada: Boolean get() = statusEnum == StatusVagaWms.BLOQUEADA
    val isLivre: Boolean get() = statusEnum == StatusVagaWms.LIVRE
}

@Keep
@IgnoreExtraProperties
data class MovimentacaoWms(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modulo: String = ModuloWms.ROTULOS.code,
    val usuarioNome: String = "",
    val usuarioEmail: String = "",
    val tipo: String = TipoMovimentacaoWms.ENTRADA.code,
    val portaPaleteOrigemId: String = "",
    val enderecoOrigem: String = "",
    val portaPaleteDestinoId: String = "",
    val enderecoDestino: String = "",
    val sku: String = "",
    val produtoNome: String = "",
    val quantidade: Double = 0.0,
    val unidade: String = "UN",
    val lote: String = "",
    val observacao: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
) {
    val resolvedModulo: ModuloWms
        get() = ModuloWms.fromCode(modulo)

    val tipoEnum: TipoMovimentacaoWms
        get() = TipoMovimentacaoWms.fromCode(tipo)
}

data class ResumoOcupacaoWms(
    val capacidadeTotal: Int = 0,
    val ocupados: Int = 0,
    val disponiveis: Int = 0,
    val bloqueados: Int = 0,
) {
    val percentualOcupacao: Double
        get() = if (capacidadeTotal <= 0) 0.0 else (ocupados.toDouble() / capacidadeTotal.toDouble()) * 100.0
}

data class PosicaoFisicaUi(
    val colunaY: Int,
    val nivelZ: Int,
    val enderecoPosicao: String,
    val vagas: List<VagaPortaPalete>,
    val estado: EstadoPosicaoWms,
)

data class ResultadoBuscaWms(
    val portaPalete: PortaPaleteEstrutura,
    val vaga: VagaPortaPalete,
    val campoMatch: String,
)

data class PortaPaleteFormInput(
    val numero: Int,
    val nome: String,
    val quantidadeColunas: Int,
    val quantidadeNiveis: Int,
    val vagasPorPosicao: Int,
    val widthM: Double? = null,
    val heightM: Double? = null,
    val depthM: Double? = null,
    val levelSpacingM: Double? = null,
    val paletaNome: String = PaletasPortaPalete.AZUL_INDUSTRIAL.nome,
    val corMontantesHex: String = PaletasPortaPalete.AZUL_INDUSTRIAL.corMontantesHex,
    val corLongarinasHex: String = PaletasPortaPalete.AZUL_INDUSTRIAL.corLongarinasHex,
)

fun calcularEstadoPosicao(vagas: List<VagaPortaPalete>): EstadoPosicaoWms {
    if (vagas.isEmpty()) return EstadoPosicaoWms.LIVRE
    var ocupadas = 0
    var livres = 0
    var bloqueadas = 0
    for (v in vagas) {
        when (v.statusEnum) {
            StatusVagaWms.OCUPADA -> ocupadas++
            StatusVagaWms.LIVRE -> livres++
            StatusVagaWms.BLOQUEADA -> bloqueadas++
        }
    }
    return when {
        bloqueadas == vagas.size -> EstadoPosicaoWms.BLOQUEADA
        ocupadas > 0 && livres > 0 -> EstadoPosicaoWms.PARCIAL
        ocupadas > 0 -> EstadoPosicaoWms.OCUPADA
        else -> EstadoPosicaoWms.LIVRE
    }
}

fun calcularResumoOcupacao(
    estrutura: PortaPaleteEstrutura?,
    vagas: List<VagaPortaPalete>,
): ResumoOcupacaoWms {
    if (estrutura == null) return ResumoOcupacaoWms()
    if (vagas.isEmpty()) {
        val total = estrutura.totalVagas
        val occ = estrutura.vagasOcupadasCount.coerceIn(0, total)
        val blq = estrutura.vagasBloqueadasCount.coerceIn(0, (total - occ).coerceAtLeast(0))
        return ResumoOcupacaoWms(
            capacidadeTotal = total,
            ocupados = occ,
            disponiveis = (total - occ - blq).coerceAtLeast(0),
            bloqueados = blq,
        )
    }
    var ocupados = 0
    var bloqueados = 0
    var livres = 0
    for (v in vagas) {
        when (v.statusEnum) {
            StatusVagaWms.OCUPADA -> ocupados++
            StatusVagaWms.BLOQUEADA -> bloqueados++
            StatusVagaWms.LIVRE -> livres++
        }
    }
    return ResumoOcupacaoWms(
        capacidadeTotal = vagas.size.coerceAtLeast(estrutura.totalVagas),
        ocupados = ocupados,
        disponiveis = livres,
        bloqueados = bloqueados,
    )
}

fun posicaoCorrespondeAoFiltro(
    estado: EstadoPosicaoWms,
    vagas: List<VagaPortaPalete>,
    filtro: FiltroStatusVaga,
): Boolean = when (filtro) {
    FiltroStatusVaga.TODOS -> true
    FiltroStatusVaga.LIVRES -> vagas.any { it.isLivre }
    FiltroStatusVaga.OCUPADAS -> estado == EstadoPosicaoWms.OCUPADA || vagas.any { it.isOcupada }
    FiltroStatusVaga.PARCIAIS -> estado == EstadoPosicaoWms.PARCIAL
    FiltroStatusVaga.BLOQUEADAS -> vagas.any { it.isBloqueada }
}

fun vagaCorrespondeAoFiltro(
    vaga: VagaPortaPalete,
    estadoPosicao: EstadoPosicaoWms,
    filtro: FiltroStatusVaga,
): Boolean = when (filtro) {
    FiltroStatusVaga.TODOS -> true
    FiltroStatusVaga.LIVRES -> vaga.isLivre
    FiltroStatusVaga.OCUPADAS -> vaga.isOcupada
    FiltroStatusVaga.PARCIAIS -> estadoPosicao == EstadoPosicaoWms.PARCIAL
    FiltroStatusVaga.BLOQUEADAS -> vaga.isBloqueada
}

/**
 * Checks if shrinking a rack (Y, Z, or vagasPorPosicao) would affect any occupied or blocked slots.
 * Returns the sorted list of blocking addresses so the user sees exactly which slots prevent the change.
 */
fun detectarVagasImpedindoReducao(
    vagasAtuais: List<VagaPortaPalete>,
    novasColunasY: Int,
    novosNiveisZ: Int,
    novasVagasPorPosicao: Int,
): List<VagaPortaPalete> {
    val codigosPermitidos = (0 until novasVagasPorPosicao.coerceAtLeast(1))
        .map { formatVagaLabel(it) }
        .toSet()
    return vagasAtuais
        .filter { vaga ->
            val foraDaGrade = vaga.colunaY > novasColunasY ||
                vaga.nivelZ > novosNiveisZ ||
                vaga.vagaCodigo.uppercase(Locale.ROOT) !in codigosPermitidos
            foraDaGrade && (vaga.isOcupada || vaga.isBloqueada)
        }
        .sortedWith(compareBy({ it.colunaY }, { it.nivelZ }, { it.vagaCodigo }))
}

fun classificarMatchBuscaWms(vaga: VagaPortaPalete, queryRaw: String): String? {
    val q = normalizarTextoBusca(queryRaw)
    if (q.isBlank()) return null
    val qCompact = q.replace("-", "").replace(" ", "")
    val endNorm = normalizarTextoBusca(vaga.resolvedEnderecoCompleto)
    val endCompact = endNorm.replace("-", "").replace(" ", "")
    if (endNorm.contains(q) || (qCompact.isNotBlank() && endCompact.contains(qCompact))) {
        return "Endereço"
    }
    if (vaga.isOcupada) {
        if (vaga.sku.isNotBlank() && normalizarTextoBusca(vaga.sku).contains(q)) {
            return "SKU"
        }
        if (vaga.produtoNome.isNotBlank() && normalizarTextoBusca(vaga.produtoNome).contains(q)) {
            return "Produto"
        }
        if (vaga.lote.isNotBlank() && normalizarTextoBusca(vaga.lote).contains(q)) {
            return "Lote"
        }
    }
    return null
}

/**
 * Restricts which catalog products are allowed inside a WMS module.
 * - [ModuloWms.ROTULOS]: accepts all catalog products.
 * - [ModuloWms.INSUMOS]: strictly accepts only products in categories "Insumos" or "Outros".
 */
fun isProdutoPermitidoNoModuloWms(
    produto: ProdutoCatalogo,
    categorias: List<CategoriaItem>,
    modulo: ModuloWms,
): Boolean {
    if (modulo == ModuloWms.ROTULOS) return true
    val catId = produto.categoriaId.trim()
    val catNome = produto.categoriaNome.trim()
    if (catId.isBlank() && catNome.isBlank()) return false

    if (catId == TurnoLogDefaults.CAT_INSUMOS_ID || catId == TurnoLogDefaults.CAT_OUTROS_ID) {
        return true
    }

    val resolvedNome = when {
        catId.isNotBlank() -> {
            categorias.firstOrNull { it.id == catId }?.nome
                ?: TurnoLogDefaults.categoriasPadrao.firstOrNull { it.id == catId }?.nome
                ?: catNome
        }
        else -> catNome
    }
    val norm = normalizarTextoBusca(resolvedNome)
    return norm.contains("insumo") || norm.contains("outro")
}

fun filtrarProdutosPermitidosWms(
    catalogoProdutos: List<ProdutoCatalogo>,
    categorias: List<CategoriaItem>,
    modulo: ModuloWms,
): List<ProdutoCatalogo> {
    if (modulo == ModuloWms.ROTULOS) return catalogoProdutos
    return catalogoProdutos.filter { isProdutoPermitidoNoModuloWms(it, categorias, modulo) }
}

