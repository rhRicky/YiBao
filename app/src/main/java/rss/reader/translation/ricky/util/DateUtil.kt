package rss.reader.translation.ricky.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** feed 日期解析（RFC822 / ISO8601 / 常见本地格式）与展示格式化。 */
object DateUtil {

    private val cnFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE)
    private val cnShortFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE)

    fun parse(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val s = text.trim()
        // 1) RFC 1123（RSS pubDate: "Wed, 18 Dec 2026 08:00:00 GMT"）
        try {
            return java.time.ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        // 2) ISO 带偏移（"2026-12-18T08:00:00+08:00"）
        try {
            return OffsetDateTime.parse(s).toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        // 3) ISO 无偏移（"2026-12-18T08:00:00"）
        try {
            return LocalDateTime.parse(s.replace(' ', 'T'))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        return 0L
    }

    fun format(ts: Long): String {
        if (ts <= 0L) return ""
        val zdt = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
        return cnFormatter.format(zdt)
    }

    /** 24 小时内显示相对时间，否则显示" M月d日 HH:mm"。 */
    fun formatRelative(ts: Long): String {
        if (ts <= 0L) return ""
        val now = System.currentTimeMillis()
        val diffMin = (now - ts) / 60_000L
        return when {
            diffMin < 1 -> "刚刚"
            diffMin < 60 -> "${diffMin}分钟前"
            diffMin < 60 * 24 -> "${diffMin / 60}小时前"
            else -> {
                val zdt = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
                cnShortFormatter.format(zdt)
            }
        }
    }

    private val weekNames = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")

    /** 报头日期行：2026年12月18日 · 星期五 */
    fun mastheadDateLine(): String {
        val now = java.time.LocalDate.now()
        val week = weekNames[now.dayOfWeek.value % 7]
        return "${now.year}年${now.monthValue}月${now.dayOfMonth}日 · $week"
    }

    @Suppress("unused")
    private fun dayIndex(dow: DayOfWeek): Int = dow.value % 7
}
