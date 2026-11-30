package io.github.sammynashed.emran.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Egypt's administrative divisions: governorate -> center (markaz / qism) -> village.
 *
 * One shared dataset, loaded once from `assets/egypt_governorates.json`
 * (27 governorates, 364 centers, 4,623 villages — Arabic Wikipedia, CAPMAS 2017
 * census based; see `~/workspace/egypt-admin-divisions/README.md`).
 *
 * The dataset carries names only, no coordinates. Coordinates come from the
 * platform Geocoder: a manual pick is forward-geocoded ("village، center،
 * governorate، مصر"), and a GPS fix keeps its own measured coordinates — the
 * dataset only supplies the *name* for them. When the geocoder cannot answer
 * (offline, or no geocoder on the device), a manual pick falls back to the
 * approximate centre of the governorate capital below, which moves prayer
 * times by seconds, not minutes.
 *
 * Known dataset gaps (do not "fix" by inventing names): مطروح is short on
 * villages (69/130), الدقهلية −40, البحيرة −38; a few newer marakiz have empty
 * village lists whose villages are listed under the parent markaz; and 164
 * centers are genuinely urban (Cairo's aqsam and the like) with no villages at
 * all — those are selectable as a center with no village step.
 */
data class EgyptGovernorate(val name: String, val centers: List<EgyptCenter>)

data class EgyptCenter(val name: String, val villages: List<String>)

/** A place picked from the hierarchy. Center and village are null when the pick stops higher up. */
data class EgyptSelection(
    val governorate: String,
    val center: String?,
    val village: String?,
) {
    /** "الخياطة، دمياط" — village, center, governorate, duplicates dropped. */
    fun displayName(): String =
        listOfNotNull(village, center, governorate).distinct().joinToString("، ")
}

object EgyptDivisions {

    private const val ASSET = "egypt_governorates.json"

    @Volatile
    private var cached: List<EgyptGovernorate>? = null

    /** The full hierarchy, parsed once and cached. Never throws; empty on any failure. */
    fun load(context: Context): List<EgyptGovernorate> {
        cached?.let { return it }
        val parsed = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val govs = root.optJSONArray("governorates") ?: JSONArray()
            List(govs.length()) { i ->
                val g = govs.getJSONObject(i)
                val centersArr = g.optJSONArray("centers") ?: JSONArray()
                EgyptGovernorate(
                    name = g.optString("name"),
                    centers = List(centersArr.length()) { j ->
                        val c = centersArr.getJSONObject(j)
                        val vArr = c.optJSONArray("villages") ?: JSONArray()
                        EgyptCenter(
                            name = c.optString("name"),
                            villages = List(vArr.length()) { k -> vArr.getString(k) },
                        )
                    },
                )
            }
        }.getOrElse { emptyList() }
        cached = parsed
        return parsed
    }

    /**
     * Arabic-name comparison: diacritics and tatweel off, alef forms unified,
     * ة -> ه, ى -> ي, administrative prefixes ("محافظة", "مركز", "قسم"...)
     * and the "ال" prefix stripped, punctuation and spaces dropped. Both sides
     * go through it, so "الخياطة" matches "الخياطه" and "محافظة دمياط" matches
     * "دمياط".
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = raw.replace(Regex("[ـًٌٍَُِّْٰ]"), "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي')
        s = s.trim()
        for (p in listOf("محافظة", "محافظه", "مركز", "قسم", "مدينة", "مدينه", "قرية", "قريه", "governorate", "district", "city", "village")) {
            if (s.startsWith(p, ignoreCase = true)) {
                s = s.substring(p.length).trim()
                break
            }
        }
        if (s.startsWith("ال")) s = s.substring(2)
        return s.replace(Regex("[^\\p{L}\\p{N}]"), "")
    }

    /**
     * Best-effort match of a reverse-geocoder address into the hierarchy.
     * Governorate from adminArea (falling back to subAdminArea / locality),
     * center from subAdminArea (falling back to locality), village from
     * locality (falling back to subAdminArea). A locality that *is* the center
     * (a center capital city) yields a center-level selection with no village.
     * Returns null when not even the governorate can be placed — the caller
     * then falls back to the geocoder's own locality string.
     */
    fun matchAddress(
        context: Context,
        adminArea: String?,
        subAdminArea: String?,
        locality: String?,
    ): EgyptSelection? {
        val govs = load(context)
        if (govs.isEmpty()) return null
        val gov = listOfNotNull(adminArea, subAdminArea, locality)
            .firstNotNullOfOrNull { part -> govs.find { normalize(it.name) == normalize(part) } }
            ?: return null
        val center = listOfNotNull(subAdminArea, locality)
            .firstNotNullOfOrNull { part -> gov.centers.find { normalize(it.name) == normalize(part) } }
            ?: return EgyptSelection(gov.name, null, null)
        val village = listOfNotNull(locality, subAdminArea)
            .firstNotNullOfOrNull { part ->
                if (normalize(part) == normalize(center.name)) null
                else center.villages.find { normalize(it) == normalize(part) }
            }
        return EgyptSelection(gov.name, center.name, village)
    }

    /**
     * Match a stored display name ("village، center، governorate") back into
     * the hierarchy, so the picker can open on the place the reader already
     * has. Best effort; null for world-city names ("Damietta, Egypt") and for
     * names the dataset does not contain.
     */
    fun matchDisplayName(context: Context, displayName: String): EgyptSelection? {
        val govs = load(context)
        val parts = displayName.split('،', ',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val gov = parts.firstNotNullOfOrNull { p -> govs.find { normalize(it.name) == normalize(p) } }
            ?: return null
        val center = parts.firstNotNullOfOrNull { p -> gov.centers.find { normalize(it.name) == normalize(p) } }
        val village = if (center != null) {
            parts.firstNotNullOfOrNull { p -> center.villages.find { normalize(it) == normalize(p) } }
        } else {
            null
        }
        return EgyptSelection(gov.name, center?.name, village)
    }

    /**
     * Flat village search across all governorates, for the picker's search box:
     * typing a village name finds it without drilling down first. Capped, so a
     * one-letter query cannot return thousands of rows.
     */
    fun searchVillages(context: Context, query: String, limit: Int = 40): List<EgyptSelection> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        val out = ArrayList<EgyptSelection>()
        for (g in load(context)) {
            for (c in g.centers) {
                for (v in c.villages) {
                    if (normalize(v).contains(q)) {
                        out += EgyptSelection(g.name, c.name, v)
                        if (out.size >= limit) return out
                    }
                }
            }
        }
        return out
    }

    /** The platform geocoder, asked in Arabic so its names match this dataset whatever the UI language is. */
    private fun geocodeArAddress(context: Context, lat: Double, lon: Double): Address? {
        if (!Geocoder.isPresent()) return null
        return try {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale("ar")).getFromLocation(lat, lon, 1)?.firstOrNull()
        } catch (e: Exception) {
            null
        }
    }

    /** Reverse-geocode a fix in Arabic and match it into the hierarchy. Null when it cannot be placed. */
    fun matchFromGeocoderAr(context: Context, lat: Double, lon: Double): EgyptSelection? {
        val a = geocodeArAddress(context, lat, lon) ?: return null
        return matchAddress(context, a.adminArea, a.subAdminArea, a.locality)
    }

    /** The Arabic geocoder's own words for a fix ("locality، subAdminArea، adminArea"), for when the dataset has no match. */
    fun geocodeArLabel(context: Context, lat: Double, lon: Double): String? {
        val a = geocodeArAddress(context, lat, lon) ?: return null
        return listOfNotNull(a.locality, a.subAdminArea, a.adminArea)
            .joinToString("، ").ifBlank { null }
    }

    /**
     * Coordinates for a manual pick: forward-geocode the full Arabic place name
     * first (the precise answer when the device is online), otherwise the
     * governorate capital below. Never null for a known governorate.
     */
    fun resolveCoordinates(context: Context, selection: EgyptSelection): Pair<Double, Double>? {
        val query = listOfNotNull(selection.village, selection.center, selection.governorate, "مصر")
            .joinToString("، ")
        if (Geocoder.isPresent()) {
            try {
                @Suppress("DEPRECATION")
                val r = Geocoder(context, Locale("ar")).getFromLocationName(query, 1)
                val first = r?.firstOrNull()
                if (first != null) return first.latitude to first.longitude
            } catch (e: Exception) {
                // Offline or no geocoder: fall through to the capital.
            }
        }
        return GOVERNORATE_CAPITALS[selection.governorate]
    }

    /**
     * Approximate centre of each governorate capital, offline fallback only.
     * City-centre coordinates, good to a few kilometres — that moves prayer
     * times by seconds. The forward geocoder above is the precise path
     * whenever the device is online.
     */
    private val GOVERNORATE_CAPITALS: Map<String, Pair<Double, Double>> = mapOf(
        "القاهرة" to (30.0444 to 31.2357),
        "الجيزة" to (30.0131 to 31.2089),
        "القليوبية" to (30.4635 to 31.1860), // بنها
        "الإسكندرية" to (31.2001 to 29.9187),
        "البحيرة" to (31.0341 to 30.4682), // دمنهور
        "مطروح" to (31.3543 to 27.2373), // مرسى مطروح
        "الدقهلية" to (31.0409 to 31.3785), // المنصورة
        "دمياط" to (31.4165 to 31.8133),
        "كفر الشيخ" to (31.1092 to 30.9431),
        "الغربية" to (30.7865 to 31.0004), // طنطا
        "المنوفية" to (30.5594 to 31.0106), // شبين الكوم
        "الشرقية" to (30.5877 to 31.5020), // الزقازيق
        "الإسماعيلية" to (30.5965 to 32.2715),
        "بورسعيد" to (31.2653 to 32.3019),
        "السويس" to (30.0626 to 32.5250),
        "الفيوم" to (29.3084 to 30.8428),
        "بني سويف" to (29.0661 to 31.0994),
        "المنيا" to (28.1099 to 30.7503),
        "أسيوط" to (27.1809 to 31.1837),
        "سوهاج" to (26.5560 to 31.6948),
        "قنا" to (26.1551 to 32.7160),
        "الأقصر" to (25.6872 to 32.6396),
        "أسوان" to (24.0889 to 32.8998),
        "البحر الأحمر" to (27.2579 to 33.8116), // الغردقة
        "الوادي الجديد" to (25.4500 to 30.5460), // الخارجة
        "شمال سيناء" to (31.1317 to 33.8039), // العريش
        "جنوب سيناء" to (28.2385 to 33.6195), // الطور
    )
}
