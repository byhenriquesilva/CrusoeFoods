package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.TipoMovimentacao
import com.example.data.model.agruparMovimentacoesPorSkuELote
import com.example.data.model.filtrarSugestoesProdutos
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

        val globalSnap = firestore.collection("produtos").document("legacy_$skuLegado").get(Source.SERVER).await()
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
        val setorId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.cadastrarSetor("Câmara Fria").getOrThrow()
        }
        val regOutro = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-14", "1º Turno", "Despaletização").getOrThrow()
        }
        val regAlvo = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.criarRegistroDiario("2026-11-15", "1º Turno", "Câmara Fria").getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.adicionarMovimentacao(regAlvo, TipoMovimentacao.SAIDA, skuCat, "Produto Catálogo", "L1", 300L, 2L, prodId).getOrThrow()
            repository.adicionarMovimentacao(regAlvo, TipoMovimentacao.RETORNO, skuCat, "Produto Catálogo", "L1", 40L, 1L, prodId).getOrThrow()
            repository.atualizarRegistroDiario(regAlvo, "2026-11-15", "2º Turno", "Câmara Fria").getOrThrow()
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

    private companion object {
        const val ALICE_EMAIL = "alice.turnolog@test.com"
        const val BOB_EMAIL = "bob.turnolog@test.com"
        const val ADMIN_EMAIL = "henrysilva1707@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
