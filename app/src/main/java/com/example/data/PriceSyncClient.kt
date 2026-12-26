package com.example.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

sealed class LiveCheckOutcome {
    data class PriceFound(val priceToman: Long) : LiveCheckOutcome()
    data class MissingOrUnavailable(val reason: String) : LiveCheckOutcome()
    data class NetworkError(val reason: String) : LiveCheckOutcome()
}

class PriceSyncClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val csCartPricePattern = Pattern.compile(
        "class=[\"'][^\"']*price-num[^\"']*[\"'][^>]*>\\s*([0-9,٬۰-۹]+)",
        Pattern.CASE_INSENSITIVE,
    )
    private val jsonLdPricePattern = Pattern.compile(
        "\"price\"\\s*:\\s*\"?([0-9,۰-۹]+)\"?",
        Pattern.CASE_INSENSITIVE,
    )
    private val metaPricePattern = Pattern.compile(
        "property=[\"']product:price:amount[\"'][^>]*content=[\"']([0-9,۰-۹]+)[\"']",
        Pattern.CASE_INSENSITIVE,
    )
    private val tomanPattern = Pattern.compile(
        "([0-9۰-۹]{1,3}(?:[,٬][0-9۰-۹]{3})+|[0-9۰-۹]{5,})\\s*(?:تومان|تومن|ريال|ریال)",
        Pattern.CASE_INSENSITIVE,
    )

    private val allowedHosts = setOf(
        "iranantiq.com",
        "www.iranantiq.com",
        "iranantique.com",
        "www.iranantique.com",
    )

    fun checkProductUrl(sourceUrl: String): LiveCheckOutcome {
        val uri = runCatching { URI(sourceUrl) }.getOrNull()
            ?: return LiveCheckOutcome.NetworkError("آدرس نامعتبر")

        val host = uri.host?.lowercase() ?: ""
        if (host !in allowedHosts) {
            return LiveCheckOutcome.NetworkError("دامنه غیرمجاز")
        }

        return runCatching {
            val request = Request.Builder()
                .url(sourceUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) GanjinehSekkeh/1.0 (+local-collector)"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 || response.code == 410 ->
                        LiveCheckOutcome.MissingOrUnavailable("صفحه محصول در سایت ایران آنتیک یافت نشد یا تغییر نام داده است (کد ${response.code}).")
                    response.code == 403 || response.code == 429 || response.code == 503 ->
                        LiveCheckOutcome.NetworkError("محدودیت دسترسی موقت سایت (کد ${response.code}) — لطفاً از اسکرپر روزانه استفاده کنید.")
                    !response.isSuccessful ->
                        LiveCheckOutcome.NetworkError("پاسخ ناموفق سرور (کد ${response.code})")
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val price = extractPriceToman(body)
                        if (price != null && price >= 1_000L) {
                            LiveCheckOutcome.PriceFound(price)
                        } else {
                            LiveCheckOutcome.MissingOrUnavailable("ساختار قیمت در صفحه تغییر کرده یا محصول ناموجود است.")
                        }
                    }
                }
            }
        }.getOrElse { ex ->
            LiveCheckOutcome.NetworkError(ex.message ?: "خطای اتصال به اینترنت")
        }
    }

    private fun extractPriceToman(html: String): Long? {
        if (html.isBlank()) return null

        val matchers = listOf(csCartPricePattern, metaPricePattern, jsonLdPricePattern, tomanPattern)
        for (pattern in matchers) {
            val matcher = pattern.matcher(html)
            if (matcher.find()) {
                val raw = matcher.group(1) ?: continue
                val ascii = PersianFormatters.normalizeDigitsToAscii(raw)
                    .replace(",", "")
                    .replace("٬", "")
                    .trim()
                val num = ascii.toLongOrNull() ?: continue
                // iranantiq.com CS-Cart displays prices in Toman; only convert IRR JSON-LD
                val normalized = if (pattern == jsonLdPricePattern && html.contains("\"priceCurrency\":\"IRR\"", ignoreCase = true)) {
                    num / 10L
                } else {
                    num
                }
                if (normalized >= 1_000L) return normalized
            }
        }
        return null
    }
}
