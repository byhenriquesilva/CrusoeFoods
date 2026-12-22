package com.example.data.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.ModuloWms
import com.example.data.model.Movimentacao
import com.example.data.model.MovimentacaoCaixa
import com.example.data.model.MovimentacaoWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.RegistroDiario
import com.example.data.model.RuaEstoqueResumo
import com.example.data.model.VagaPortaPalete
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    private const val DOWNLOADS_SUBFOLDER = "CrusoeFoods"
    private const val CACHE_EXPORTS_DIR = "exports"

    suspend fun exportRegistroReportToDevice(
        context: Context,
        registro: RegistroDiario,
        movimentacoes: List<Movimentacao>,
        format: ExportFormat,
    ): Result<ExportedReportFile> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = buildExportFileName(registro, format)
            val bytes = when (format) {
                ExportFormat.EXCEL -> ExcelReportWriter.generate(registro, movimentacoes)
            }

            // 1. Always save a clean shareable copy in cacheDir/exports/ for FileProvider
            val shareDir = File(context.cacheDir, CACHE_EXPORTS_DIR).apply { mkdirs() }
            cleanupOldCachedExports(shareDir, keepFileName = fileName)
            val shareFile = File(shareDir, fileName)
            shareFile.writeBytes(bytes)

            // 2. Also save visibly on the user's phone (Downloads/CrusoeFoods on Android 10+, zero permissions)
            val savedLabel = saveVisibleDeviceCopy(
                context = context,
                fileName = fileName,
                mimeType = format.mimeType,
                bytes = bytes,
            )

            ExportedReportFile(
                fileName = fileName,
                savedLocationLabel = savedLabel,
                shareFile = shareFile,
                format = format,
            )
        }
    }

    suspend fun exportConsolidatedExcelToDevice(
        context: Context,
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        entries: List<ConsolidatedRegistroEntry>,
        contaEscopoLabel: String? = null,
    ): Result<ExportedReportFile> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = buildConsolidatedExportFileName(scope, anchorDateIso)
            val bytes = ExcelReportWriter.generateConsolidated(
                scope = scope,
                anchorDateIso = anchorDateIso,
                entries = entries,
                contaEscopoLabel = contaEscopoLabel,
            )

            val shareDir = File(context.cacheDir, CACHE_EXPORTS_DIR).apply { mkdirs() }
            cleanupOldCachedExports(shareDir, keepFileName = fileName)
            val shareFile = File(shareDir, fileName)
            shareFile.writeBytes(bytes)

            val savedLabel = saveVisibleDeviceCopy(
                context = context,
                fileName = fileName,
                mimeType = ExportFormat.EXCEL.mimeType,
                bytes = bytes,
            )

            ExportedReportFile(
                fileName = fileName,
                savedLocationLabel = savedLabel,
                shareFile = shareFile,
                format = ExportFormat.EXCEL,
            )
        }
    }

    suspend fun exportEstoqueCaixasExcelToDevice(
        context: Context,
        scope: ConsolidatedExportScope,
        anchorDateIso: String,
        ruasResumo: List<RuaEstoqueResumo>,
        movimentacoes: List<MovimentacaoCaixa>,
        contaEscopoLabel: String? = null,
    ): Result<ExportedReportFile> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = buildEstoqueCaixasExportFileName(scope, anchorDateIso)
            val bytes = ExcelReportWriter.generateEstoqueCaixas(
                scope = scope,
                anchorDateIso = anchorDateIso,
                ruasResumo = ruasResumo,
                movimentacoes = movimentacoes,
                contaEscopoLabel = contaEscopoLabel,
            )

            val shareDir = File(context.cacheDir, CACHE_EXPORTS_DIR).apply { mkdirs() }
            cleanupOldCachedExports(shareDir, keepFileName = fileName)
            val shareFile = File(shareDir, fileName)
            shareFile.writeBytes(bytes)

            val savedLabel = saveVisibleDeviceCopy(
                context = context,
                fileName = fileName,
                mimeType = ExportFormat.EXCEL.mimeType,
                bytes = bytes,
            )

            ExportedReportFile(
                fileName = fileName,
                savedLocationLabel = savedLabel,
                shareFile = shareFile,
                format = ExportFormat.EXCEL,
            )
        }
    }

    suspend fun exportWmsExcelToDevice(
        context: Context,
        modulo: ModuloWms,
        portaPaletes: List<PortaPaleteEstrutura>,
        rackAtual: PortaPaleteEstrutura?,
        vagasDoRackAtual: List<VagaPortaPalete>,
        movimentacoes: List<MovimentacaoWms>,
    ): Result<ExportedReportFile> = withContext(Dispatchers.IO) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            val modSlug = modulo.code.lowercase(Locale.ROOT)
            val fileName = "WMS_${modSlug}_$stamp.xlsx"
            val bytes = ExcelReportWriter.generateWmsReport(
                modulo = modulo,
                portaPaletes = portaPaletes,
                vagasDoRackAtual = vagasDoRackAtual,
                rackAtual = rackAtual,
                movimentacoes = movimentacoes,
            )

            val shareDir = File(context.cacheDir, CACHE_EXPORTS_DIR).apply { mkdirs() }
            cleanupOldCachedExports(shareDir, keepFileName = fileName)
            val shareFile = File(shareDir, fileName)
            shareFile.writeBytes(bytes)

            val savedLabel = saveVisibleDeviceCopy(
                context = context,
                fileName = fileName,
                mimeType = ExportFormat.EXCEL.mimeType,
                bytes = bytes,
            )

            ExportedReportFile(
                fileName = fileName,
                savedLocationLabel = savedLabel,
                shareFile = shareFile,
                format = ExportFormat.EXCEL,
            )
        }
    }

    private fun saveVisibleDeviceCopy(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBFOLDER",
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = runCatching {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull()

            if (uri != null) {
                val writeResult = runCatching {
                    resolver.openOutputStream(uri)?.use { stream ->
                        stream.write(bytes)
                        stream.flush()
                    } ?: error("Não foi possível gravar em Downloads.")
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                }
                if (writeResult.isSuccess) {
                    return "Downloads/$DOWNLOADS_SUBFOLDER/$fileName"
                } else {
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }

        // Fallback for API 24-28 or Robolectric where MediaStore.Downloads isn't backed by storage
        val appDownloadsDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            DOWNLOADS_SUBFOLDER,
        ).apply { mkdirs() }
        val localFile = File(appDownloadsDir, fileName)
        localFile.writeBytes(bytes)
        return "Arquivos do app/Downloads/$DOWNLOADS_SUBFOLDER/$fileName"
    }

    private fun cleanupOldCachedExports(dir: File, keepFileName: String) {
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name != keepFileName) {
                    file.delete()
                }
            }
        }
    }

    fun buildShareIntent(context: Context, exported: ExportedReportFile): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exported.shareFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = exported.format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, exported.fileName.substringBeforeLast('.'))
            putExtra(Intent.EXTRA_TEXT, "Segue o relatório diário de movimentações (${exported.fileName}).")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Compartilhar relatório")
    }

    fun buildViewIntent(context: Context, exported: ExportedReportFile): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exported.shareFile,
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, exported.format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent.createChooser(viewIntent, "Abrir relatório")
    }
}
