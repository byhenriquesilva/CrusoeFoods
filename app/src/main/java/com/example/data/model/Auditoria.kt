package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EntidadeAuditoria(val code: String, val label: String) {
    REGISTRO("REGISTRO", "Registro diário"),
    MOVIMENTACAO("MOVIMENTACAO", "Lançamento"),
    RUA("RUA", "Rua de estoque"),
    CAIXA("CAIXA", "Palete / Caixa"),
    PORTA_PALETE("PORTA_PALETE", "Porta-palete"),
    VAGA_WMS("VAGA_WMS", "Vaga WMS"),
    PRODUTO("PRODUTO", "Produto"),
    CATEGORIA("CATEGORIA", "Categoria"),
    SETOR("SETOR", "Setor"),
    CONTA("CONTA", "Conta de usuário");

    companion object {
        fun fromCode(code: String?): EntidadeAuditoria =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: REGISTRO
    }
}

enum class AcaoAuditoria(val code: String, val label: String) {
    CRIACAO("CRIACAO", "Criação"),
    EDICAO("EDICAO", "Alteração"),
    EXCLUSAO("EXCLUSAO", "Exclusão"),
    RESTAURACAO("RESTAURACAO", "Restauração"),
    DUPLICACAO("DUPLICACAO", "Duplicação"),
    TRANSFERENCIA("TRANSFERENCIA", "Transferência"),
    MOVIMENTACAO("MOVIMENTACAO", "Movimentação"),
    BLOQUEIO("BLOQUEIO", "Bloqueio");

    companion object {
        fun fromCode(code: String?): AcaoAuditoria =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: EDICAO
    }
}

@Keep
@IgnoreExtraProperties
data class RegistroAuditoria(
    @DocumentId val id: String = "",
    val entidade: String = EntidadeAuditoria.REGISTRO.code,
    val acao: String = AcaoAuditoria.EDICAO.code,
    val docId: String = "",
    val docPath: String = "",
    val parentId: String = "",
    val ownerUserId: String = "",
    val titulo: String = "",
    val resumo: String = "",
    val dadosAnteriores: Map<String, Any> = emptyMap(),
    val dadosNovos: Map<String, Any> = emptyMap(),
    val userId: String = "",
    val usuarioNome: String = "",
    val usuarioEmail: String = "",
    @ServerTimestamp val criadoEm: Timestamp? = null,
) {
    val entidadeEnum: EntidadeAuditoria get() = EntidadeAuditoria.fromCode(entidade)
    val acaoEnum: AcaoAuditoria get() = AcaoAuditoria.fromCode(acao)

    val autorDisplay: String
        get() {
            val nome = usuarioNome.trim()
            val email = usuarioEmail.trim()
            return when {
                nome.isNotBlank() && email.isNotBlank() -> "$nome ($email)"
                nome.isNotBlank() -> nome
                email.isNotBlank() -> email
                userId.isNotBlank() -> "Conta ${userId.take(6)}"
                else -> "Usuário não identificado"
            }
        }

    val podeReverterEdicao: Boolean
        get() = acaoEnum == AcaoAuditoria.EDICAO &&
            docPath.isNotBlank() &&
            dadosAnteriores.isNotEmpty()
}

data class ItemExcluidoUi(
    val idUnico: String,
    val entidade: EntidadeAuditoria,
    val docId: String,
    val docPath: String,
    val parentId: String = "",
    val ownerUserId: String = "",
    val titulo: String,
    val subtitulo: String,
    val excluidoEm: Timestamp? = null,
    val excluidoPorNome: String = "",
    val excluidoPorEmail: String = "",
    val registro: RegistroDiario? = null,
    val movimentacao: Movimentacao? = null,
    val rua: RuaEstoque? = null,
    val caixa: CaixaEstoque? = null,
    val portaPalete: PortaPaleteEstrutura? = null,
    val produto: ProdutoCatalogo? = null,
    val categoria: CategoriaItem? = null,
    val setor: SetorCadastrado? = null,
) {
    val autorExclusaoDisplay: String
        get() {
            val nome = excluidoPorNome.trim()
            val email = excluidoPorEmail.trim()
            return when {
                nome.isNotBlank() && email.isNotBlank() -> "$nome ($email)"
                nome.isNotBlank() -> nome
                email.isNotBlank() -> email
                else -> "Não identificado"
            }
        }
}

@Keep
@IgnoreExtraProperties
data class AuditoriaServidor(
    @DocumentId val id: String = "",
    val origem: String = "SERVIDOR_CLOUD_FUNCTION",
    val evento: String = "",
    val entidade: String = "",
    val docId: String = "",
    val docPath: String = "",
    val parentId: String = "",
    val ownerUserId: String = "",
    val titulo: String = "",
    val resumo: String = "",
    val autorUid: String = "",
    val autorNome: String = "",
    val autorEmail: String = "",
    val antes: Map<String, Any> = emptyMap(),
    val depois: Map<String, Any> = emptyMap(),
    val criadoEm: Timestamp? = null,
) {
    val autorDisplay: String
        get() {
            val nome = autorNome.trim()
            val email = autorEmail.trim()
            return when {
                nome.isNotBlank() && email.isNotBlank() -> "$nome ($email)"
                nome.isNotBlank() -> nome
                email.isNotBlank() -> email
                autorUid.isNotBlank() -> "Conta ${autorUid.take(6)}"
                else -> "Evento do servidor"
            }
        }
}
