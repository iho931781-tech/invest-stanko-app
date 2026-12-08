package com.example.investstanko

import android.text.Html
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Cat(val id: Int, val name: String, val count: Int)
data class Product(val id: Int, val name: String, val price: String?, val image: String?, val link: String)

object Api {
    private const val BASE = "https://investstanko.ru/wp-json/wc/store/v1"

    private fun get(path: String): String {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "InvestStankoApp/1.1")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    private fun clean(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().trim()

    fun categories(): List<Cat> {
        val a = JSONArray(get("/products/categories?per_page=100&hide_empty=true"))
        return (0 until a.length()).map { a.getJSONObject(it) }
            .filter { it.optInt("parent") == 0 }
            .map { Cat(it.getInt("id"), clean(it.getString("name")), it.optInt("count")) }
    }

    fun products(categoryId: Int, query: String, page: Int): List<Product> {
        val q = if (categoryId > 0) "&category=$categoryId" else "&search=" + URLEncoder.encode(query, "UTF-8")
        val a = JSONArray(get("/products?per_page=20&page=$page$q"))
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            val prices = o.optJSONObject("prices")
            val minor = prices?.optInt("currency_minor_unit", 2) ?: 2
            val raw = prices?.optString("price")?.toLongOrNull() ?: 0L
            var div = 1L
            repeat(minor) { div *= 10 }
            val price = if (raw > 0) "${raw / div} ${prices?.optString("currency_symbol").orEmpty()}" else null
            val imgs = o.optJSONArray("images")
            val img = if (imgs != null && imgs.length() > 0) imgs.getJSONObject(0).optString("src") else null
            Product(o.getInt("id"), clean(o.getString("name")), price, img, o.optString("permalink"))
        }
    }
}
