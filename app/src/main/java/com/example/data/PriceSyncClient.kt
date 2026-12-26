package com.example.data

import androidx.core.text.HtmlCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class ScrapedCatalogItem(
    val id: String,
    val title: String,
    val type: ItemType,
    val era: String,
    val year: String,
    val signatureOrModel: String,
    val thumbnailKey: String,
    val thumbnailUrl: String,
    val sourceUrl: String,
    val latestPriceToman: Long,
    val syncStatus: ItemSyncStatus,
    val reviewReason: String,
)

data class LiveCrawlResult(
    val items: List<ScrapedCatalogItem>,
    val pagesFetched: Int,
    val errorCount: Int,
    val firstError: String,
    val completedAllPages: Boolean,
    val wasCancelled: Boolean,
)

class PriceSyncClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(22, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val allowedHosts = setOf(
        "iranantiq.com",
        "www.iranantiq.com",
        "s.iranantiq.com",
        "iranantique.com",
        "www.iranantique.com",
    )

    private val categories = listOf(
        Triple("/collection/coin", ItemType.COIN, "سکه‌های ایرانی"),
        Triple("/collection/gold-coin", ItemType.COIN, "سکه‌های طلا"),
        Triple("/collection/banknote", ItemType.BANKNOTE, "اسکناس‌های ایرانی"),
        Triple("/collection/banknote/pishe-vary", ItemType.BANKNOTE, "اسکناس‌های آذربایجان (پیشه‌وری)"),
    )

    // Foreign items are always excluded from Iranian coin/banknote scope.
    private val alwaysExcludeKeywords = listOf(
        "foreign-coin", "foreign-banknote", "خارجی",
        "/commemorative-medal/", "/token/", "/shabash/", "/stamp/",
    )

    // Only applied during free-text site search (never inside dedicated coin/banknote categories,
    // because real coins/banknotes are often sold inside a "کپسول" (capsule) or "هولدر" (holder)!).
    private val searchExcludeKeywords = listOf(
        "تمبر", "مدال", "ژتون", "شاباش", "تابلو", "ظرف", "قلیان", "ساعت",
        "آلبوم", "کتاب راهنما", "کارت‌پستال", "فندک", "انگشتر",
        "stamp", "medal", "token", "album", "foreign",
    )

    private val banknoteHints = listOf(
        "اسکناس", "بانک ملی", "بانک مرکزی", "بانک شاهنشاهی", "پیشه‌وری", "پیشه وری",
        "banknote", "/banknote",
    )
    private val coinHints = listOf(
        "سکه", "پهلوی", "دینار", "شاهی", "قران", "اشرفی", "ریال", "تومان",
        "coin", "/coin", "/gold-coin", "dinar", "rial", "shahi", "qiran", "pahlavi",
    )

    private val cardSplitRegex = Regex("""class=["'][^"']*\bgrid-list__item(?![-_a-zA-Z0-9])[^"']*["']""")
    private val hrefPattern = Pattern.compile("href\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    private val imgSrcPattern = Pattern.compile("(?:data-src|src)\\s*=\\s*[\"'](https?://[^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    private val imgAltPattern = Pattern.compile("alt\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    private val imgTitlePattern = Pattern.compile("title\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    private val codePattern = Pattern.compile("<code[^>]*>\\s*([0-9۰-۹]+)\\s*</code>", Pattern.CASE_INSENSITIVE)
    private val productTitleLinkPattern = Pattern.compile(
        "<a[^>]*class\\s*=\\s*[\"'][^\"']*product-title[^\"']*[\"'][^>]*>(.*?)</a>",
        Pattern.CASE_INSENSITIVE or Pattern.DOTALL,
    )
    private val priceNumPattern = Pattern.compile(
        "class\\s*=\\s*[\"'][^\"']*price-num[^\"']*[\"'][^>]*>\\s*([0-9,٬۰-۹]+)",
        Pattern.CASE_INSENSITIVE,
    )
    private val discountedPriceIdPattern = Pattern.compile(
        "id\\s*=\\s*[\"']sec_discounted_price_[^\"']*[\"'][^>]*>\\s*([0-9,٬۰-۹]+)",
        Pattern.CASE_INSENSITIVE,
    )
    private val yearPattern = Pattern.compile("\\b(1[234]\\d{2})\\b")
    private val parenPattern = Pattern.compile("\\(([^)]+)\\)")
    private val gradePattern = Pattern.compile(
        "\\b((?:UNC|MS|AU|XF|EF|VF|F|VG|G|PR|PF)\\s*\\d{2})\\b",
        Pattern.CASE_INSENSITIVE,
    )
    private val urlIdPattern = Pattern.compile("/(\\d{4,})-")

    /**
     * Fetches Iranian coins, gold coins, and banknotes (both in-stock AND sold-out/unavailable)
     * directly from iranantiq.com CS-Cart pages. Calls [onPageBatch] progressively per page.
     */
    suspend fun fetchFullLiveCatalog(
        maxPagesPerCategory: Int = 3,
        isFullArchive: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (String) -> Unit = {},
        onPageBatch: suspend (List<ScrapedCatalogItem>) -> Unit = {},
    ): LiveCrawlResult {
        val baseUrl = "https://iranantiq.com"
        val itemsById = linkedMapOf<String, ScrapedCatalogItem>()
        var pagesFetched = 0
        var errorCount = 0
        var firstError = ""
        var reachedNaturalEndForAll = true
        var cancelled = false

        outer@ for ((path, itemType, labelFa) in categories) {
            var currentUrl: String? = baseUrl + path
            var pageNum = 0
            val seenPageUrls = mutableSetOf<String>()

            while (currentUrl != null && pageNum < maxPagesPerCategory) {
                if (isCancelled()) {
                    cancelled = true
                    break@outer
                }
                if (!seenPageUrls.add(currentUrl)) break

                pageNum++
                val pageDisplay = if (isFullArchive) {
                    "در حال دریافت کامل $labelFa • صفحه ${PersianFormatters.toPersianDigits(pageNum)} (${PersianFormatters.toPersianDigits(itemsById.size)} مورد ذخیره شد)…"
                } else {
                    "در حال دریافت $labelFa • صفحه ${PersianFormatters.toPersianDigits(pageNum)} از ${PersianFormatters.toPersianDigits(maxPagesPerCategory)}…"
                }
                onProgress(pageDisplay)

                val pageHtml = fetchHtml(currentUrl)
                if (pageHtml.first == null) {
                    errorCount++
                    reachedNaturalEndForAll = false
                    if (firstError.isEmpty()) firstError = pageHtml.second
                    break
                }

                pagesFetched++
                val html = pageHtml.first!!
                val parsed = parseCsCartCategoryPage(
                    html = html,
                    currentUrl = currentUrl,
                    baseUrl = baseUrl,
                    categoryType = itemType,
                    inferTypeFromTitle = false,
                )
                if (parsed.isNotEmpty()) {
                    for (item in parsed) {
                        itemsById[item.id] = item
                    }
                    onPageBatch(parsed)
                }

                val nextUrl = findNextPageUrl(html, currentUrl, baseUrl, pageNum)
                if (nextUrl != null && pageNum >= maxPagesPerCategory) {
                    reachedNaturalEndForAll = false
                }
                currentUrl = if (parsed.isEmpty()) null else nextUrl
                if (currentUrl != null && pageNum < maxPagesPerCategory) {
                    runCatching { Thread.sleep(250L) }
                }
            }
        }

        return LiveCrawlResult(
            items = itemsById.values.toList(),
            pagesFetched = pagesFetched,
            errorCount = errorCount,
            firstError = firstError,
            completedAllPages = isFullArchive && reachedNaturalEndForAll && errorCount == 0 && !cancelled,
            wasCancelled = cancelled,
        )
    }

    /**
     * Searches the entire live iranantiq.com archive (including out-of-stock/sold-out items)
     * strictly filtering results to Iranian coins and banknotes.
     */
    fun searchArchiveOnSite(query: String, maxPages: Int = 5): LiveCrawlResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return LiveCrawlResult(emptyList(), 0, 0, "", completedAllPages = true, wasCancelled = false)
        }
        val baseUrl = "https://iranantiq.com"
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        var currentUrl: String? =
            "$baseUrl/?subcats=Y&pcode_from_q=Y&pshort=Y&pfull=Y&pname=Y&pkeywords=Y&search_performed=Y&q=$encoded&dispatch=products.search"

        val itemsById = linkedMapOf<String, ScrapedCatalogItem>()
        var pagesFetched = 0
        var errorCount = 0
        var firstError = ""
        val seenUrls = mutableSetOf<String>()

        var pageNum = 0
        while (currentUrl != null && pageNum < maxPages && seenUrls.add(currentUrl)) {
            pageNum++
            val res = fetchHtml(currentUrl)
            if (res.first == null) {
                errorCount++
                if (firstError.isEmpty()) firstError = res.second
                break
            }
            pagesFetched++
            val parsed = parseCsCartCategoryPage(
                html = res.first!!,
                currentUrl = currentUrl,
                baseUrl = baseUrl,
                categoryType = ItemType.COIN,
                inferTypeFromTitle = true,
            )
            for (item in parsed) {
                itemsById[item.id] = item
            }
            currentUrl = if (parsed.isEmpty()) null else findNextPageUrl(res.first!!, currentUrl, baseUrl, pageNum)
        }

        return LiveCrawlResult(
            items = itemsById.values.toList(),
            pagesFetched = pagesFetched,
            errorCount = errorCount,
            firstError = firstError,
            completedAllPages = false,
            wasCancelled = false,
        )
    }

    private fun fetchHtml(url: String): Pair<String?, String> {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null to "آدرس نامعتبر"
        val host = uri.host?.lowercase() ?: ""
        if (host !in allowedHosts) return null to "دامنه غیرمجاز"

        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.7")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) body to "" else null to "پاسخ خالی از سرور"
                } else {
                    null to "خطای سرور (کد ${response.code})"
                }
            }
        }.getOrElse { ex ->
            null to (ex.message ?: "خطای اتصال به اینترنت")
        }
    }

    internal fun parseCsCartCategoryPage(
        html: String,
        currentUrl: String,
        baseUrl: String,
        categoryType: ItemType,
        inferTypeFromTitle: Boolean,
    ): List<ScrapedCatalogItem> {
        val chunks = cardSplitRegex.split(html)
        if (chunks.size <= 1) return emptyList()

        val result = mutableListOf<ScrapedCatalogItem>()
        for (i in 1 until chunks.size) {
            val block = chunks[i].take(14_000)

            // Skip sidebar filter entries if any match accidentally
            if (block.contains("product-filters__")) continue

            val rawHref = findFirstGroup(hrefPattern, block) ?: continue
            val href = resolveUrl(baseUrl, unescapeHtml(rawHref))
            if (!isAllowedUrl(href)) continue
            if (href.contains("/blog/") || href.contains("/news/") || href.contains("/pages/") || href.contains("/announce/")) {
                continue
            }

            // Title: prefer explicit product-title text, fallback to img alt/title
            val titleRaw = findFirstGroup(productTitleLinkPattern, block)?.let { stripTags(it) }?.takeIf { it.isNotBlank() }
                ?: findFirstGroup(imgAltPattern, block)?.let { unescapeHtml(it) }?.takeIf { it.isNotBlank() }
                ?: findFirstGroup(imgTitlePattern, block)?.let { unescapeHtml(it) }?.takeIf { it.isNotBlank() }
                ?: continue
            val title = titleRaw.trim()
            if (title.isEmpty()) continue

            val lowerCheck = "$title $href".lowercase()
            if (alwaysExcludeKeywords.any { lowerCheck.contains(it) }) continue

            val resolvedType = if (inferTypeFromTitle) {
                if (searchExcludeKeywords.any { lowerCheck.contains(it) } &&
                    !lowerCheck.contains("اسکناس") && !lowerCheck.contains("سکه")
                ) {
                    continue
                }
                when {
                    banknoteHints.any { lowerCheck.contains(it) } -> ItemType.BANKNOTE
                    coinHints.any { lowerCheck.contains(it) } -> ItemType.COIN
                    else -> continue
                }
            } else {
                categoryType
            }

            val code = findFirstGroup(codePattern, block).orEmpty()
            val priceRaw = findFirstGroup(priceNumPattern, block)
                ?: findFirstGroup(discountedPriceIdPattern, block)
                ?: ""
            val priceToman = parsePriceToman(priceRaw, block)

            val isSoldOut = block.contains("ناموجود") || block.contains("فروخته شد") || block.contains("اتمام موجودی")

            val thumbRaw = findFirstGroup(imgSrcPattern, block)?.let { unescapeHtml(it) }.orEmpty()
            val thumbnailUrl = if (thumbRaw.startsWith("https://") && isAllowedUrl(thumbRaw)) thumbRaw else ""

            val stableId = makeStableId(code, href, resolvedType)
            val normTitle = PersianFormatters.normalizeDigitsToAscii(title)
            val year = findFirstGroup(yearPattern, normTitle).orEmpty()
            val era = detectEra(title)
            val sigOrModel = detectSignatureOrModel(title)
            val thumbKey = when {
                resolvedType == ItemType.BANKNOTE -> "banknote"
                title.contains("طلا") || currentUrl.contains("gold-coin") || title.contains("پهلوی") -> "coin_gold"
                else -> "coin_silver"
            }

            // Include BOTH in-stock AND sold-out/unavailable coins & banknotes
            val status = if (isSoldOut || priceToman == 0L) {
                ItemSyncStatus.UNAVAILABLE_NEEDS_REVIEW
            } else {
                ItemSyncStatus.AVAILABLE
            }
            val reason = when {
                isSoldOut -> "در سایت ناموجود یا فروخته شده است؛ این مورد همچنان در کاتالوگ و قابل جستجو است."
                priceToman == 0L -> "قیمت فعلی در سایت درج نشده است؛ آخرین قیمت معتبر حفظ شد."
                else -> ""
            }

            result.add(
                ScrapedCatalogItem(
                    id = stableId,
                    title = title,
                    type = resolvedType,
                    era = era,
                    year = year,
                    signatureOrModel = sigOrModel,
                    thumbnailKey = thumbKey,
                    thumbnailUrl = thumbnailUrl,
                    sourceUrl = href,
                    latestPriceToman = priceToman,
                    syncStatus = status,
                    reviewReason = reason,
                )
            )
        }
        return result
    }

    private fun findNextPageUrl(html: String, currentUrl: String, baseUrl: String, currentPage: Int): String? {
        val targetSuffix = "/page-${currentPage + 1}"
        val matcher = hrefPattern.matcher(html)
        while (matcher.find()) {
            val raw = unescapeHtml(matcher.group(1) ?: continue)
            val resolved = resolveUrl(baseUrl, raw)
            if (resolved.trimEnd('/').endsWith(targetSuffix) && isAllowedUrl(resolved) && resolved != currentUrl) {
                return resolved
            }
        }
        // Fallback: CS-Cart search pagination uses &page=2
        val targetQuery = "page=${currentPage + 1}"
        val qMatcher = hrefPattern.matcher(html)
        while (qMatcher.find()) {
            val raw = unescapeHtml(qMatcher.group(1) ?: continue)
            if (raw.contains(targetQuery) && raw.contains("products.search")) {
                val resolved = resolveUrl(baseUrl, raw)
                if (isAllowedUrl(resolved) && resolved != currentUrl) return resolved
            }
        }
        return null
    }

    private fun parsePriceToman(rawPrice: String, cardBlock: String): Long {
        if (rawPrice.isBlank()) return 0L
        val cleaned = PersianFormatters.normalizeDigitsToAscii(rawPrice)
            .replace(",", "")
            .replace("٬", "")
            .trim()
        val num = cleaned.toLongOrNull() ?: return 0L
        val looksRialOnly = (cardBlock.contains("ریال") || cardBlock.contains("ريال")) &&
            !cardBlock.contains("تومان") && !cardBlock.contains("تومن")
        val normalized = if (looksRialOnly) num / 10L else num
        return if (normalized >= 1_000L) normalized else 0L
    }

    private fun detectEra(title: String): String = when {
        listOf("قاجار", "ناصرالدین", "احمدشاه", "احمد شاه", "مظفرالدین", "محمدعلی شاه", "فتحعلی").any { title.contains(it) } -> "قاجار"
        listOf("پهلوی اول", "رضاشاه", "رضا شاه").any { title.contains(it) } -> "پهلوی اول"
        listOf("پهلوی دوم", "محمدرضاشاه", "محمدرضا شاه", "پهلوی", "آریامهر").any { title.contains(it) } -> "پهلوی دوم"
        listOf("جمهوری اسلامی", "امام", "نوربخش", "عادلی", "شیبانی", "مظاهری", "بهمنی", "حسینی", "سیف", "همتی").any { title.contains(it) } -> "جمهوری اسلامی"
        listOf("پیشه وری", "پیشه‌وری", "دمکرات").any { title.contains(it) } -> "پهلوی دوم (آذربایجان)"
        else -> "سایر دوره‌ها"
    }

    private fun detectSignatureOrModel(title: String): String {
        val parts = mutableListOf<String>()
        findFirstGroup(parenPattern, title)?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        findFirstGroup(gradePattern, title)?.uppercase()?.replace(" ", "")?.let { parts.add(it) }
        return parts.joinToString(" • ")
    }

    private fun makeStableId(code: String, url: String, type: ItemType): String {
        val prefix = if (type == ItemType.BANKNOTE) "note" else "coin"
        val digits = PersianFormatters.normalizeDigitsToAscii(code).trim()
        if (digits.isNotEmpty() && digits.all { it.isDigit() }) {
            return "${prefix}_$digits"
        }
        findFirstGroup(urlIdPattern, url)?.let { return "${prefix}_$it" }
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(url.toByteArray(Charsets.UTF_8))
            .take(5)
            .joinToString("") { "%02x".format(it) }
        return "${prefix}_$hash"
    }

    private fun resolveUrl(baseUrl: String, raw: String): String {
        return when {
            raw.startsWith("https://") || raw.startsWith("http://") -> raw
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> baseUrl.trimEnd('/') + raw
            else -> "$baseUrl/$raw"
        }
    }

    private fun isAllowedUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && host in allowedHosts
    }

    private fun findFirstGroup(pattern: Pattern, input: String): String? {
        val matcher = pattern.matcher(input)
        return if (matcher.find()) matcher.group(1) else null
    }

    private fun stripTags(html: String): String {
        return HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().replace('\u00A0', ' ').trim()
    }

    private fun unescapeHtml(raw: String): String {
        return HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}
