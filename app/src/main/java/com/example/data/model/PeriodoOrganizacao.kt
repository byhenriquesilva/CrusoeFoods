package com.example.data.model

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

enum class PeriodoVisualizacao(val code: String, val label: String) {
    DIA("DIA", "DIA"),
    SEMANA("SEMANA", "SEMANA"),
    MES("MES", "MÊS"),
    ANO("ANO", "ANO");

    companion object {
        fun fromCode(code: String?): PeriodoVisualizacao =
            entries.firstOrNull { it.code == code } ?: DIA
    }
}

enum class FiltroExistencia(val label: String) {
    TODOS("Todos"),
    COM("Com lançamentos"),
    SEM("Sem lançamentos"),
}

data class FiltroRegistros(
    val query: String = "",
    val turno: String? = null,
    val setor: String? = null,
    val dataEspecificaIso: String? = null,
    val saidas: FiltroExistencia = FiltroExistencia.TODOS,
    val retornos: FiltroExistencia = FiltroExistencia.TODOS,
) {
    val activeCount: Int
        get() = listOfNotNull(
            turno,
            setor,
            dataEspecificaIso,
            saidas.takeIf { it != FiltroExistencia.TODOS },
            retornos.takeIf { it != FiltroExistencia.TODOS },
        ).size
}

data class IsoWeekInfo(
    val isoYear: Int,
    val weekNumber: Int,
    val startIso: String,
    val endIso: String,
) {
    val key: String get() = "$isoYear-W${weekNumber.toString().padStart(2, '0')}"
}

data class DiaGrupo(
    val dataIso: String,
    val tituloFormatado: String,
    val registros: List<RegistroDiarioResumo>,
)

data class SemanaGrupo(
    val weekInfo: IsoWeekInfo,
    val titulo: String,
    val intervalo: String,
    val registros: List<RegistroDiarioResumo>,
)

data class MesGrupo(
    val year: Int,
    val month: Int, // 1..12
    val key: String,
    val titulo: String,
    val registros: List<RegistroDiarioResumo>,
)

data class MesNoAnoGrupo(
    val year: Int,
    val month: Int, // 1..12
    val key: String,
    val nomeMes: String,
    val semanas: List<SemanaGrupo>,
    val totalRegistros: Int,
)

data class AnoGrupo(
    val year: Int,
    val meses: List<MesNoAnoGrupo>,
    val totalRegistros: Int,
)

private val MESES_PT = listOf(
    "Janeiro",
    "Fevereiro",
    "Março",
    "Abril",
    "Maio",
    "Junho",
    "Julho",
    "Agosto",
    "Setembro",
    "Outubro",
    "Novembro",
    "Dezembro",
)

private fun newIsoCalendar(): GregorianCalendar {
    return GregorianCalendar(Locale.forLanguageTag("pt-BR")).apply {
        firstDayOfWeek = Calendar.SUNDAY
        minimalDaysInFirstWeek = 1
        isLenient = false
    }
}

fun isValidIsoDate(isoDate: String): Boolean = parseIsoDateParts(isoDate) != null

fun parseIsoDateParts(isoDate: String): Triple<Int, Int, Int>? {
    val trimmed = isoDate.trim()
    val parts = trimmed.split("-")
    if (parts.size != 3 || parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (y !in 1900..2999 || m !in 1..12 || d !in 1..31) return null
    return runCatching {
        val cal = newIsoCalendar().apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.get(Calendar.YEAR) == y &&
            cal.get(Calendar.MONTH) + 1 == m &&
            cal.get(Calendar.DAY_OF_MONTH) == d
        ) {
            Triple(y, m, d)
        } else {
            null
        }
    }.getOrNull()
}

fun formatCalendarToIso(cal: Calendar): String {
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    val d = cal.get(Calendar.DAY_OF_MONTH)
    return "%04d-%02d-%02d".format(Locale.US, y, m, d)
}

fun formatIsoToBrShort(isoDate: String): String {
    val parts = parseIsoDateParts(isoDate) ?: return isoDate
    return "%02d/%02d/%04d".format(Locale.US, parts.third, parts.second, parts.first)
}

fun formatDiaExtenso(isoDate: String): String {
    val parts = parseIsoDateParts(isoDate) ?: return isoDate
    val mes = MESES_PT.getOrNull(parts.second - 1)?.uppercase(Locale.forLanguageTag("pt-BR"))
        ?: parts.second.toString()
    return "${parts.third.toString().padStart(2, '0')} DE $mes DE ${parts.first}"
}

fun formatMesAnoTitulo(year: Int, month: Int): String {
    val mes = MESES_PT.getOrNull(month - 1)?.uppercase(Locale.forLanguageTag("pt-BR"))
        ?: month.toString()
    return "$mes DE $year"
}

fun nomeMesCapitalizado(month: Int): String =
    MESES_PT.getOrNull(month - 1) ?: month.toString()

fun calcularIsoWeek(isoDate: String): IsoWeekInfo {
    val parts = parseIsoDateParts(isoDate) ?: return IsoWeekInfo(2026, 1, isoDate, isoDate)
    return runCatching {
        val cal = newIsoCalendar().apply {
            set(parts.first, parts.second - 1, parts.third, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val weekNumber = cal.get(Calendar.WEEK_OF_YEAR)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val isoYear = when {
            month == 1 && weekNumber >= 52 -> year - 1
            month == 12 && weekNumber == 1 -> year + 1
            else -> year
        }

        // Rewind to Sunday (start of week) and advance 6 days to Saturday (end of week)
        val sundayCal = (cal.clone() as Calendar).apply {
            val dow = get(Calendar.DAY_OF_WEEK)
            val daysFromSunday = dow - Calendar.SUNDAY
            add(Calendar.DAY_OF_MONTH, -daysFromSunday)
        }
        val saturdayCal = (sundayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 6)
        }

        IsoWeekInfo(
            isoYear = isoYear,
            weekNumber = weekNumber,
            startIso = formatCalendarToIso(sundayCal),
            endIso = formatCalendarToIso(saturdayCal),
        )
    }.getOrElse {
        IsoWeekInfo(2026, 1, isoDate, isoDate)
    }
}

fun deslocarDataPorPeriodo(
    anchorIso: String,
    modo: PeriodoVisualizacao,
    delta: Int,
): String {
    val parts = parseIsoDateParts(anchorIso) ?: return anchorIso
    return runCatching {
        val cal = newIsoCalendar().apply {
            set(parts.first, parts.second - 1, parts.third, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (modo) {
            PeriodoVisualizacao.DIA -> cal.add(Calendar.DAY_OF_MONTH, delta)
            PeriodoVisualizacao.SEMANA -> cal.add(Calendar.WEEK_OF_YEAR, delta)
            PeriodoVisualizacao.MES -> cal.add(Calendar.MONTH, delta)
            PeriodoVisualizacao.ANO -> cal.add(Calendar.YEAR, delta)
        }
        formatCalendarToIso(cal)
    }.getOrDefault(anchorIso)
}

fun formatarTituloPeriodo(
    anchorIso: String,
    modo: PeriodoVisualizacao,
): String {
    val parts = parseIsoDateParts(anchorIso) ?: return anchorIso
    return when (modo) {
        PeriodoVisualizacao.DIA -> formatIsoToBrShort(anchorIso)
        PeriodoVisualizacao.SEMANA -> {
            val w = calcularIsoWeek(anchorIso)
            "Sem. ${w.weekNumber} (${formatIsoToBrShort(w.startIso)} a ${formatIsoToBrShort(w.endIso)})"
        }
        PeriodoVisualizacao.MES -> {
            "${nomeMesCapitalizado(parts.second)} de ${parts.first}"
        }
        PeriodoVisualizacao.ANO -> parts.first.toString()
    }
}

fun pertenceAoPeriodo(
    dataIso: String,
    anchorIso: String,
    modo: PeriodoVisualizacao,
): Boolean {
    val itemParts = parseIsoDateParts(dataIso) ?: return false
    val anchorParts = parseIsoDateParts(anchorIso) ?: return true
    return when (modo) {
        PeriodoVisualizacao.DIA -> dataIso == anchorIso
        PeriodoVisualizacao.SEMANA -> calcularIsoWeek(dataIso).key == calcularIsoWeek(anchorIso).key
        PeriodoVisualizacao.MES -> itemParts.first == anchorParts.first && itemParts.second == anchorParts.second
        PeriodoVisualizacao.ANO -> itemParts.first == anchorParts.first
    }
}

fun filtrarRegistrosComResumo(
    registros: List<RegistroDiarioResumo>,
    filtro: FiltroRegistros,
    anchorIso: String,
    modo: PeriodoVisualizacao,
    apenasPeriodoFocado: Boolean,
    isAdmin: Boolean = false,
    contaUserId: String? = null,
): List<RegistroDiarioResumo> {
    val q = normalizarTextoBusca(filtro.query)
    val selectedConta = contaUserId?.trim()?.takeIf { it.isNotBlank() }
    return registros
        .filter { item ->
            val reg = item.registro
            val matchesConta = selectedConta == null || reg.userId == selectedConta
            val matchesPeriodo = !apenasPeriodoFocado || pertenceAoPeriodo(reg.dataReferencia, anchorIso, modo)
            val matchesTurno = filtro.turno == null || reg.turno.equals(filtro.turno, ignoreCase = true)
            val matchesSetor = filtro.setor == null || reg.setor.equals(filtro.setor, ignoreCase = true)
            val matchesDataEspecifica = filtro.dataEspecificaIso == null || reg.dataReferencia == filtro.dataEspecificaIso
            val matchesSaidas = when (filtro.saidas) {
                FiltroExistencia.TODOS -> true
                FiltroExistencia.COM -> item.hasSaidas
                FiltroExistencia.SEM -> !item.hasSaidas
            }
            val matchesRetornos = when (filtro.retornos) {
                FiltroExistencia.TODOS -> true
                FiltroExistencia.COM -> item.hasRetornos
                FiltroExistencia.SEM -> !item.hasRetornos
            }
            val dataBr = formatIsoToBrShort(reg.dataReferencia)
            val matchesQuery = q.isBlank() ||
                correspondeBuscaTexto(reg.setor, q) ||
                correspondeBuscaTexto(reg.turno, q) ||
                (isAdmin && (
                    correspondeBuscaTexto(reg.criadoPorNome, q) ||
                        correspondeBuscaTexto(reg.criadoPorEmail, q)
                    )) ||
                normalizarTextoBusca(reg.dataReferencia).contains(q) ||
                normalizarTextoBusca(dataBr).contains(q)

            matchesConta &&
                matchesPeriodo &&
                matchesTurno &&
                matchesSetor &&
                matchesDataEspecifica &&
                matchesSaidas &&
                matchesRetornos &&
                matchesQuery
        }
        .sortedWith(
            compareByDescending<RegistroDiarioResumo> { it.registro.dataReferencia }
                .thenBy { it.registro.turno }
                .thenBy { it.registro.setor.lowercase() }
        )
}

fun agruparPorDia(registros: List<RegistroDiarioResumo>): List<DiaGrupo> {
    return registros
        .groupBy { it.registro.dataReferencia }
        .entries
        .sortedByDescending { it.key }
        .map { (dataIso, items) ->
            DiaGrupo(
                dataIso = dataIso,
                tituloFormatado = formatDiaExtenso(dataIso),
                registros = items.sortedWith(
                    compareBy<RegistroDiarioResumo> { it.registro.turno }
                        .thenBy { it.registro.setor.lowercase() }
                ),
            )
        }
}

fun agruparPorSemana(registros: List<RegistroDiarioResumo>): List<SemanaGrupo> {
    return registros
        .groupBy { calcularIsoWeek(it.registro.dataReferencia) }
        .entries
        .sortedByDescending { it.key.key }
        .map { (weekInfo, items) ->
            SemanaGrupo(
                weekInfo = weekInfo,
                titulo = "SEMANA ${weekInfo.weekNumber.toString().padStart(2, '0')}",
                intervalo = "${formatIsoToBrShort(weekInfo.startIso)} a ${formatIsoToBrShort(weekInfo.endIso)}",
                registros = items.sortedWith(
                    compareByDescending<RegistroDiarioResumo> { it.registro.dataReferencia }
                        .thenBy { it.registro.turno }
                        .thenBy { it.registro.setor.lowercase() }
                ),
            )
        }
}

fun agruparPorMes(registros: List<RegistroDiarioResumo>): List<MesGrupo> {
    return registros
        .mapNotNull { item ->
            val parts = parseIsoDateParts(item.registro.dataReferencia) ?: return@mapNotNull null
            Triple(parts.first, parts.second, item)
        }
        .groupBy { (year, month, _) -> year to month }
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<Pair<Int, Int>, List<Triple<Int, Int, RegistroDiarioResumo>>>> { it.key.first }
                .thenByDescending { it.key.second }
        )
        .map { (ym, triples) ->
            val (year, month) = ym
            MesGrupo(
                year = year,
                month = month,
                key = "%04d-%02d".format(Locale.US, year, month),
                titulo = formatMesAnoTitulo(year, month),
                registros = triples.map { it.third }.sortedWith(
                    compareByDescending<RegistroDiarioResumo> { it.registro.dataReferencia }
                        .thenBy { it.registro.turno }
                        .thenBy { it.registro.setor.lowercase() }
                ),
            )
        }
}

fun agruparPorAno(
    registros: List<RegistroDiarioResumo>,
    incluirMesesVazios: Boolean = true,
): List<AnoGrupo> {
    val parsed = registros.mapNotNull { item ->
        val parts = parseIsoDateParts(item.registro.dataReferencia) ?: return@mapNotNull null
        Triple(parts.first, parts.second, item)
    }

    return parsed
        .groupBy { it.first }
        .entries
        .sortedByDescending { it.key }
        .map { (year, yearItems) ->
            val byMonth = yearItems.groupBy({ it.second }, { it.third })
            val monthNumbers = if (incluirMesesVazios) {
                (1..12).toList()
            } else {
                byMonth.keys.sorted()
            }
            val meses = monthNumbers.map { month ->
                val monthItems = byMonth[month].orEmpty()
                MesNoAnoGrupo(
                    year = year,
                    month = month,
                    key = "%04d-%02d".format(Locale.US, year, month),
                    nomeMes = nomeMesCapitalizado(month),
                    semanas = agruparPorSemana(monthItems),
                    totalRegistros = monthItems.size,
                )
            }
            AnoGrupo(
                year = year,
                meses = meses,
                totalRegistros = yearItems.size,
            )
        }
}
