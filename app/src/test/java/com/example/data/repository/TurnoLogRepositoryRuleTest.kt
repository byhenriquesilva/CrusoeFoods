package com.example.data.repository

import android.graphics.Bitmap
import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.CargoPermissao
import com.example.data.model.PalletDetails
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.buildProdutoBaseDocumentId
import com.example.data.model.buildRegistroBaseDocumentId
import com.example.data.model.filtrarSugestoesProdutos
import com.example.data.model.isReadableMovimentacaoDocumentId
import com.example.data.model.isReadableProdutoDocumentId
import com.example.data.model.isReadableRegistroDocumentId
import com.example.data.model.isReadableSetorDocumentId
import com.example.data.scanner.PalletSheetAnalyzer
import com.example.data.scanner.ScannedPalletData
import com.example.data.update.GitHubReleaseFetcher
import com.example.data.update.GitHubReleaseInfo
import com.example.data.update.UpdateDownloadState
import com.example.ui.viewmodel.TurnoLogViewModel
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class TurnoLogRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun criarRegistroDiario_semMovimentacoes_persisteECarregaCorretamente() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val createResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario(
                dataReferencia = "2026-11-15",
                turno = "1º Turno",
                setor = "Despaletização",
            )
        }
        assertTrue("Expected success creating RegistroDiario", createResult.isSuccess)
        val registroId = createResult.getOrThrow()
        assertTrue(registroId.isNotBlank())

        val fetched = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.getRegistroDiario(registroId).getOrThrow()
        }
        assertNotNull(fetched)
        assertEquals("2026-11-15", fetched?.dataReferencia)
        assertEquals("1º Turno", fetched?.turno)
        assertEquals("Despaletização", fetched?.setor)
        assertEquals(uid, fetched?.userId)
    }

    @Test
    fun mesmoRegistro_agrupaPorSkuELote_nuncaMisturaSkusComMesmoLote() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val registroId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "2º Turno", "Encaixotamento").getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            // SKU 12345 - Lote LO6-311 (2 lancamentos -> 4500 + 500 = 5000, paletes 1 + 1 = 2)
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "12345",
                descricao = "Produto A",
                lote = "LO6-311",
                quantidade = 4500L,
                numeroPaletes = 1L,
            ).getOrThrow()

            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "12345",
                descricao = "Produto A",
                lote = "lo6-311",
                quantidade = 500L,
                numeroPaletes = 1L,
            ).getOrThrow()

            // SKU 12345 - Lote LO6-312 (separado)
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "12345",
                descricao = "Produto A",
                lote = "LO6-312",
                quantidade = 3000L,
                numeroPaletes = 1L,
            ).getOrThrow()

            // SKU 67890 - Mesmo lote LO6-311 (nao pode misturar com SKU 12345!)
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "67890",
                descricao = "Produto B",
                lote = "LO6-311",
                quantidade = 2000L,
                numeroPaletes = 1L,
            ).getOrThrow()

            // Retorno independente
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.RETORNO,
                sku = "12345",
                descricao = "Produto A",
                lote = "LO6-311",
                quantidade = 250L,
                numeroPaletes = 1L,
            ).getOrThrow()
        }

        val movimentacoes = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeMovimentacoes(uid, registroId).first { it.size == 5 }
        }

        val saidas = movimentacoes.filter { it.tipo == TipoMovimentacao.SAIDA.code }
        val retornos = movimentacoes.filter { it.tipo == TipoMovimentacao.RETORNO.code }

        val gruposSaida = agruparMovimentacoesPorSkuELote(saidas)
        assertEquals(2, gruposSaida.size)

        val skuA = gruposSaida.first { it.skuKey == "12345" }
        assertEquals(8000L, skuA.totalQuantidade)
        assertEquals(3L, skuA.totalPaletes)
        assertEquals(2, skuA.lotes.size)

        val lote311A = skuA.lotes.first { it.loteKey == "LO6-311" }
        assertEquals(5000L, lote311A.totalQuantidade)
        assertEquals(2L, lote311A.totalPaletes)
        assertEquals(2, lote311A.lancamentos.size)

        val lote312A = skuA.lotes.first { it.loteKey == "LO6-312" }
        assertEquals(3000L, lote312A.totalQuantidade)
        assertEquals(1L, lote312A.totalPaletes)

        val skuB = gruposSaida.first { it.skuKey == "67890" }
        assertEquals(2000L, skuB.totalQuantidade)
        assertEquals(1L, skuB.totalPaletes)
        assertEquals(1, skuB.lotes.size)
        assertEquals("LO6-311", skuB.lotes.first().loteKey)

        val gruposRetorno = agruparMovimentacoesPorSkuELote(retornos)
        assertEquals(1, gruposRetorno.size)
        assertEquals(250L, gruposRetorno.first().totalQuantidade)
    }

    @Test
    fun editarMovimentacao_atualizaValoresERecalculaTotais() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val registroId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", "Despaletização").getOrThrow()
        }
        val movId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "12345",
                descricao = "Produto A",
                lote = "L1",
                quantidade = 100L,
                numeroPaletes = 1L,
            ).getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.atualizarMovimentacao(
                registroDiarioId = registroId,
                movimentacaoId = movId,
                sku = "12345",
                descricao = "Produto A",
                lote = "L1",
                quantidade = 350L,
                numeroPaletes = 2L,
            ).getOrThrow()
        }

        val list = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeMovimentacoes(uid, registroId).first { it.firstOrNull()?.quantidade == 350L }
        }
        assertEquals(350L, list.first().quantidade)
        assertEquals(2L, list.first().numeroPaletes)
    }

    @Test
    fun catalogoProdutos_impedeDuplicidadeEEditaSemAlterarHistoricoAntigo() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)
        val skuUnico = "12345-${UUID.randomUUID().toString().take(6).uppercase()}"

        val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.cadastrarProduto(skuUnico, "Produto A").getOrThrow()
        }

        // Duplicate SKU (even lowercase/spaces) must fail
        val dupResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.cadastrarProduto(" ${skuUnico.lowercase()} ", "Produto Duplicado")
        }
        assertTrue(dupResult.isFailure)

        val registroId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", "Despaletização").getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(
                registroDiarioId = registroId,
                tipo = TipoMovimentacao.SAIDA,
                sku = skuUnico,
                descricao = "Produto A",
                lote = "L-ORIG",
                quantidade = 100L,
                numeroPaletes = 1L,
                produtoId = prodId,
            ).getOrThrow()
        }

        val produtos = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeProdutos(uid).first { it.any { p -> p.id == prodId } }
        }
        val prod = produtos.first { it.id == prodId }

        // Test offline autocomplete helper
        assertTrue(filtrarSugestoesProdutos(produtos, "Prod", porSku = false).any { it.id == prodId })
        assertTrue(filtrarSugestoesProdutos(produtos, skuUnico, porSku = true).any { it.id == prodId })

        // Edit catalog product name
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.atualizarProduto(prod, skuUnico, "Produto A Novo Nome").getOrThrow()
        }

        // Verify old movement snapshot preserves original description "Produto A"
        val movs = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.getMovimentacoes(registroId).getOrThrow()
        }
        assertEquals("Produto A", movs.first().descricao)

        // Delete product
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.excluirProduto(prodId).getOrThrow()
        }
    }

    @Test
    fun observeRegistrosDiarios_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = TurnoLogRepository(firestore, auth)

        var caught: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeRegistrosDiarios("some_other_uid").first()
            }
        } catch (e: Throwable) {
            caught = e
        }

        assertNotNull("Expected PERMISSION_DENIED exception", caught)
        val firestoreException = caught?.unwrapFirestoreException()
        assertNotNull("Expected nested FirebaseFirestoreException, got $caught", firestoreException)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException?.code)
    }

    @Test
    fun crossUserAccess_deniedWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        val registroId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.criarRegistroDiario("2026-11-15", "1º Turno", "Despaletização").getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)

        var caughtReg: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeRegistroDiario(aliceUid, registroId).first()
            }
        } catch (e: Throwable) {
            caughtReg = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            caughtReg?.unwrapFirestoreException()?.code,
        )

        auth.signOut()
        var caughtUnauthProd: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeProdutos(aliceUid).first()
            }
        } catch (e: Throwable) {
            caughtUnauthProd = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            caughtUnauthProd?.unwrapFirestoreException()?.code,
        )
    }

    @Test
    fun catalogoProdutosGlobal_compartilhadoEntreContasEOcultaCriadorParaNaoAdmin() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        val skuCompartilhado = "GLB-${UUID.randomUUID().toString().take(6).uppercase()}"

        val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.cadastrarProduto(skuCompartilhado, "Óleo de Soja Global").getOrThrow()
        }

        // Bob (não admin) visualiza o item compartilhado, mas não vê quem adicionou
        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)

        val produtosBob = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeProdutos(bobUid).first { list -> list.any { it.id == prodId } }
        }
        val itemNoBob = produtosBob.first { it.id == prodId }
        assertEquals("Óleo de Soja Global", itemNoBob.nomeItem)
        assertEquals("", itemNoBob.criadoPorEmail)
        assertEquals("", itemNoBob.criadoPorNome)

        // Conta administradora (henrysilva1707@gmail.com) vê quem adicionou o produto
        val adminUid = signInVerifiedUser(ADMIN_EMAIL)
        val adminRepo = TurnoLogRepository(firestore, auth)
        val produtosAdmin = withTimeout(FLOW_TIMEOUT_MS) {
            adminRepo.observeProdutos(adminUid).first { list -> list.any { it.id == prodId } }
        }
        val itemNoAdmin = produtosAdmin.first { it.id == prodId }
        assertEquals(ALICE_EMAIL, itemNoAdmin.criadoPorEmail)

        // Bob volta e consegue editar o item mantendo autoria original no servidor para o admin
        signInTestUser(BOB_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.atualizarProduto(itemNoBob, skuCompartilhado, "Óleo Editado por Bob").getOrThrow()
        }
        signInVerifiedUser(ADMIN_EMAIL)
        val produtosAdminAposEdicao = withTimeout(FLOW_TIMEOUT_MS) {
            adminRepo.observeProdutos(adminUid).first { list ->
                list.any { it.id == prodId && it.nomeItem == "Óleo Editado por Bob" }
            }
        }
        assertEquals(ALICE_EMAIL, produtosAdminAposEdicao.first { it.id == prodId }.criadoPorEmail)

        // Bob consegue excluir o item compartilhado
        signInTestUser(BOB_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.excluirProduto(prodId).getOrThrow()
        }
        val produtosAposExclusao = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeProdutos(bobUid).first { list -> list.none { it.id == prodId } }
        }
        assertTrue(produtosAposExclusao.none { it.id == prodId })
    }

    @Test
    fun migrarProdutosLocaisParaGlobal_copiaProdutosLegadosERemoveAntigos() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)
        val skuLegado = "LEG-${UUID.randomUUID().toString().take(6).uppercase()}"

        val legacyRef = firestore.collection("users").document(aliceUid)
            .collection("produtos").document("legacy_$skuLegado")
        legacyRef.set(
            mapOf(
                "userId" to aliceUid,
                "sku" to skuLegado,
                "nomeItem" to "Produto Legado Migrado",
                "criadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "atualizadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            )
        ).await()

        val migratedCount = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.migrarProdutosLocaisParaGlobal().getOrThrow()
        }
        assertEquals(1, migratedCount)

        val expectedGlobalId = buildProdutoBaseDocumentId(skuLegado, "Produto Legado Migrado")
        val globalSnap = firestore.collection("produtos").document(expectedGlobalId).get(Source.SERVER).await()
        assertTrue(globalSnap.exists())
        assertEquals("Produto Legado Migrado", globalSnap.getString("nomeItem"))
        assertEquals(ALICE_EMAIL, globalSnap.getString("criadoPorEmail"))

        val legacyAfter = legacyRef.get(Source.SERVER).await()
        assertTrue(!legacyAfter.exists())
    }

    @Test
    fun excluirRegistroSemLancamentos_removeRegistroEMantemOutrosIntactos() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val regAlvo = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", "Despaletização").getOrThrow()
        }
        val regPreservado = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-16", "2º Turno", "Encaixotamento").getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.excluirRegistroDiarioCompleto(regAlvo).getOrThrow()
        }

        assertEquals(null, withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regAlvo).getOrThrow() })
        assertNotNull(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regPreservado).getOrThrow() })
        val resumos = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeRegistrosComResumo(uid).first { list -> list.none { it.registro.id == regAlvo } }
        }
        assertTrue(resumos.any { it.registro.id == regPreservado })
    }

    @Test
    fun excluirRegistroComSaidas_removeRegistroESaidas() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", "Despaletização").getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(regId, TipoMovimentacao.SAIDA, "12345", "Produto A", "L1", 100L, 1L).getOrThrow()
            repository.adicionarMovimentacao(regId, TipoMovimentacao.SAIDA, "12345", "Produto A", "L2", 200L, 2L).getOrThrow()
        }

        val snapshot = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.excluirRegistroDiarioCompleto(regId).getOrThrow()
        }
        assertEquals(2, snapshot.movimentacoes.size)
        assertEquals(null, withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regId).getOrThrow() })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getMovimentacoes(regId).getOrThrow() }.isEmpty())
    }

    @Test
    fun excluirRegistroComRetornos_removeRegistroERetornos() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "2º Turno", "Encaixotamento").getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(regId, TipoMovimentacao.RETORNO, "67890", "Produto B", "LR-1", 50L, 1L).getOrThrow()
        }

        val snapshot = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.excluirRegistroDiarioCompleto(regId).getOrThrow()
        }
        assertEquals(1, snapshot.movimentacoes.size)
        assertEquals(null, withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regId).getOrThrow() })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getMovimentacoes(regId).getOrThrow() }.isEmpty())
    }

    @Test
    fun excluirRegistroComSaidasERetornos_preservaProdutosSetoresOutrosRegistrosEPermiteDesfazer() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = TurnoLogRepository(firestore, auth)

        val skuCat = "CAT-${UUID.randomUUID().toString().take(6).uppercase()}"
        val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.cadastrarProduto(skuCat, "Produto Catálogo").getOrThrow()
        }
        val setorUnico = "Câmara Fria ${UUID.randomUUID().toString().take(6).uppercase()}"
        val setorId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.cadastrarSetor(setorUnico).getOrThrow()
        }
        val regOutro = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-14", "1º Turno", "Despaletização").getOrThrow()
        }
        val regAlvo = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", setorUnico).getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(regAlvo, TipoMovimentacao.SAIDA, skuCat, "Produto Catálogo", "L1", 300L, 2L, prodId).getOrThrow()
            repository.adicionarMovimentacao(regAlvo, TipoMovimentacao.RETORNO, skuCat, "Produto Catálogo", "L1", 40L, 1L, prodId).getOrThrow()
            repository.atualizarRegistroDiario(regAlvo, "2026-11-15", "2º Turno", setorUnico).getOrThrow()
        }

        val resumoAntes = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeRegistrosComResumo(uid).first { list ->
                list.any { it.registro.id == regAlvo && it.saidasCount == 1 && it.retornosCount == 1 }
            }
        }
        val alvoResumo = resumoAntes.first { it.registro.id == regAlvo }
        assertEquals("2º Turno", alvoResumo.registro.turno)

        val snapshot = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.excluirRegistroDiarioCompleto(regAlvo).getOrThrow()
        }
        assertEquals(2, snapshot.movimentacoes.size)
        assertEquals(null, withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regAlvo).getOrThrow() })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getMovimentacoes(regAlvo).getOrThrow() }.isEmpty())

        // Other record, product catalog, and sectors remain completely intact
        assertNotNull(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regOutro).getOrThrow() })
        val produtos = withTimeout(FLOW_TIMEOUT_MS) { repository.observeProdutos(uid).first { it.any { p -> p.id == prodId } } }
        assertTrue(produtos.any { it.id == prodId })
        val setores = withTimeout(FLOW_TIMEOUT_MS) { repository.observeSetores(uid).first { it.any { s -> s.id == setorId } } }
        assertTrue(setores.any { it.id == setorId })

        // Undo deletion restores the record and both movements
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.restaurarRegistroExcluido(snapshot).getOrThrow()
        }
        assertNotNull(withTimeout(DEFAULT_TIMEOUT_MS) { repository.getRegistroDiario(regAlvo).getOrThrow() })
        val movsRestauradas = withTimeout(DEFAULT_TIMEOUT_MS) { repository.getMovimentacoes(regAlvo).getOrThrow() }
        assertEquals(2, movsRestauradas.size)
    }

    @Test
    fun modoOffline_salvaLocalmenteESincronizaQuandoConexaoVolta() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        var simulatedOnline = true
        val repository = TurnoLogRepository(
            db = firestore,
            auth = auth,
            isOnlineProvider = { simulatedOnline },
        )

        val regJob = launch(Dispatchers.IO) { repository.observeRegistrosComResumo(uid).collect {} }
        val prodJob = launch(Dispatchers.IO) { repository.observeProdutos(uid).collect {} }

        try {
            // Simula perda total de conexão
            simulatedOnline = false
            firestore.disableNetwork().await()

            val skuOffline = "OFF-${UUID.randomUUID().toString().take(6).uppercase()}"
            val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.cadastrarProduto(skuOffline, "Óleo Offline").getOrThrow()
            }
            val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.criarRegistroDiario("2026-11-22", "1º Turno", "Despaletização").getOrThrow()
            }
            val movId = withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.adicionarMovimentacao(
                    registroDiarioId = regId,
                    tipo = TipoMovimentacao.SAIDA,
                    sku = skuOffline,
                    descricao = "Óleo Offline",
                    lote = "",
                    quantidade = 25L,
                    numeroPaletes = 1L,
                    produtoId = prodId,
                ).getOrThrow()
            }

            // Deve aparecer imediatamente no cache local com pendência de envio
            val resumoLocal = withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeRegistrosComResumo(uid).first { list ->
                    list.any { it.registro.id == regId && it.saidasCount == 1 }
                }
            }
            assertTrue(resumoLocal.any { it.registro.id == regId })

            val pendingWhileOffline = withTimeout(FLOW_TIMEOUT_MS) {
                repository.pendingSyncCount.first { it >= 3 }
            }
            assertTrue("Expected pending writes while offline, got $pendingWhileOffline", pendingWhileOffline >= 3)

            // Simula retorno da internet e envio automático
            simulatedOnline = true
            withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.sincronizarPendencias().getOrThrow()
            }

            val pendingAfterSync = withTimeout(FLOW_TIMEOUT_MS) {
                repository.pendingSyncCount.first { it == 0 }
            }
            assertEquals(0, pendingAfterSync)

            // Confirma no servidor que os dados foram enviados para o banco
            val serverReg = firestore.collection("users").document(uid)
                .collection("registros_diarios").document(regId)
                .get(Source.SERVER).await()
            assertTrue(serverReg.exists())

            val serverMov = firestore.collection("users").document(uid)
                .collection("registros_diarios").document(regId)
                .collection("movimentacoes").document(movId)
                .get(Source.SERVER).await()
            assertTrue(serverMov.exists())
            assertEquals(25L, serverMov.getLong("quantidade"))

            val serverProd = firestore.collection("produtos").document(prodId)
                .get(Source.SERVER).await()
            assertTrue(serverProd.exists())
        } finally {
            regJob.cancel()
            prodJob.cancel()
            firestore.enableNetwork().await()
        }
    }

    @Test
    fun admin_veTodosRegistrosDeOutrasContasEPodeModificarEExcluirTudo() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        val regAliceId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.criarRegistroDiario("2026-11-23", "1º Turno", "Cozinha").getOrThrow()
        }
        val movAliceId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.adicionarMovimentacao(
                registroDiarioId = regAliceId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "COZ-01",
                descricao = "Óleo Cozinha",
                lote = "L-COZ",
                quantidade = 40L,
                numeroPaletes = 1L,
            ).getOrThrow()
        }

        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)
        val regBobId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.criarRegistroDiario("2026-11-24", "2º Turno", "Despaletização").getOrThrow()
        }

        // Bob vê apenas o próprio registro
        val bobResumo = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeRegistrosComResumo(bobUid, includeAllAccounts = false).first { list ->
                list.any { it.registro.id == regBobId }
            }
        }
        assertTrue(bobResumo.none { it.registro.id == regAliceId })

        // Admin (henrysilva1707@gmail.com) vê registros de todas as contas com contagens e autoria
        val adminUid = signInVerifiedUser(ADMIN_EMAIL)
        val adminRepo = TurnoLogRepository(firestore, auth)
        val todosResumos = withTimeout(FLOW_TIMEOUT_MS) {
            adminRepo.observeRegistrosComResumo(adminUid, includeAllAccounts = true).first { list ->
                list.any { it.registro.id == regAliceId && it.saidasCount == 1 } &&
                    list.any { it.registro.id == regBobId }
            }
        }
        val aliceResumoNoAdmin = todosResumos.first { it.registro.id == regAliceId }
        assertEquals(ALICE_EMAIL, aliceResumoNoAdmin.registro.criadoPorEmail)
        assertEquals("Cozinha", aliceResumoNoAdmin.registro.setor)

        // Admin consegue editar registro de outra conta, adicionar e atualizar movimentação
        withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.atualizarRegistroDiario(
                registroId = regAliceId,
                dataReferencia = "2026-11-23",
                turno = "2º Turno",
                setor = "Cozinha",
                ownerUserId = aliceUid,
            ).getOrThrow()
            adminRepo.atualizarMovimentacao(
                registroDiarioId = regAliceId,
                movimentacaoId = movAliceId,
                sku = "COZ-01",
                descricao = "Óleo Cozinha Atualizado",
                lote = "L-COZ",
                quantidade = 75L,
                numeroPaletes = 1L,
                ownerUserId = aliceUid,
            ).getOrThrow()
            val movRetornoId = adminRepo.adicionarMovimentacao(
                registroDiarioId = regAliceId,
                tipo = TipoMovimentacao.RETORNO,
                sku = "COZ-01",
                descricao = "Óleo Cozinha Atualizado",
                lote = "L-COZ",
                quantidade = 10L,
                numeroPaletes = 1L,
                ownerUserId = aliceUid,
            ).getOrThrow()
            adminRepo.excluirMovimentacao(regAliceId, movRetornoId, ownerUserId = aliceUid).getOrThrow()
        }

        val movsAlice = withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.getMovimentacoes(regAliceId, ownerUserId = aliceUid).getOrThrow()
        }
        assertEquals(1, movsAlice.size)
        assertEquals(75L, movsAlice.first().quantidade)

        // Admin consegue excluir o registro da Alice e restaurar na conta original
        val snapshot = withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.excluirRegistroDiarioCompleto(regAliceId, ownerUserId = aliceUid).getOrThrow()
        }
        assertEquals(null, withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.getRegistroDiario(regAliceId, ownerUserId = aliceUid).getOrThrow()
        })

        withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.restaurarRegistroExcluido(snapshot).getOrThrow()
        }
        val restored = withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.getRegistroDiario(regAliceId, ownerUserId = aliceUid).getOrThrow()
        }
        assertNotNull(restored)
        assertEquals(aliceUid, restored?.userId)
        assertEquals(ALICE_EMAIL, restored?.criadoPorEmail)
    }

    @Test
    fun legacyOwnRegistro_semMetadadosDeAutor_resolveEmailDoUsuarioAtual() = runBlocking {
        val adminUid = signInVerifiedUser(ADMIN_EMAIL)
        val adminRepo = TurnoLogRepository(firestore, auth)

        val legacyRegRef = firestore.collection("users").document(adminUid)
            .collection("registros_diarios").document("legacy_${UUID.randomUUID().toString().take(6)}")
        legacyRegRef.set(
            mapOf(
                "userId" to adminUid,
                "dataReferencia" to "2026-11-10",
                "turno" to "1º Turno",
                "setor" to "Cozinha",
                "criadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "atualizadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            )
        ).await()

        val list = withTimeout(FLOW_TIMEOUT_MS) {
            adminRepo.observeRegistrosDiarios(adminUid, includeAllAccounts = true).first { items ->
                items.any { it.id == legacyRegRef.id }
            }
        }
        val legacyItem = list.first { it.id == legacyRegRef.id }
        assertEquals(ADMIN_EMAIL, legacyItem.criadoPorEmail)
        assertEquals(ADMIN_EMAIL, legacyItem.autorDisplay)
    }

    @Test
    fun contasConectadas_usuarioRegistraPropriaContaESomenteAdminListaTodas() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.registrarContaConectada().getOrThrow()
        }

        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.registrarContaConectada().getOrThrow()
        }

        // Usuário comum não pode listar todas as contas conectadas
        var caughtBob: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeContasConectadas().first()
            }
        } catch (e: Throwable) {
            caughtBob = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            caughtBob?.unwrapFirestoreException()?.code,
        )

        // Conta administradora registra sua própria conta e lista todas as contas conectadas
        val adminUid = signInVerifiedUser(ADMIN_EMAIL)
        val adminRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.registrarContaConectada().getOrThrow()
        }
        val contas = withTimeout(FLOW_TIMEOUT_MS) {
            adminRepo.observeContasConectadas().first { list ->
                list.any { it.resolvedUid == aliceUid } &&
                    list.any { it.resolvedUid == bobUid } &&
                    list.any { it.resolvedUid == adminUid }
            }
        }
        assertEquals(ALICE_EMAIL, contas.first { it.resolvedUid == aliceUid }.email)
        assertEquals(BOB_EMAIL, contas.first { it.resolvedUid == bobUid }.email)
        assertEquals(ADMIN_EMAIL, contas.first { it.resolvedUid == adminUid }.email)
    }

    @Test
    fun atualizacoesConfig_somenteAdminConfiguraEQualquerUsuarioLe() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)

        val aliceWriteResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.salvarGithubRepoAtualizacao("henrysilva1707/crusoe-foods")
        }
        assertTrue(aliceWriteResult.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            aliceWriteResult.exceptionOrNull()?.unwrapFirestoreException()?.code,
        )

        signInVerifiedUser(ADMIN_EMAIL)
        val adminRepo = TurnoLogRepository(firestore, auth)
        val savedSlug = withTimeout(DEFAULT_TIMEOUT_MS) {
            adminRepo.salvarGithubRepoAtualizacao("https://github.com/henrysilva1707/crusoe-foods").getOrThrow()
        }
        assertEquals("henrysilva1707/crusoe-foods", savedSlug)

        // Qualquer conta conectada lê a configuração salva pelo administrador
        signInTestUser(ALICE_EMAIL)
        val configNoUsuario = withTimeout(FLOW_TIMEOUT_MS) {
            aliceRepo.observeAtualizacoesConfig().first { it?.githubRepo == "henrysilva1707/crusoe-foods" }
        }
        assertEquals("henrysilva1707/crusoe-foods", configNoUsuario?.githubRepo)
    }

    @Test
    fun editarMovimentacaoSemProdutoId_limpaProdutoIdNoFirestore() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)
        val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.cadastrarProduto("CLR-01", "Produto Vinculado").getOrThrow()
        }
        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-11-25", "1º Turno", "Cozinha").getOrThrow()
        }
        val movId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "CLR-01",
                descricao = "Produto Vinculado",
                lote = "L1",
                quantidade = 10L,
                numeroPaletes = 1L,
                produtoId = prodId,
            ).getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.atualizarMovimentacao(
                registroDiarioId = regId,
                movimentacaoId = movId,
                sku = "MANUAL-99",
                descricao = "Item Digitado Manualmente",
                lote = "L2",
                quantidade = 25L,
                numeroPaletes = 1L,
                produtoId = "",
            ).getOrThrow()
        }

        val movs = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId).getOrThrow()
        }
        assertEquals(1, movs.size)
        assertEquals("MANUAL-99", movs.first().sku)
        assertEquals("", movs.first().produtoId)
    }

    @Test
    fun atualizarProdutoSemId_retornaFalhaEmVezDeDerrubarApp() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.atualizarProduto(
                produto = ProdutoCatalogo(id = "", sku = "SEM-ID", nomeItem = "Teste"),
                novoSku = "SEM-ID",
                novoNomeItem = "Atualizado",
            )
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun restaurarBackupJson_ignoraItensInvalidosEDatasImpossiveisSemPararRestauracao() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val skuValido = "BKP-${UUID.randomUUID().toString().take(6).uppercase()}"
        val setorValido = "Expedição Backup ${UUID.randomUUID().toString().take(6).uppercase()}"
        val backupJson = """
            {
              "versao": 1,
              "produtos": [
                "item_nao_objeto",
                { "id": "prod_invalido", "sku": "", "nomeItem": "Sem SKU" },
                { "id": "prod_valido_1", "sku": "$skuValido", "nomeItem": "Óleo Backup Válido" }
              ],
              "setores": [
                { "id": "setor_curto", "nome": "A" },
                { "id": "setor_valido_${skuValido}", "nome": "$setorValido" }
              ],
              "registros_diarios": [
                {
                  "id": "reg_data_impossivel",
                  "dataReferencia": "2026-02-31",
                  "turno": "1º Turno",
                  "setor": "Cozinha",
                  "movimentacoes": [
                    { "tipo": "SAIDA", "sku": "X", "descricao": "X", "quantidade": 10, "numeroPaletes": 1 }
                  ]
                },
                {
                  "id": "reg_valido_bkp",
                  "dataReferencia": "2026-11-26",
                  "turno": "2º Turno",
                  "setor": "$setorValido",
                  "movimentacoes": [
                    "mov_malformada",
                    { "tipo": "SAIDA", "sku": "OUTRO", "descricao": "Qtd Inválida", "quantidade": -5, "numeroPaletes": 1 },
                    { "tipo": "SAIDA", "sku": "$skuValido", "descricao": "Óleo Backup Válido", "lote": "LB-1", "quantidade": 120, "numeroPaletes": 1 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val summary = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.importarBackupJson(backupJson).getOrThrow()
        }
        assertEquals(1, summary.produtosRestaurados)
        assertEquals(1, summary.setoresRestaurados)
        assertEquals(1, summary.registrosRestaurados)
        assertEquals(1, summary.movimentacoesRestauradas)

        val expectedRegId = buildRegistroBaseDocumentId(setorValido, "2º Turno", "2026-11-26")
        val regValido = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getRegistroDiario(expectedRegId, ownerUserId = uid).getOrThrow()
        }
        assertNotNull(regValido)
        val regInvalido = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getRegistroDiario("reg_data_impossivel", ownerUserId = uid).getOrThrow()
        }
        assertEquals(null, regInvalido)
    }

    @Test
    fun duplicarMovimentacaoViaViewModel_criaNovoItemIdenticoNoMesmoRegistroDiario() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-11-20", "1º Turno", "Cozinha").getOrThrow()
        }
        val origId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "DUP-1",
                descricao = "Óleo Duplicado",
                lote = "L-10",
                quantidade = 500L,
                numeroPaletes = 2L,
                produtoId = "prod_dup_1",
            ).getOrThrow()
        }

        val movOrigem = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId, ownerUserId = uid).getOrThrow().single()
        }
        assertEquals(origId, movOrigem.id)

        val vm = TurnoLogViewModel(
            repository = repo,
            currentUserId = uid,
            currentUserEmail = ALICE_EMAIL,
        )

        var duplicatedId: String? = null
        vm.duplicarMovimentacao(
            registroDiarioId = regId,
            movimentacao = movOrigem,
            ownerUserId = uid,
            onSuccess = { newId -> duplicatedId = newId },
        )

        val deadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (duplicatedId == null && vm.actionError.value == null && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals(null, vm.actionError.value)
        assertNotNull(duplicatedId)
        assertTrue(duplicatedId != origId)

        val movs = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId, ownerUserId = uid).getOrThrow()
        }
        assertEquals(2, movs.size)
        val duplicada = movs.firstOrNull { it.id == duplicatedId }
        assertNotNull(duplicada)
        assertEquals(movOrigem.tipo, duplicada?.tipo)
        assertEquals(movOrigem.sku, duplicada?.sku)
        assertEquals(movOrigem.descricao, duplicada?.descricao)
        assertEquals(movOrigem.lote, duplicada?.lote)
        assertEquals(movOrigem.quantidade, duplicada?.quantidade)
        assertEquals(movOrigem.numeroPaletes, duplicada?.numeroPaletes)
        assertEquals(movOrigem.produtoId, duplicada?.produtoId)
    }

    @Test
    fun adminTrocarRepositorioGithub_limpaVersaoAnteriorEmCache() = runBlocking {
        val adminUid = signInVerifiedUser(ADMIN_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val fetcher = object : GitHubReleaseFetcher {
            override suspend fun fetchLatestRelease(
                repoSlug: String,
                currentVersion: String,
            ): Result<GitHubReleaseInfo> {
                return if (repoSlug == "henry/repo-antigo") {
                    Result.success(
                        GitHubReleaseInfo(
                            tagName = "v9.0.0",
                            versionLabel = "9.0.0",
                            title = "Antigo",
                            releaseNotes = "Antigo",
                            htmlUrl = "https://github.com/henry/repo-antigo/releases/tag/v9.0.0",
                            apkDownloadUrl = "https://github.com/henry/repo-antigo/releases/download/v9.0.0/app.apk",
                            isUpdateAvailable = true,
                        )
                    )
                } else {
                    Result.success(
                        GitHubReleaseInfo(
                            tagName = "v1.1.2",
                            versionLabel = "1.1.2",
                            title = "Atual",
                            releaseNotes = "Atual",
                            htmlUrl = "https://github.com/henry/repo-novo/releases/tag/v1.1.2",
                            apkDownloadUrl = null,
                            isUpdateAvailable = false,
                        )
                    )
                }
            }
        }

        val vm = TurnoLogViewModel(
            repository = repo,
            currentUserId = adminUid,
            currentUserEmail = ADMIN_EMAIL,
            currentAppVersion = "1.1.2",
            gitHubReleaseFetcher = fetcher,
        )

        vm.salvarRepositorioGithub("henry/repo-antigo")
        val antigoDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (vm.updateState.value.latestRelease?.tagName != "v9.0.0" &&
            System.currentTimeMillis() < antigoDeadline
        ) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals("henry/repo-antigo", vm.updateState.value.repoSlug)
        assertTrue(vm.updateState.value.hasUpdate)

        vm.salvarRepositorioGithub("henry/repo-novo")
        val novoDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (vm.updateState.value.repoSlug != "henry/repo-novo" &&
            System.currentTimeMillis() < novoDeadline
        ) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals("henry/repo-novo", vm.updateState.value.repoSlug)
        val finalDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (vm.updateState.value.latestRelease?.tagName == "v9.0.0" &&
            System.currentTimeMillis() < finalDeadline
        ) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals(false, vm.updateState.value.hasUpdate)
        assertTrue(vm.updateState.value.downloadState is UpdateDownloadState.Idle)
    }

    @Test
    fun escanearFolhaPalete_salvaAutomaticamenteTodosOsCamposNoFirestoreERevisaoParaLeituraParcial() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-12-09", "1º Turno", "Encaixotamento").getOrThrow()
        }

        val fakeCompleteAnalyzer = object : PalletSheetAnalyzer {
            override suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData> =
                Result.success(
                    ScannedPalletData(
                        referencia = "2600040",
                        lote = "LO6-272",
                        descricao = "CP RO-170 AT SOLIDO OLEO",
                        quantidade = 6300L,
                        palletDetails = PalletDetails(
                            materiaPrima = "LI607221",
                            numeroPrensa = "01",
                            numeroOrdem = "18",
                            dataFabricacao = "29.09.2026",
                            horaCriacao = "18:38:10",
                            paleteMp = "2603380-2642546-003",
                            sscc = "378989431633758378",
                            codigoBarras = "(00)378989431633758378",
                        ),
                    )
                )
        }

        val vmComplete = TurnoLogViewModel(
            repository = repo,
            currentUserId = uid,
            currentUserEmail = ALICE_EMAIL,
            palletSheetAnalyzer = fakeCompleteAnalyzer,
        )

        var savedSku: String? = null
        var savedQuantidade: Long? = null
        var draftForReview: com.example.data.model.Movimentacao? = null
        val sampleBitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        vmComplete.escanearESalvarFolhaPalete(
            registroDiarioId = regId,
            tipo = TipoMovimentacao.SAIDA,
            bitmap = sampleBitmap,
            ownerUserId = uid,
            onAutoSaved = { sku, qtd ->
                savedSku = sku
                savedQuantidade = qtd
            },
            onNeedsReview = { draft -> draftForReview = draft },
        )

        val deadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (savedSku == null && vmComplete.scanError.value == null && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals(null, vmComplete.scanError.value)
        assertEquals("2600040", savedSku)
        assertEquals(6300L, savedQuantidade)
        assertEquals(null, draftForReview)

        val savedMov = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId, ownerUserId = uid).getOrThrow().single()
        }
        assertEquals("2600040", savedMov.sku)
        assertEquals("LO6-272", savedMov.lote)
        assertEquals("CP RO-170 AT SOLIDO OLEO", savedMov.descricao)
        assertEquals(6300L, savedMov.quantidade)
        assertEquals(1L, savedMov.numeroPaletes)
        assertEquals("LI607221", savedMov.materiaPrima)
        assertEquals("01", savedMov.numeroPrensa)
        assertEquals("18", savedMov.numeroOrdem)
        assertEquals("29.09.2026", savedMov.dataFabricacao)
        assertEquals("18:38:10", savedMov.horaCriacao)
        assertEquals("2603380-2642546-003", savedMov.paleteMp)
        assertEquals("378989431633758378", savedMov.sscc)
        assertEquals("(00)378989431633758378", savedMov.codigoBarras)

        // Backup export & restore preserves all 8 pallet metadata fields
        val backupJson = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.exportarBackupJson().getOrThrow()
        }
        assertTrue(backupJson.contains("LI607221"))
        assertTrue(backupJson.contains("378989431633758378"))
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.excluirRegistroDiarioCompleto(regId, ownerUserId = uid).getOrThrow()
            repo.importarBackupJson(backupJson).getOrThrow()
        }
        val restoredMov = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId, ownerUserId = uid).getOrThrow().single()
        }
        assertEquals("LI607221", restoredMov.materiaPrima)
        assertEquals("2603380-2642546-003", restoredMov.paleteMp)
        assertEquals("(00)378989431633758378", restoredMov.codigoBarras)

        // Partial scan (e.g., missing quantity) routes to review sheet instead of failing
        val fakePartialAnalyzer = object : PalletSheetAnalyzer {
            override suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData> =
                Result.success(
                    ScannedPalletData(
                        referencia = "2600040",
                        lote = "LO6-272",
                        descricao = "CP RO-170 AT SOLIDO OLEO",
                        quantidade = 0L,
                        palletDetails = PalletDetails(materiaPrima = "LI607221"),
                    )
                )
        }
        val vmPartial = TurnoLogViewModel(
            repository = repo,
            currentUserId = uid,
            currentUserEmail = ALICE_EMAIL,
            palletSheetAnalyzer = fakePartialAnalyzer,
        )
        var partialSaved = false
        var partialDraft: com.example.data.model.Movimentacao? = null
        vmPartial.escanearESalvarFolhaPalete(
            registroDiarioId = regId,
            tipo = TipoMovimentacao.RETORNO,
            bitmap = sampleBitmap,
            ownerUserId = uid,
            onAutoSaved = { _, _ -> partialSaved = true },
            onNeedsReview = { draft -> partialDraft = draft },
        )

        val partialDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
        while (partialDraft == null && vmPartial.scanError.value == null && System.currentTimeMillis() < partialDeadline) {
            kotlinx.coroutines.delay(25)
        }
        assertEquals(false, partialSaved)
        assertEquals("2600040", partialDraft?.sku)
        assertEquals("LI607221", partialDraft?.materiaPrima)
        assertEquals(TipoMovimentacao.RETORNO.code, partialDraft?.tipo)
    }

    @Test
    fun escanearFolhaPalete_bloqueiaDuplicadoQuandoDescricaoLoteEOrdemIguaisMasPermiteSeUmDiferir() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-12-09", "2º Turno", "Encaixotamento").getOrThrow()
        }

        var nextScan = ScannedPalletData(
            referencia = "2600040",
            lote = "LO6-272",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            quantidade = 6300L,
            palletDetails = PalletDetails(numeroOrdem = "18"),
        )
        val sequentialAnalyzer = object : PalletSheetAnalyzer {
            override suspend fun analyzePalletSheet(bitmap: Bitmap): Result<ScannedPalletData> =
                Result.success(nextScan)
        }
        val vm = TurnoLogViewModel(
            repository = repo,
            currentUserId = uid,
            currentUserEmail = ALICE_EMAIL,
            palletSheetAnalyzer = sequentialAnalyzer,
        )
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

        suspend fun runScanAndAwait(): Pair<Boolean, String?> {
            var saved = false
            vm.escanearESalvarFolhaPalete(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                bitmap = bmp,
                ownerUserId = uid,
                onAutoSaved = { _, _ -> saved = true },
                onNeedsReview = {},
            )
            val dl = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
            while (!saved && vm.scanError.value == null && System.currentTimeMillis() < dl) {
                kotlinx.coroutines.delay(25)
            }
            val err = vm.scanError.value
            vm.clearScanError()
            return saved to err
        }

        // 1º scan -> salvo com sucesso
        val first = runScanAndAwait()
        assertEquals(true, first.first)
        assertEquals(null, first.second)

        // 2º scan idêntico (mesma descrição, lote e nº de ordem) -> bloqueado com mensagem clara
        nextScan = nextScan.copy(lote = "lo6-272")
        val duplicate = runScanAndAwait()
        assertEquals(false, duplicate.first)
        assertTrue(duplicate.second?.contains("já está registrado") == true)

        // 3º scan com nº de ordem diferente -> permitido
        nextScan = ScannedPalletData(
            referencia = "2600040",
            lote = "LO6-272",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            quantidade = 6300L,
            palletDetails = PalletDetails(numeroOrdem = "19"),
        )
        assertEquals(true, runScanAndAwait().first)

        // 4º scan com lote diferente (mesma descrição e mesma ordem 18) -> permitido
        nextScan = ScannedPalletData(
            referencia = "2600040",
            lote = "LO6-273",
            descricao = "CP RO-170 AT SOLIDO OLEO",
            quantidade = 6300L,
            palletDetails = PalletDetails(numeroOrdem = "18"),
        )
        assertEquals(true, runScanAndAwait().first)

        // 5º scan com descrição diferente (mesmo lote LO6-272 e mesma ordem 18) -> permitido
        nextScan = ScannedPalletData(
            referencia = "2600041",
            lote = "LO6-272",
            descricao = "CP RO-170 AT NATURAL",
            quantidade = 6300L,
            palletDetails = PalletDetails(numeroOrdem = "18"),
        )
        assertEquals(true, runScanAndAwait().first)

        val movs = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.getMovimentacoes(regId, ownerUserId = uid).getOrThrow()
        }
        assertEquals(4, movs.size)
    }

    @Test
    fun devAtribuiTagAdminParaOutroUsuario_adminGerenciaOutrosRegistrosMasNaoAlteraTags() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.registrarContaConectada().getOrThrow()
        }
        val regAliceId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.criarRegistroDiario("2026-12-10", "1º Turno", "Cozinha").getOrThrow()
        }

        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.registrarContaConectada().getOrThrow()
        }

        // Bob inicialmente é USUARIO e não pode alterar a própria tag nem pelo repositório nem direto no Firestore
        val selfEscalate = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.atualizarCargoConta(bobUid, CargoPermissao.ADMIN)
        }
        assertTrue(selfEscalate.isFailure)
        assertTrue(selfEscalate.exceptionOrNull() is IllegalAccessException)

        var directEscalateError: Throwable? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("contas_conectadas").document(bobUid)
                    .update("cargo", CargoPermissao.ADMIN.code).await()
            }
        } catch (e: Throwable) {
            directEscalateError = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            directEscalateError?.unwrapFirestoreException()?.code,
        )

        // Somente DEV (henrysilva1707@gmail.com) atribui a tag ADMIN para Bob
        signInVerifiedUser(ADMIN_EMAIL)
        val devRepo = TurnoLogRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            devRepo.registrarContaConectada().getOrThrow()
            devRepo.atualizarCargoConta(bobUid, CargoPermissao.ADMIN).getOrThrow()
        }

        // Bob agora recebe a tag ADMIN e gerencia registros de Alice, mas não altera tags
        signInTestUser(BOB_EMAIL)
        val bobConta = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeMinhaContaConectada(bobUid).first { it?.resolvedCargo == CargoPermissao.ADMIN }
        }
        assertEquals(CargoPermissao.ADMIN, bobConta?.resolvedCargo)

        val registrosVistosPorBobAdmin = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeRegistrosComResumo(bobUid, includeAllAccounts = true).first { list ->
                list.any { it.registro.id == regAliceId }
            }
        }
        assertEquals(ALICE_EMAIL, registrosVistosPorBobAdmin.first { it.registro.id == regAliceId }.registro.criadoPorEmail)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.atualizarRegistroDiario(
                registroId = regAliceId,
                dataReferencia = "2026-12-10",
                turno = "2º Turno",
                setor = "Encaixotamento",
                ownerUserId = aliceUid,
            ).getOrThrow()
        }

        val bobTentandoAlterarTag = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.atualizarCargoConta(aliceUid, CargoPermissao.ADMIN)
        }
        assertTrue(bobTentandoAlterarTag.isFailure)
        assertTrue(bobTentandoAlterarTag.exceptionOrNull() is IllegalAccessException)

        var directAdminAlterError: Throwable? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("contas_conectadas").document(aliceUid)
                    .update("cargo", CargoPermissao.ADMIN.code).await()
            }
        } catch (e: Throwable) {
            directAdminAlterError = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            directAdminAlterError?.unwrapFirestoreException()?.code,
        )

        // DEV rebaixa Bob de volta para USUARIO -> perde acesso cruzado imediatamente
        signInVerifiedUser(ADMIN_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            devRepo.atualizarCargoConta(bobUid, CargoPermissao.USUARIO).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        var deniedAfterDemote: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeRegistroDiario(aliceUid, regAliceId).first()
            }
        } catch (e: Throwable) {
            deniedAfterDemote = e
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            deniedAfterDemote?.unwrapFirestoreException()?.code,
        )
    }

    @Test
    fun setoresGlobais_todosOsCargosAdicionamEditamEExcluemSemReseedAposExclusao() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = TurnoLogRepository(firestore, auth)
        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val nomeInicial = "Expedição Sul $suffix"
        val nomeEditado = "Expedição Norte $suffix"

        // Seed inicial cria os setores padrão compartilhados na primeira execução
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.migrarSetoresLocaisEPadroesParaGlobal().getOrThrow()
        }

        // Alice (USUÁRIO) cria novo setor compartilhado
        val setorId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.cadastrarSetor(nomeInicial).getOrThrow()
        }

        // Bob (USUÁRIO) enxerga, edita e exclui setores compartilhados
        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth)
        val visivelParaBob = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeSetores(bobUid).first { it.any { s -> s.id == setorId } }
        }
        assertEquals(nomeInicial, visivelParaBob.first { it.id == setorId }.nome)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.atualizarSetor(setorId, nomeEditado).getOrThrow()
        }
        val aposEdicao = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeSetores(bobUid).first { list ->
                list.any { it.id == setorId && it.nome == nomeEditado }
            }
        }
        assertTrue(aposEdicao.any { it.id == setorId && it.nome == nomeEditado })

        // Se existir setor padrão "Cozinha", exclui e garante que migração subsequente não recria
        val cozinha = aposEdicao.firstOrNull { it.nome == "Cozinha" }
        if (cozinha != null) {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                bobRepo.excluirSetor(cozinha.id).getOrThrow()
                bobRepo.migrarSetoresLocaisEPadroesParaGlobal().getOrThrow()
            }
            val aposReseed = withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeSetores(bobUid).first { list -> list.any { it.id == setorId } }
            }
            assertTrue(aposReseed.none { it.nome == "Cozinha" })
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.excluirSetor(setorId).getOrThrow()
        }
        val aposExclusaoFinal = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeSetores(bobUid).first { list -> list.none { it.id == setorId } }
        }
        assertTrue(aposExclusaoFinal.none { it.id == setorId })
    }

    @Test
    fun setoresViewModel_permiteCadastrarSetorMesmoAntesDoSeedERecarregaAposErro() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        // Garante idempotência de configuracoes/setores_seed mesmo em gravação repetida
        val seedRef = firestore.collection("configuracoes").document("setores_seed")
        withTimeout(DEFAULT_TIMEOUT_MS) {
            seedRef.set(
                mapOf(
                    "initialized" to true,
                    "atualizadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                )
            ).await()
            seedRef.set(
                mapOf(
                    "initialized" to true,
                    "atualizadoEm" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                )
            ).await()
        }

        // Remove todos os setores existentes para simular lista vazia sem setores salvos
        val atuais = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSetores(uid).first()
        }
        for (s in atuais) {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                repo.excluirSetor(s.id).getOrThrow()
            }
        }

        val vm = TurnoLogViewModel(
            repository = repo,
            currentUserId = uid,
            currentUserEmail = ALICE_EMAIL,
        )
        val collectorJob = launch(Dispatchers.IO) { vm.setoresCustomizados.collect {} }
        try {
            val emptyDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
            while (vm.setoresCustomizados.value.isNotEmpty() && System.currentTimeMillis() < emptyDeadline) {
                kotlinx.coroutines.delay(25)
            }

            // Mesmo quando o nome coincide com um padrão ("Cozinha"), se não está em setoresCustomizados deve permitir cadastrar
            var added = false
            vm.cadastrarSetor("Cozinha") { added = true }
            val addDeadline = System.currentTimeMillis() + DEFAULT_TIMEOUT_MS
            while (!added && vm.actionError.value == null && System.currentTimeMillis() < addDeadline) {
                kotlinx.coroutines.delay(25)
            }
            assertEquals(null, vm.actionError.value)
            assertTrue("Expected cadastrarSetor(\"Cozinha\") to succeed when setoresCustomizados is empty", added)

            val listWithCozinha = withTimeout(FLOW_TIMEOUT_MS) {
                vm.setoresCustomizados.first { list -> list.any { it.nome == "Cozinha" } }
            }
            assertTrue(listWithCozinha.any { it.nome == "Cozinha" })
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun adicionarMovimentacao_preventDuplicatePallet_bloqueiaDuplicadoComTransacaoEPermiteRetorno() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)

        val regId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-12-10", "1º Turno", "Expedição").getOrThrow()
        }
        val pallet = PalletDetails(
            numeroOrdem = "18",
            sscc = "378989431633758378",
            codigoBarras = "(00)378989431633758378",
        )

        val saidaId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                palletDetails = pallet,
                preventDuplicatePallet = true,
            ).getOrThrow()
        }
        assertEquals("pal_sscc_SAIDA_378989431633758378", saidaId)

        // Segunda tentativa na mesma aba (SAIDA) com mesmo SSCC falha atomicamente na transação
        val dupResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                palletDetails = pallet,
                preventDuplicatePallet = true,
            )
        }
        assertTrue(dupResult.isFailure)
        assertTrue(dupResult.exceptionOrNull() is DuplicatePalletException)

        // Na aba RETORNO, o mesmo SSCC é permitido normalmente
        val retornoId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.RETORNO,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                palletDetails = pallet,
                preventDuplicatePallet = true,
            ).getOrThrow()
        }
        assertEquals("pal_sscc_RETORNO_378989431633758378", retornoId)

        // Excluir a saída libera o palete para ser escaneado novamente
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.excluirMovimentacao(regId, saidaId, ownerUserId = uid).getOrThrow()
        }
        val relancadoId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600040",
                descricao = "CP RO-170 AT SOLIDO OLEO",
                lote = "LO6-272",
                quantidade = 6300L,
                numeroPaletes = 1L,
                palletDetails = pallet,
                preventDuplicatePallet = true,
            ).getOrThrow()
        }
        assertEquals(saidaId, relancadoId)
    }

    @Test
    fun idsLegiveis_criacaoNovosDocumentosGeraIdsComPadraoESufixoEmColisao() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)
        val suffix = UUID.randomUUID().toString().take(6).lowercase()

        val setorId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.cadastrarSetor("Cozinha Especial $suffix").getOrThrow()
        }
        assertEquals("setor_cozinha-especial-$suffix", setorId)

        val sku = "2600-$suffix"
        val prodId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.cadastrarProduto(sku, "CP RO-170 AT Sólido Óleo").getOrThrow()
        }
        assertEquals("sku_2600-${suffix}_cp-ro-170-at-solido-oleo", prodId)

        val regId1 = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-12-30", "1º Turno", "Cozinha $suffix").getOrThrow()
        }
        val regId2 = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.criarRegistroDiario("2026-12-30", "1º Turno", "Cozinha $suffix").getOrThrow()
        }
        assertEquals("cozinha-${suffix}_1-turno_2026-12-30", regId1)
        assertEquals("cozinha-${suffix}_1-turno_2026-12-30_2", regId2)

        val movManual1 = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId1,
                tipo = TipoMovimentacao.SAIDA,
                sku = sku,
                descricao = "CP RO-170 AT Sólido Óleo",
                lote = "LO6-272",
                quantidade = 1200L,
                numeroPaletes = 1L,
                produtoId = prodId,
            ).getOrThrow()
        }
        val movManual2 = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.adicionarMovimentacao(
                registroDiarioId = regId1,
                tipo = TipoMovimentacao.SAIDA,
                sku = sku,
                descricao = "CP RO-170 AT Sólido Óleo",
                lote = "LO6-272",
                quantidade = 800L,
                numeroPaletes = 1L,
                produtoId = prodId,
            ).getOrThrow()
        }
        assertEquals("saida_sku-2600-${suffix}_lo6-272", movManual1)
        assertEquals("saida_sku-2600-${suffix}_lo6-272_2", movManual2)
    }

    @Test
    fun migrarIdsLegiveisNoFirebase_migraDadosLegadosMantendoMovimentacoesEReferencias() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = TurnoLogRepository(firestore, auth)
        val tsAntigo = Timestamp(1_760_000_000L, 0)
        val suffix = UUID.randomUUID().toString().take(6).lowercase()
        val oldSetorId = "legacySetorRandomId_$suffix"
        val oldProdId = "legacyProdRandomId_$suffix"
        val oldRegId = "legacyRegRandomId_$suffix"
        val oldMovId = "legacyMovRandomId_$suffix"
        val expectedSetorId = "setor_camara-fria-$suffix"
        val expectedProdId = "sku_2600099-${suffix}_sardinha-oleo-125g"
        val expectedRegId = "cozinha-${suffix}_1-turno_2026-12-29"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("setores").document(oldSetorId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "nome" to "Camara Fria $suffix",
                        "criadoEm" to tsAntigo,
                        "atualizadoEm" to tsAntigo,
                    )
                )
                .await()

            firestore.collection("produtos").document(oldProdId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "sku" to "2600099-$suffix",
                        "nomeItem" to "Sardinha Oleo 125G",
                        "criadoPorNome" to "Alice",
                        "criadoPorEmail" to ALICE_EMAIL,
                        "criadoEm" to tsAntigo,
                        "atualizadoEm" to tsAntigo,
                    )
                )
                .await()

            val regRef = firestore.collection("users").document(uid)
                .collection("registros_diarios").document(oldRegId)
            regRef.set(
                mapOf(
                    "userId" to uid,
                    "dataReferencia" to "2026-12-29",
                    "turno" to "1º Turno",
                    "setor" to "Cozinha $suffix",
                    "criadoPorNome" to "Alice",
                    "criadoPorEmail" to ALICE_EMAIL,
                    "criadoEm" to tsAntigo,
                    "atualizadoEm" to tsAntigo,
                )
            ).await()

            regRef.collection("movimentacoes").document(oldMovId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "registroDiarioId" to oldRegId,
                        "tipo" to TipoMovimentacao.SAIDA.code,
                        "sku" to "2600099-$suffix",
                        "descricao" to "Sardinha Oleo 125G",
                        "lote" to "LS6-100",
                        "quantidade" to 1500L,
                        "numeroPaletes" to 2L,
                        "produtoId" to oldProdId,
                        "lancadoEm" to tsAntigo,
                    )
                )
                .await()

            regRef.collection("movimentacoes").document("pal_key_SAIDA_0123456789abcdef0123456789abcdef")
                .set(
                    mapOf(
                        "userId" to uid,
                        "registroDiarioId" to oldRegId,
                        "tipo" to TipoMovimentacao.SAIDA.code,
                        "sku" to "2600099-$suffix",
                        "descricao" to "Sardinha Oleo 125G",
                        "lote" to "LS6-101",
                        "quantidade" to 2500L,
                        "numeroPaletes" to 1L,
                        "produtoId" to oldProdId,
                        "numeroOrdem" to "42",
                        "lancadoEm" to tsAntigo,
                    )
                )
                .await()
        }

        val summary = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.migrarIdsLegiveisNoFirebase().getOrThrow()
        }
        assertTrue(summary.setoresMigrados >= 1)
        assertTrue(summary.produtosMigrados >= 1)
        assertTrue(summary.registrosMigrados >= 1)
        assertTrue(summary.movimentacoesMigradas >= 2)

        // Documentos antigos foram removidos
        assertTrue(!firestore.collection("setores").document(oldSetorId).get(Source.SERVER).await().exists())
        assertTrue(!firestore.collection("produtos").document(oldProdId).get(Source.SERVER).await().exists())
        assertTrue(
            !firestore.collection("users").document(uid)
                .collection("registros_diarios").document(oldRegId)
                .get(Source.SERVER).await().exists()
        )

        // Novos documentos possuem IDs legíveis e preservaram os dados
        val migratedSetorDoc = firestore.collection("setores").document(expectedSetorId).get(Source.SERVER).await()
        assertTrue(migratedSetorDoc.exists())
        assertTrue(isReadableSetorDocumentId(migratedSetorDoc.id))

        val migratedProdDoc = firestore.collection("produtos").document(expectedProdId).get(Source.SERVER).await()
        assertTrue(migratedProdDoc.exists())
        assertTrue(isReadableProdutoDocumentId(migratedProdDoc.id))
        assertEquals("Alice", migratedProdDoc.getString("criadoPorNome"))

        val migratedRegDoc = firestore.collection("users").document(uid)
            .collection("registros_diarios").document(expectedRegId).get(Source.SERVER).await()
        assertTrue(migratedRegDoc.exists())
        assertTrue(isReadableRegistroDocumentId(migratedRegDoc.id))
        assertEquals("Alice", migratedRegDoc.getString("criadoPorNome"))

        val movs = repo.getMovimentacoes(expectedRegId, ownerUserId = uid).getOrThrow()
        assertEquals(2, movs.size)
        assertTrue(movs.all { isReadableMovimentacaoDocumentId(it.id) })
        assertTrue(movs.any { it.id == "saida_sku-2600099-${suffix}_ls6-100" })
        assertTrue(movs.any { it.id.startsWith("pal_key_SAIDA_sardinha-oleo-125g_ls6-101_ord-42_") })
        assertTrue(movs.all { it.produtoId == expectedProdId })
        assertTrue(movs.all { it.registroDiarioId == expectedRegId })

        // Idempotência: executar novamente não altera nada
        val secondRun = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.migrarIdsLegiveisNoFirebase().getOrThrow()
        }
        assertEquals(ReadableIdsMigrationSummary(), secondRun)
    }

    @Test
    fun adicionarMovimentacao_preventDuplicatePallet_comRegistroPaiPendenteOfflineOuRedeOscilanteNaoFalhaComPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val offlineStateRepo = TurnoLogRepository(firestore, auth, isOnlineProvider = { false })

        // Simula rede offline ao criar o RegistroDiario (fica apenas no cache/fila local sem ACK do servidor)
        firestore.disableNetwork().await()
        val pendingRegId = try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                offlineStateRepo.criarRegistroDiario("2026-12-31", "1º Turno", "Expedição Offline").getOrThrow()
            }
        } finally {
            firestore.enableNetwork().await()
        }

        // Antes da fila drenar ou mesmo se houver latência, adicionar palete com preventDuplicatePallet = true
        // deve aguardar a fila/evitar runTransaction prematura e concluir sem PERMISSION_DENIED
        val onlineRepo = TurnoLogRepository(firestore, auth, isOnlineProvider = { true })
        val movId = withTimeout(DEFAULT_TIMEOUT_MS) {
            onlineRepo.adicionarMovimentacao(
                registroDiarioId = pendingRegId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600181",
                descricao = "CP RO-170 AT SOL SOJA L. GLUTEN",
                lote = "L06-337",
                quantidade = 5880L,
                numeroPaletes = 1L,
                palletDetails = PalletDetails(
                    materiaPrima = "LI611302",
                    numeroPrensa = "01",
                    sscc = "378989431633910769",
                    codigoBarras = "(00)378989431633910769",
                ),
                preventDuplicatePallet = true,
            ).getOrThrow()
        }
        assertEquals("pal_sscc_SAIDA_378989431633910769", movId)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.waitForPendingWrites().await()
        }
        val regServer = firestore.collection("users").document(aliceUid)
            .collection("registros_diarios").document(pendingRegId)
            .get(Source.SERVER)
            .await()
        val movServer = regServer.reference.collection("movimentacoes").document(movId)
            .get(Source.SERVER)
            .await()
        assertTrue(regServer.exists())
        assertTrue(movServer.exists())

        // Usuário sem permissão continua recebendo PERMISSION_DENIED mesmo no caminho com preventDuplicatePallet = true
        signInTestUser(BOB_EMAIL)
        val bobRepo = TurnoLogRepository(firestore, auth, isOnlineProvider = { true })
        val unauthorizedResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.adicionarMovimentacao(
                registroDiarioId = pendingRegId,
                tipo = TipoMovimentacao.SAIDA,
                sku = "2600181",
                descricao = "CP RO-170 AT SOL SOJA L. GLUTEN",
                lote = "L06-337",
                quantidade = 5880L,
                numeroPaletes = 1L,
                ownerUserId = aliceUid,
                palletDetails = PalletDetails(
                    sscc = "378989431633910770",
                    codigoBarras = "(00)378989431633910770",
                ),
                preventDuplicatePallet = true,
            )
        }
        assertTrue(unauthorizedResult.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            unauthorizedResult.exceptionOrNull()?.unwrapFirestoreException()?.code,
        )
    }

    private companion object {
        const val ALICE_EMAIL = "alice.turnolog@test.com"
        const val BOB_EMAIL = "bob.turnolog@test.com"
        const val ADMIN_EMAIL = "henrysilva1707@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
