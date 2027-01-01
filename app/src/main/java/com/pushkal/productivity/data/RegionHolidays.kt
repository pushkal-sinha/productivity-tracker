package com.pushkal.productivity.data

import com.pushkal.productivity.ui.model.HolidayItem
import java.time.LocalDate

data class HolidayRegion(
    val code: String,
    val label: String
)

object RegionHolidays {
    val SupportedRegions = listOf(
        HolidayRegion("IN", "India"),
        HolidayRegion("US", "United States"),
        HolidayRegion("GB", "United Kingdom"),
        HolidayRegion("DE", "Germany"),
        HolidayRegion("JP", "Japan"),
        HolidayRegion("KR", "South Korea"),
        HolidayRegion("AT", "Austria"),
        HolidayRegion("PT", "Portugal"),
        HolidayRegion("CA", "Canada"),
        HolidayRegion("AU", "Australia")
    )

    fun holidaysForRegion(regionCode: String, year: Int = LocalDate.now().year): List<HolidayItem> {
        val code = regionCode.trim().uppercase()
        val base = when (code) {
            "IN" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Gazetted", code, "REGION_CACHE"),
                HolidayItem("$year-01-26", "Republic Day", "National", code, "REGION_CACHE"),
                HolidayItem("$year-08-15", "Independence Day", "National", code, "REGION_CACHE"),
                HolidayItem("$year-10-02", "Gandhi Jayanti", "National", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Gazetted", code, "REGION_CACHE")
            )
            "US" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-06-19", "Juneteenth", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-07-04", "Independence Day", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-11-11", "Veterans Day", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Federal", code, "REGION_CACHE")
            )
            "GB" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Bank Holiday", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Bank Holiday", code, "REGION_CACHE"),
                HolidayItem("$year-12-26", "Boxing Day", "Bank Holiday", code, "REGION_CACHE")
            )
            "DE" -> listOf(
                HolidayItem("$year-01-01", "Neujahr", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-05-01", "Tag der Arbeit", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-10-03", "Tag der Deutschen Einheit", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "1. Weihnachtstag", "Public", code, "REGION_CACHE")
            )
            "JP" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "National", code, "REGION_CACHE"),
                HolidayItem("$year-02-11", "National Foundation Day", "National", code, "REGION_CACHE"),
                HolidayItem("$year-04-29", "Showa Day", "National", code, "REGION_CACHE"),
                HolidayItem("$year-11-03", "Culture Day", "National", code, "REGION_CACHE")
            )
            "KR" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-03-01", "Independence Movement Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-08-15", "Liberation Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-10-03", "National Foundation Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-10-09", "Hangeul Day", "Public", code, "REGION_CACHE")
            )
            "AT" -> listOf(
                HolidayItem("$year-01-01", "Neujahr", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-05-01", "Staatsfeiertag", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-10-26", "Nationalfeiertag", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christtag", "Public", code, "REGION_CACHE")
            )
            "PT" -> listOf(
                HolidayItem("$year-01-01", "Ano Novo", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-04-25", "Dia da Liberdade", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-06-10", "Dia de Portugal", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Natal", "Public", code, "REGION_CACHE")
            )
            "CA" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-07-01", "Canada Day", "Federal", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Federal", code, "REGION_CACHE")
            )
            "AU" -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-01-26", "Australia Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-04-25", "ANZAC Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Public", code, "REGION_CACHE")
            )
            else -> listOf(
                HolidayItem("$year-01-01", "New Year's Day", "Public", code, "REGION_CACHE"),
                HolidayItem("$year-12-25", "Christmas Day", "Public", code, "REGION_CACHE")
            )
        }
        return base
    }

    fun applyRegionsHolidays(
        existing: List<HolidayItem>,
        regionCodes: List<String>,
        years: List<Int> = listOf(LocalDate.now().year, LocalDate.now().year + 1)
    ): List<HolidayItem> {
        val codes = regionCodes.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
        val preserved = existing.filterNot { it.source == "REGION_CACHE" }
        val fetched = codes.flatMap { code -> years.flatMap { year -> holidaysForRegion(code, year) } }
        return (preserved + fetched)
            .distinctBy { "${it.dateIso}|${it.name.lowercase()}|${it.regionCode}" }
            .sortedBy { it.dateIso }
    }

    fun applyRegionHolidays(
        existing: List<HolidayItem>,
        regionCode: String,
        years: List<Int> = listOf(LocalDate.now().year, LocalDate.now().year + 1),
        replacePreviousRegionCache: Boolean = true
    ): List<HolidayItem> {
        val code = regionCode.trim().uppercase()
        val preserved = if (replacePreviousRegionCache) {
            existing.filterNot { it.source == "REGION_CACHE" }
        } else {
            existing
        }
        val fetched = years.flatMap { y -> holidaysForRegion(code, y) }
        return (preserved + fetched)
            .distinctBy { "${it.dateIso}|${it.name.lowercase()}|${it.regionCode}" }
            .sortedBy { it.dateIso }
    }
}
