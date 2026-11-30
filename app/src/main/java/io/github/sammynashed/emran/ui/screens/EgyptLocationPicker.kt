package io.github.sammynashed.emran.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sammynashed.emran.data.EgyptDivisions
import io.github.sammynashed.emran.data.EgyptGovernorate
import io.github.sammynashed.emran.data.EgyptSelection
import io.github.sammynashed.emran.data.LocationPreset
import io.github.sammynashed.emran.ui.design.ChoiceRow
import io.github.sammynashed.emran.ui.design.GlassDialog
import io.github.sammynashed.emran.ui.design.LocalSky
import io.github.sammynashed.emran.ui.localization.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

/**
 * In-app location picker for Egypt: governorate -> center -> village, from the
 * single shared dataset in `assets/egypt_governorates.json`.
 *
 * - Drill down through all 27 governorates, 364 centers and 4,623 villages.
 * - Search at the governorate step also searches villages across the whole
 *   country, so a village name can be picked without drilling down first.
 * - A center with no villages (164 of them, genuinely urban — Cairo's aqsam
 *   and the like) is selectable itself: no dead-end village step.
 * - "حدّد موقعي تلقائياً" uses the same GPS acquisition and the same location
 *   permission the app already asks for ([GpsAcquisition], ACCESS_COARSE /
 *   ACCESS_FINE_LOCATION — no new permission). The fix is reverse-geocoded in
 *   Arabic and matched into the hierarchy, and the matching path is
 *   pre-selected; the fix's own coordinates are what get saved, so the place
 *   is exact even when the dataset has no name for it (e.g. a village the
 *   dataset is missing — the geocoder's own name is offered instead).
 * - A manual pick is forward-geocoded to coordinates; offline it falls back
 *   to the governorate capital (see [EgyptDivisions]).
 */
@Composable
fun EgyptLocationPickerDialog(
    ar: Boolean,
    lang: String,
    /** Place the reader already has, if it can be matched into the dataset — the picker opens on it. */
    preselect: EgyptSelection?,
    onPick: (LocationPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val sky = LocalSky.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val divisions by produceState<List<EgyptGovernorate>>(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) { EgyptDivisions.load(context) }
    }

    var govName by remember { mutableStateOf(preselect?.governorate) }
    var centerName by remember { mutableStateOf(preselect?.center) }
    var villageName by remember { mutableStateOf(preselect?.village) }
    var step by remember {
        mutableStateOf(
            when {
                preselect?.village != null -> 2
                preselect?.center != null -> 1
                else -> 0
            },
        )
    }
    var query by remember { mutableStateOf("") }

    val selectedGov = remember(divisions, govName) { divisions.find { it.name == govName } }
    val selectedCenter = remember(selectedGov, centerName) {
        selectedGov?.centers?.find { it.name == centerName }
    }

    // ---- GPS detection (same permission flow as CurrentLocationButton) ---------------------------
    val gps = remember { GpsAcquisition(context) }
    DisposableEffect(gps) { onDispose { gps.stop() } }
    var gpsError by remember { mutableStateOf<String?>(null) }
    var detected by remember { mutableStateOf<DetectedPlace?>(null) }
    val gpsBusy = gps.searching && gps.fix == null

    LaunchedEffect(gps.fix, gps.settled) {
        val f = gps.fix ?: return@LaunchedEffect
        if (!gps.settled) delay(REFINE_GRACE_MS)
        val best = gps.fix ?: f
        val (sel, label) = withContext(Dispatchers.IO) {
            val s = EgyptDivisions.matchFromGeocoderAr(context, best.latitude, best.longitude)
            val lbl = s?.displayName()
                ?: EgyptDivisions.geocodeArLabel(context, best.latitude, best.longitude)
                ?: String.format(Locale.US, "%.3f, %.3f", best.latitude, best.longitude)
            s to lbl
        }
        gps.stop()
        detected = DetectedPlace(sel, label, best.latitude, best.longitude)
        if (sel != null) {
            govName = sel.governorate
            centerName = sel.center
            villageName = sel.village
            step = when {
                sel.village != null -> 2
                sel.center != null -> 1
                else -> 0
            }
        }
    }

    LaunchedEffect(gps.searching) {
        if (!gps.searching) return@LaunchedEffect
        delay(GIVE_UP_MS)
        if (gps.fix == null) {
            gps.stop()
            gpsError = if (ar) {
                "تعذّر تحديد الموقع. جرّب في مكان مكشوف، أو اختر من القائمة."
            } else {
                "Couldn't find your location. Try somewhere more open, or pick from the list."
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            gpsError = null
            gps.start()
        } else {
            gpsError = if (ar) {
                "لم يُمنح إذن الموقع. يمكنك اختيار مكانك يدوياً من القائمة."
            } else {
                "Location permission denied. You can pick your place manually from the list instead."
            }
        }
    }

    fun startGps() {
        if (hasLocationPermission(context)) {
            gpsError = null
            gps.start()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ),
            )
        }
    }

    // ---- Manual pick: resolve coordinates, then hand over a preset ------------------------------
    var resolving by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    fun confirmSelection(sel: EgyptSelection) {
        if (resolving) return
        resolving = true
        resolveError = null
        scope.launch {
            val coords = withContext(Dispatchers.IO) { EgyptDivisions.resolveCoordinates(context, sel) }
            resolving = false
            if (coords == null) {
                resolveError = if (ar) "تعذّر تحديد إحداثيات هذا المكان." else "Couldn't find coordinates for this place."
                return@launch
            }
            onPick(LocationPreset(sel.displayName(), coords.first, coords.second, "Africa/Cairo"))
        }
    }

    fun goBack() {
        when (step) {
            2 -> { villageName = null; step = 1 }
            1 -> { centerName = null; villageName = null; step = 0 }
        }
        query = ""
    }

    BackHandler(enabled = step > 0) { goBack() }

    // ---- Filtered lists for the current step -----------------------------------------------------
    val qn = remember(query) { EgyptDivisions.normalize(query) }
    val shownGovs = remember(divisions, qn) {
        if (qn.isBlank()) divisions
        else divisions.filter { EgyptDivisions.normalize(it.name).contains(qn) }
    }
    val villageHits = remember(query) {
        if (query.isBlank()) emptyList() else EgyptDivisions.searchVillages(context, query)
    }
    val shownCenters = remember(selectedGov, qn) {
        val all = selectedGov?.centers ?: emptyList()
        if (qn.isBlank()) all else all.filter { EgyptDivisions.normalize(it.name).contains(qn) }
    }
    val shownVillages = remember(selectedCenter, qn) {
        val all = selectedCenter?.villages ?: emptyList()
        if (qn.isBlank()) all else all.filter { EgyptDivisions.normalize(it).contains(qn) }
    }

    val searchHint = when (step) {
        1 -> if (ar) "ابحث عن مركز…" else "Search a center…"
        2 -> if (ar) "ابحث عن قرية…" else "Search a village…"
        else -> if (ar) "ابحث عن محافظة أو قرية…" else "Search a governorate or village…"
    }
    val subtitle = when (step) {
        1 -> if (ar) "اختر مركزك في محافظة $govName" else "Pick your center in $govName"
        2 -> if (ar) "اختر قريتك في مركز $centerName" else "Pick your village in $centerName"
        else -> if (ar) "اختر محافظتك ثم مركزك ثم قريتك" else "Pick your governorate, then center, then village"
    }

    GlassDialog(
        onDismiss = onDismiss,
        title = if (ar) "موقعك في مصر" else "Your place in Egypt",
        subtitle = subtitle,
        dismissLabel = if (ar) "إغلاق" else "Close",
    ) {
        // GPS-detected place: tap to confirm it as-is (exact GPS coordinates).
        val det = detected
        if (det != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(sky.ink.copy(alpha = 0.12f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onPick(LocationPreset(det.label, det.lat, det.lon, TimeZone.getDefault().id))
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, tint = sky.ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(det.label, color = sky.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (ar) "موقعك الحالي — اضغط للتأكيد" else "Your current location — tap to confirm",
                        color = sky.inkSoft, fontSize = 12.sp,
                    )
                }
                Text(if (ar) "تأكيد" else "Confirm", color = sky.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            ChoiceRow(
                label = if (ar) "حدّد موقعي تلقائياً" else "Detect my location",
                selected = false,
                onClick = { if (!gpsBusy) startGps() },
                sublabel = when {
                    gpsBusy && ar -> "جارٍ تحديد موقعك…"
                    gpsBusy -> "Finding your location…"
                    ar -> "GPS — يحدد محافظتك ومركزك وقريتك"
                    else -> "GPS — finds your governorate, center and village"
                },
                leading = {
                    if (gpsBusy) {
                        CircularProgressIndicator(color = sky.ink, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = sky.ink, modifier = Modifier.size(20.dp))
                    }
                },
            )
        }
        gpsError?.let {
            Text(it, color = sky.inkSoft, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }

        if (step > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { goBack() }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = sky.ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    listOfNotNull(govName, if (step == 2) centerName else null).joinToString(" / "),
                    color = sky.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(searchHint, color = sky.inkSoft, fontSize = 15.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = sky.inkSoft) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = sky.ink.copy(alpha = 0.20f),
                unfocusedContainerColor = sky.ink.copy(alpha = 0.20f),
                focusedTextColor = sky.ink,
                unfocusedTextColor = sky.ink,
                cursorColor = sky.ink,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        if (resolving) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = sky.ink, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (ar) "جارٍ تحديد إحداثيات المكان…" else "Finding this place's coordinates…",
                    color = sky.inkSoft, fontSize = 13.sp,
                )
            }
        }
        resolveError?.let {
            Text(it, color = sky.inkSoft, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }

        when (step) {
            0 -> {
                if (shownGovs.isEmpty() && villageHits.isEmpty()) {
                    Text(
                        if (ar) "لا توجد نتائج" else "No matches",
                        color = sky.inkSoft, fontSize = 14.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                shownGovs.forEach { gov ->
                    ChoiceRow(
                        label = gov.name,
                        selected = gov.name == govName,
                        onClick = {
                            govName = gov.name
                            centerName = null
                            villageName = null
                            query = ""
                            step = 1
                        },
                        sublabel = if (ar) "${gov.centers.size} مركز" else "${gov.centers.size} centers",
                        leading = {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = sky.inkSoft, modifier = Modifier.size(18.dp))
                        },
                    )
                }
                if (villageHits.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (ar) "قرى مطابقة" else "Matching villages",
                        color = sky.inkSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    villageHits.forEach { hit ->
                        ChoiceRow(
                            label = hit.village ?: "",
                            selected = false,
                            onClick = { confirmSelection(hit) },
                            sublabel = "مركز ${hit.center}، ${hit.governorate}",
                        )
                    }
                }
            }
            1 -> {
                val gov = selectedGov
                if (gov == null || shownCenters.isEmpty()) {
                    Text(
                        if (ar) "لا توجد نتائج" else "No matches",
                        color = sky.inkSoft, fontSize = 14.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                shownCenters.forEach { center ->
                    val empty = center.villages.isEmpty()
                    ChoiceRow(
                        label = center.name,
                        selected = center.name == centerName,
                        onClick = {
                            if (empty) {
                                // Urban center / qism with no villages: the center itself is the place.
                                confirmSelection(EgyptSelection(govName ?: "", center.name, null))
                            } else {
                                centerName = center.name
                                villageName = null
                                query = ""
                                step = 2
                            }
                        },
                        sublabel = if (empty) {
                            if (ar) "لا توجد قرى — اختر المركز" else "No villages — pick the center itself"
                        } else if (ar) {
                            "${center.villages.size} قرية"
                        } else {
                            "${center.villages.size} villages"
                        },
                    )
                }
            }
            else -> {
                val center = selectedCenter
                if (center == null || shownVillages.isEmpty()) {
                    Text(
                        if (ar) "لا توجد نتائج" else "No matches",
                        color = sky.inkSoft, fontSize = 14.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                if (center != null) {
                    // The center city itself, for readers who live in the markaz capital rather than a village.
                    ChoiceRow(
                        label = if (ar) "مدينة ${center.name} نفسها" else "${center.name} city itself",
                        selected = false,
                        onClick = { confirmSelection(EgyptSelection(govName ?: "", center.name, null)) },
                        sublabel = if (ar) "اختيار المركز بدون قرية" else "Pick the center with no village",
                    )
                }
                shownVillages.forEach { village ->
                    ChoiceRow(
                        label = village,
                        selected = village == villageName,
                        onClick = {
                            confirmSelection(EgyptSelection(govName ?: "", centerName, village))
                        },
                    )
                }
            }
        }
    }
}

/** A GPS fix with the name the geocoder gave it (dataset match, or the geocoder's own words). */
private data class DetectedPlace(
    val selection: EgyptSelection?,
    val label: String,
    val lat: Double,
    val lon: Double,
)

/** How long a loose fix is given to tighten before it is accepted anyway. Same value as CurrentLocationButton. */
private const val REFINE_GRACE_MS = 2_500L

/** How long to search before admitting the receiver cannot see the sky. Same value as CurrentLocationButton. */
private const val GIVE_UP_MS = 45_000L
