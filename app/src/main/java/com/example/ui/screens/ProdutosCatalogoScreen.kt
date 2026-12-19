package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CategoriaItem
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TurnoLogDefaults
import com.example.data.model.TurnoLogLimits
import com.example.data.model.correspondeBuscaTexto
import com.example.data.model.normalizarTextoBusca
import com.example.data.model.resolverCategoriaDoProduto
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.TurnoLogViewModel

private const val FILTRO_SEM_CATEGORIA = "__sem_categoria__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProdutosCatalogoScreen(
    viewModel: TurnoLogViewModel,
    onNavigateBack: () -> Unit,
) {
    val produtos by viewModel.produtosCatalogo.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val categoriasLoadError by viewModel.categoriasLoadError.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val canManageOtherAccounts by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var categoriaFiltroId by remember { mutableStateOf<String?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var showCategoriasSheet by remember { mutableStateOf(false) }
    var produtoSelecionado by remember { mutableStateOf<ProdutoCatalogo?>(null) }
    var produtoParaEditar by remember { mutableStateOf<ProdutoCatalogo?>(null) }
    var produtoParaExcluir by remember { mutableStateOf<ProdutoCatalogo?>(null) }

    val filtrados = remember(produtos, searchQuery, categoriaFiltroId, categoriasDisponiveis) {
        val q = normalizarTextoBusca(searchQuery)
        produtos.filter { prod ->
            val matchesQuery = q.isEmpty() ||
                correspondeBuscaTexto(prod.sku, q) ||
                correspondeBuscaTexto(prod.nomeItem, q)
            val resolvedCat = resolverCategoriaDoProduto(
                sku = prod.sku,
                produtoId = prod.id,
                catalogoProdutos = listOf(prod),
                categorias = categoriasDisponiveis,
            )
            val matchesCat = when (categoriaFiltroId) {
                null -> true
                FILTRO_SEM_CATEGORIA -> resolvedCat == null
                else -> {
                    val targetCat = categoriasDisponiveis.firstOrNull { it.id == categoriaFiltroId }
                    resolvedCat?.id == categoriaFiltroId ||
                        (targetCat != null && resolvedCat != null &&
                            normalizarTextoBusca(resolvedCat.nome) == normalizarTextoBusca(targetCat.nome))
                }
            }
            matchesQuery && matchesCat
        }
    }

    if (produtoParaExcluir != null) {
        val target = produtoParaExcluir!!
        AlertDialog(
            onDismissRequest = { produtoParaExcluir = null },
            title = { Text("Excluir produto do catálogo?") },
            text = {
                Text("Remover \"${target.nomeItem}\" (SKU ${target.sku})? Lançamentos antigos serão preservados.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.excluirProduto(target.id)
                        produtoParaExcluir = null
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { produtoParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (produtoSelecionado != null) {
        val selecionado = produtoSelecionado!!
        ProdutoDetalheSheet(
            produto = selecionado,
            categoriasDisponiveis = categoriasDisponiveis,
            isAdmin = canManageOtherAccounts,
            onDismiss = { produtoSelecionado = null },
            onEditar = {
                produtoSelecionado = null
                viewModel.clearActionError()
                produtoParaEditar = selecionado
            },
            onExcluir = {
                produtoSelecionado = null
                produtoParaExcluir = selecionado
            },
        )
    }

    if (showFormSheet || produtoParaEditar != null) {
        ProdutoFormSheet(
            produtoExistente = produtoParaEditar,
            categoriasDisponiveis = categoriasDisponiveis,
            isAdmin = canManageOtherAccounts,
            isSubmitting = isSubmitting,
            serverError = actionError,
            onDismiss = {
                viewModel.clearActionError()
                showFormSheet = false
                produtoParaEditar = null
            },
            onSubmit = { sku, nomeItem, categoriaId, categoriaNome ->
                val editing = produtoParaEditar
                if (editing == null) {
                    viewModel.cadastrarProduto(
                        sku = sku,
                        nomeItem = nomeItem,
                        categoriaId = if (canManageOtherAccounts) categoriaId else "",
                        categoriaNome = if (canManageOtherAccounts) categoriaNome else "",
                    ) {
                        showFormSheet = false
                    }
                } else {
                    viewModel.atualizarProduto(
                        produto = editing,
                        novoSku = sku,
                        novoNomeItem = nomeItem,
                        novaCategoriaId = if (canManageOtherAccounts) categoriaId else null,
                        novaCategoriaNome = if (canManageOtherAccounts) categoriaNome else null,
                    ) {
                        produtoParaEditar = null
                    }
                }
            },
        )
    }

    if (showCategoriasSheet && canManageOtherAccounts) {
        GerenciarCategoriasBottomSheet(
            categorias = categoriasDisponiveis,
            actionError = actionError,
            loadError = categoriasLoadError,
            onDismiss = {
                viewModel.clearActionError()
                showCategoriasSheet = false
            },
            onAdicionarCategoria = { nome, contaCaixas, onDone ->
                viewModel.cadastrarCategoria(nome, contaCaixas, onDone)
            },
            onEditarCategoria = { id, novoNome, contaCaixas, onDone ->
                viewModel.atualizarCategoria(id, novoNome, contaCaixas, onDone)
            },
            onExcluirCategoria = { id ->
                viewModel.excluirCategoria(id)
            },
            onRetryLoad = { viewModel.recarregarCategorias() },
            onClearActionError = { viewModel.clearActionError() },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Cadastro de Produtos",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${produtos.size} no catálogo compartilhado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("voltar_produtos"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar",
                        )
                    }
                },
                actions = {
                    if (canManageOtherAccounts) {
                        TextButton(
                            onClick = {
                                viewModel.clearActionError()
                                if (categoriasLoadError != null) {
                                    viewModel.recarregarCategorias()
                                }
                                showCategoriasSheet = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gerenciar_categorias_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Category,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Categorias", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.clearActionError()
                    produtoParaEditar = null
                    showFormSheet = true
                },
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo Produto", style = MaterialTheme.typography.labelLarge) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("novo_produto_fab"),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
            ) {
                OfflineSyncBanner(
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = isSyncing,
                    onRetrySyncClick = { viewModel.forcarSincronizacao() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(imageVector = Icons.Filled.Close, contentDescription = "Limpar")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("buscar_produtos_input"),
                )

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("filtro_categorias_row"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "cat_todas") {
                        FilterChip(
                            selected = categoriaFiltroId == null,
                            onClick = { categoriaFiltroId = null },
                            label = { Text("Todas") },
                            modifier = Modifier.testTag("filtro_categoria_todas"),
                        )
                    }
                    items(
                        items = categoriasDisponiveis,
                        key = { it.id },
                    ) { categoria ->
                        FilterChip(
                            selected = categoriaFiltroId == categoria.id,
                            onClick = {
                                categoriaFiltroId = if (categoriaFiltroId == categoria.id) null else categoria.id
                            },
                            label = { Text(categoria.nome) },
                            modifier = Modifier.testTag("filtro_categoria_${categoria.id}"),
                        )
                    }
                    item(key = "cat_sem") {
                        FilterChip(
                            selected = categoriaFiltroId == FILTRO_SEM_CATEGORIA,
                            onClick = {
                                categoriaFiltroId = if (categoriaFiltroId == FILTRO_SEM_CATEGORIA) {
                                    null
                                } else {
                                    FILTRO_SEM_CATEGORIA
                                }
                            },
                            label = { Text("Sem categoria") },
                            modifier = Modifier.testTag("filtro_categoria_sem"),
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filtrados.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (produtos.isEmpty()) {
                                            "Nenhum produto cadastrado"
                                        } else {
                                            "Nenhum produto encontrado"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = if (produtos.isEmpty()) {
                                            "Cadastre SKUs e nomes dos itens para autocompletar seus lançamentos de saída e retorno."
                                        } else {
                                            "Nenhum item corresponde aos filtros aplicados."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = filtrados,
                            key = { it.id },
                        ) { produto ->
                            val resolvedCat = resolverCategoriaDoProduto(
                                sku = produto.sku,
                                produtoId = produto.id,
                                catalogoProdutos = listOf(produto),
                                categorias = categoriasDisponiveis,
                            )
                            Surface(
                                onClick = { produtoSelecionado = produto },
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("produto_item_${produto.sku}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "SKU ${produto.sku}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            if (resolvedCat != null) {
                                                Surface(
                                                    color = if (resolvedCat.contaEstoqueCaixas) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        text = resolvedCat.nome,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = if (resolvedCat.contaEstoqueCaixas) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = produto.nomeItem,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                viewModel.clearActionError()
                                                produtoParaEditar = produto
                                            },
                                            modifier = Modifier.testTag("editar_produto_${produto.sku}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "Editar produto",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        IconButton(
                                            onClick = { produtoParaExcluir = produto },
                                            modifier = Modifier.testTag("excluir_produto_${produto.sku}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Excluir produto",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProdutoDetalheSheet(
    produto: ProdutoCatalogo,
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onEditar: () -> Unit,
    onExcluir: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedCat = resolverCategoriaDoProduto(
        sku = produto.sku,
        produtoId = produto.id,
        catalogoProdutos = listOf(produto),
        categorias = categoriasDisponiveis,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("produto_detalhe_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "SKU ${produto.sku}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )

            Text(
                text = produto.nomeItem,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (resolvedCat != null) {
                Surface(
                    color = if (resolvedCat.contaEstoqueCaixas) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Category,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (resolvedCat.contaEstoqueCaixas) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = buildString {
                                append("Categoria: ${resolvedCat.nome}")
                                if (resolvedCat.contaEstoqueCaixas) {
                                    append(" • Estoque de caixas")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (isAdmin) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("produto_autor_text"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Adicionado por ${produto.autorDisplay}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackButtons = maxWidth < 290.dp
                if (stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onEditar,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("detalhe_editar_produto_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Editar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onExcluir,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("detalhe_excluir_produto_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Excluir",
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onEditar,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detalhe_editar_produto_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Editar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onExcluir,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detalhe_excluir_produto_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Excluir",
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProdutoFormSheet(
    produtoExistente: ProdutoCatalogo?,
    categoriasDisponiveis: List<CategoriaItem> = TurnoLogDefaults.categoriasPadrao,
    isAdmin: Boolean = false,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSubmit: (sku: String, nomeItem: String, categoriaId: String, categoriaNome: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sku by remember(produtoExistente) { mutableStateOf(produtoExistente?.sku.orEmpty()) }
    var nomeItem by remember(produtoExistente) { mutableStateOf(produtoExistente?.nomeItem.orEmpty()) }
    val initialCat = remember(produtoExistente, categoriasDisponiveis) {
        produtoExistente?.let {
            resolverCategoriaDoProduto(
                sku = it.sku,
                produtoId = it.id,
                catalogoProdutos = listOf(it),
                categorias = categoriasDisponiveis,
            )
        }
    }
    var selectedCategoriaId by remember(produtoExistente, initialCat) {
        mutableStateOf(initialCat?.id ?: produtoExistente?.categoriaId.orEmpty())
    }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("produto_form_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (produtoExistente == null) "Cadastrar Produto" else "Editar Produto",
                style = MaterialTheme.typography.titleLarge,
            )

            if (isAdmin && produtoExistente != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("produto_form_autor_text"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Adicionado por ${produtoExistente.autorDisplay}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = sku,
                onValueChange = {
                    sku = it.uppercase().take(TurnoLogLimits.MAX_SKU_LENGTH)
                    localError = null
                },
                label = { Text("SKU *") },
                placeholder = { Text("Ex.: 12345") },
                supportingText = { Text("${sku.length}/${TurnoLogLimits.MAX_SKU_LENGTH}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("produto_sku_input"),
            )

            OutlinedTextField(
                value = nomeItem,
                onValueChange = {
                    nomeItem = it.take(TurnoLogLimits.MAX_DESCRICAO_LENGTH)
                    localError = null
                },
                label = { Text("NOME DO ITEM *") },
                placeholder = { Text("Ex.: Produto A") },
                supportingText = { Text("${nomeItem.length}/${TurnoLogLimits.MAX_DESCRICAO_LENGTH}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("produto_nome_input"),
            )

            if (isAdmin) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("produto_categoria_section"),
                ) {
                    Text(
                        text = "Categoria",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedCategoriaId.isBlank(),
                            onClick = { selectedCategoriaId = "" },
                            label = { Text("Sem categoria") },
                            modifier = Modifier.testTag("produto_categoria_chip_nenhuma"),
                        )
                        categoriasDisponiveis.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoriaId == cat.id,
                                onClick = { selectedCategoriaId = cat.id },
                                label = { Text(cat.nome) },
                                modifier = Modifier.testTag("produto_categoria_chip_${cat.id}"),
                            )
                        }
                    }
                    val chosenCat = categoriasDisponiveis.firstOrNull { it.id == selectedCategoriaId }
                    if (chosenCat?.contaEstoqueCaixas == true) {
                        Text(
                            text = "Itens desta categoria dão baixa automática na aba Caixas e permitem escolher a rua no retorno.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            val displayError = localError ?: serverError
            if (displayError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val trimmedSku = sku.trim()
                    val trimmedNome = nomeItem.trim()
                    val chosenCat = categoriasDisponiveis.firstOrNull { it.id == selectedCategoriaId }
                    when {
                        produtoExistente != null && produtoExistente.id.isBlank() ->
                            localError = "ID do produto inválido para edição."
                        trimmedSku.isBlank() -> localError = "Informe o SKU do produto."
                        trimmedSku.length > TurnoLogLimits.MAX_SKU_LENGTH ->
                            localError = "O SKU deve ter no máximo ${TurnoLogLimits.MAX_SKU_LENGTH} caracteres."
                        trimmedNome.isBlank() -> localError = "Informe o Nome do Item."
                        trimmedNome.length > TurnoLogLimits.MAX_DESCRICAO_LENGTH ->
                            localError = "O Nome do Item deve ter no máximo ${TurnoLogLimits.MAX_DESCRICAO_LENGTH} caracteres."
                        else -> onSubmit(
                            trimmedSku,
                            trimmedNome,
                            if (isAdmin) selectedCategoriaId else produtoExistente?.categoriaId.orEmpty(),
                            if (isAdmin) chosenCat?.nome.orEmpty() else produtoExistente?.categoriaNome.orEmpty(),
                        )
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("salvar_produto_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = "SALVAR PRODUTO",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GerenciarCategoriasBottomSheet(
    categorias: List<CategoriaItem>,
    actionError: String?,
    loadError: String? = null,
    onDismiss: () -> Unit,
    onAdicionarCategoria: (nome: String, contaEstoqueCaixas: Boolean, onDone: () -> Unit) -> Unit,
    onEditarCategoria: (categoriaId: String, novoNome: String, contaEstoqueCaixas: Boolean, onDone: () -> Unit) -> Unit,
    onExcluirCategoria: (categoriaId: String) -> Unit,
    onRetryLoad: () -> Unit = {},
    onClearActionError: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        GerenciarCategoriasContent(
            categorias = categorias,
            actionError = actionError,
            loadError = loadError,
            onAdicionarCategoria = onAdicionarCategoria,
            onEditarCategoria = onEditarCategoria,
            onExcluirCategoria = onExcluirCategoria,
            onRetryLoad = onRetryLoad,
            onClearActionError = onClearActionError,
        )
    }
}

@Composable
fun GerenciarCategoriasContent(
    categorias: List<CategoriaItem>,
    actionError: String?,
    loadError: String? = null,
    onAdicionarCategoria: (nome: String, contaEstoqueCaixas: Boolean, onDone: () -> Unit) -> Unit,
    onEditarCategoria: (categoriaId: String, novoNome: String, contaEstoqueCaixas: Boolean, onDone: () -> Unit) -> Unit,
    onExcluirCategoria: (categoriaId: String) -> Unit,
    onRetryLoad: () -> Unit = {},
    onClearActionError: () -> Unit = {},
) {
    var novaCategoriaNome by remember { mutableStateOf("") }
    var novaContaEstoqueCaixas by remember { mutableStateOf(false) }
    var categoriaParaEditar by remember { mutableStateOf<CategoriaItem?>(null) }
    var editarNome by remember { mutableStateOf("") }
    var editarContaEstoqueCaixas by remember { mutableStateOf(false) }
    var categoriaParaExcluir by remember { mutableStateOf<CategoriaItem?>(null) }

    if (categoriaParaEditar != null) {
        val target = categoriaParaEditar!!
        AlertDialog(
            onDismissRequest = { categoriaParaEditar = null },
            title = { Text("Editar categoria") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editarNome,
                        onValueChange = {
                            editarNome = it.take(TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH)
                        },
                        label = { Text("Nome da categoria") },
                        supportingText = {
                            Text("${editarNome.length}/${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH}")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editar_categoria_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { editarContaEstoqueCaixas = !editarContaEstoqueCaixas },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Contabilizar no estoque de caixas",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Dá baixa em saídas e devolve para rua em retornos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = editarContaEstoqueCaixas,
                            onCheckedChange = { editarContaEstoqueCaixas = it },
                            modifier = Modifier.testTag("editar_categoria_caixas_switch"),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditarCategoria(target.id, editarNome, editarContaEstoqueCaixas) {
                            categoriaParaEditar = null
                        }
                    },
                    enabled = editarNome.trim().length >= TurnoLogLimits.MIN_CATEGORIA_NOME_LENGTH,
                    modifier = Modifier.testTag("salvar_editar_categoria_button"),
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { categoriaParaEditar = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (categoriaParaExcluir != null) {
        val target = categoriaParaExcluir!!
        AlertDialog(
            onDismissRequest = { categoriaParaExcluir = null },
            title = { Text("Excluir categoria?") },
            text = {
                Text("Remover \"${target.nome}\"? Produtos vinculados ficarão sem categoria até serem atualizados.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onExcluirCategoria(target.id)
                        categoriaParaExcluir = null
                    },
                    modifier = Modifier.testTag("confirmar_excluir_categoria_button"),
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoriaParaExcluir = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("gerenciar_categorias_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Categorias de Produtos",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Exclusivo DEV e ADMIN. Define quais itens movimentam o estoque da aba Caixas e restrições por setor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackInput = maxWidth < 330.dp
            val nomeInput: @Composable (Modifier) -> Unit = { inputMod ->
                OutlinedTextField(
                    value = novaCategoriaNome,
                    onValueChange = {
                        novaCategoriaNome = it.take(TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH)
                        if (actionError != null) onClearActionError()
                    },
                    label = { Text("Nova categoria") },
                    placeholder = { Text("Ex.: Embalagens") },
                    supportingText = {
                        Text("${novaCategoriaNome.length}/${TurnoLogLimits.MAX_CATEGORIA_NOME_LENGTH}")
                    },
                    singleLine = true,
                    modifier = inputMod.testTag("nova_categoria_input"),
                )
            }
            val addButton: @Composable (Modifier) -> Unit = { btnMod ->
                OutlinedButton(
                    onClick = {
                        onAdicionarCategoria(novaCategoriaNome, novaContaEstoqueCaixas) {
                            novaCategoriaNome = ""
                            novaContaEstoqueCaixas = false
                        }
                    },
                    modifier = btnMod
                        .heightIn(min = 52.dp)
                        .testTag("adicionar_categoria_button"),
                ) {
                    Text("Adicionar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (stackInput) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    nomeInput(Modifier.fillMaxWidth())
                    addButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    nomeInput(Modifier.weight(1f))
                    addButton(Modifier)
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { novaContaEstoqueCaixas = !novaContaEstoqueCaixas },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Contabilizar no estoque de caixas",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Sincroniza saídas e retornos com a aba Caixas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = novaContaEstoqueCaixas,
                    onCheckedChange = { novaContaEstoqueCaixas = it },
                    modifier = Modifier.testTag("nova_categoria_caixas_switch"),
                )
            }
        }

        if (actionError != null) {
            Text(
                text = actionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("categorias_error_text"),
            )
        }

        if (loadError != null && categorias.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = loadError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(onClick = onRetryLoad) {
                        Text("Tentar novamente")
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categorias.forEach { cat ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("categoria_item_${cat.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = cat.nome,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (cat.contaEstoqueCaixas) {
                                        "Movimenta estoque da aba Caixas"
                                    } else {
                                        "Não movimenta estoque de caixas"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cat.contaEstoqueCaixas) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        editarNome = cat.nome
                                        editarContaEstoqueCaixas = cat.contaEstoqueCaixas
                                        categoriaParaEditar = cat
                                    },
                                    modifier = Modifier.testTag("editar_categoria_${cat.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Editar categoria ${cat.nome}",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { categoriaParaExcluir = cat },
                                    modifier = Modifier.testTag("excluir_categoria_${cat.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Excluir categoria ${cat.nome}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
