package rss.reader.translation.ricky.data.translate

import org.json.JSONArray

object TranslationPrompts {

    /** v1.0 固定：界面与目标语言均为简体中文。 */
    const val TARGET_LANGUAGE = "简体中文"

    fun system(): String =
        "你是一名专业笔译，负责把外文文章段落翻译成$TARGET_LANGUAGE。要求：\n" +
            "- 忠实原意，行文自然流畅，符合中文表达习惯；\n" +
            "- 术语、人名、地名采用通行译法；专有代码、变量名、命令、URL 保持原样；\n" +
            "- 数字与单位按中文规范处理；\n" +
            "- 只输出翻译结果，绝不输出解释、注释或原文。"

    fun user(context: String?, numberedParagraphs: List<String>): String {
        val sb = StringBuilder()
        if (!context.isNullOrBlank()) {
            sb.append("以下为前文参考，仅用于理解语境，不要翻译：\n")
            sb.append(context).append("\n\n")
        }
        sb.append("请逐段翻译以下 ").append(numberedParagraphs.size).append(" 个段落。")
        sb.append("只输出一个 JSON 字符串数组：数组长度必须等于 ").append(numberedParagraphs.size)
        sb.append("，第 i 个元素是第 i 段的译文。不要输出数组以外的任何内容。\n\n")
        numberedParagraphs.forEachIndexed { index, text ->
            sb.append(index + 1).append(". ").append(text).append('\n')
        }
        return sb.toString()
    }

    /**
     * 宽容地从模型输出中提取 JSON 字符串数组。
     * 兼容 ```json 围栏、前后夹杂说明文字等情况：取第一个 '[' 到最后一个 ']'。
     */
    fun extractStringArray(content: String): List<String>? {
        val start = content.indexOf('[')
        val end = content.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return try {
            val arr = JSONArray(content.substring(start, end + 1))
            if (arr.length() == 0) return null
            (0 until arr.length()).map { i -> arr.opt(i)?.toString().orEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
