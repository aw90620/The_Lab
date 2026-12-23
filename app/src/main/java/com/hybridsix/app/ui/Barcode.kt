package com.hybridsix.app.ui

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.json.*

/** A product from Open Food Facts, per 100 g. */
data class ScannedFood(val name: String, val protein: Double, val carbs: Double, val fat: Double, val kcal: Int?, val servingText: String)

/** Looks a barcode up on Open Food Facts (open data, no key). Returns null when unknown or offline. Call off the main thread. */
/** Text search on Open Food Facts; results per 100 g. */
fun searchFoods(q: String): List<ScannedFood> = runCatching {
    val c = URL("https://world.openfoodfacts.org/cgi/search.pl?search_terms=${java.net.URLEncoder.encode(q, "UTF-8")}&search_simple=1&action=process&json=1&page_size=8&fields=product_name,brands,nutriments").openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "TheLab/1.0 (personal training app)")
    val j = Json { ignoreUnknownKeys = true }.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
    (j["products"]?.jsonArray ?: return emptyList()).mapNotNull { e -> val p = e.jsonObject; val n = p["nutriments"]?.jsonObject ?: return@mapNotNull null
        val name = p["product_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        if (n["proteins_100g"] == null) return@mapNotNull null
        fun d(k: String) = n[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val brand = p["brands"]?.jsonPrimitive?.contentOrNull?.split(",")?.firstOrNull()?.trim().orEmpty()
        ScannedFood(if (brand.isNotBlank() && !name.contains(brand, true)) "$brand $name" else name, d("proteins_100g"), d("carbohydrates_100g"), d("fat_100g"), n["energy-kcal_100g"]?.jsonPrimitive?.doubleOrNull?.toInt(), "100 g") }
}.getOrDefault(emptyList())

fun lookupBarcode(code: String): ScannedFood? = runCatching {
    val c = URL("https://world.openfoodfacts.org/api/v2/product/${code.trim()}.json?fields=product_name,brands,nutriments,serving_size").openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "TheWolf/1.0 (personal training app)")
    val text = c.inputStream.bufferedReader().readText()
    val j = Json { ignoreUnknownKeys = true }.parseToJsonElement(text).jsonObject
    if (j["status"]?.jsonPrimitive?.intOrNull != 1) return null
    val p = j["product"]!!.jsonObject; val n = p["nutriments"]?.jsonObject ?: return null
    fun d(k: String) = n[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
    val brand = p["brands"]?.jsonPrimitive?.contentOrNull?.split(",")?.firstOrNull()?.trim().orEmpty()
    val name = (p["product_name"]?.jsonPrimitive?.contentOrNull ?: return null).trim()
    ScannedFood(if (brand.isNotBlank() && !name.contains(brand, true)) "$brand $name" else name, d("proteins_100g"), d("carbohydrates_100g"), d("fat_100g"), n["energy-kcal_100g"]?.jsonPrimitive?.doubleOrNull?.toInt(), p["serving_size"]?.jsonPrimitive?.contentOrNull ?: "")
}.getOrNull()
