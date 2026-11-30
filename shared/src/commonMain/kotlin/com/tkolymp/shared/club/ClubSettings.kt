package com.tkolymp.shared.club

import com.tkolymp.shared.Logger
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.sync.OfflineKeys
import com.tkolymp.shared.utils.bool
import com.tkolymp.shared.utils.stripTitles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Presentation settings the club configures on the web. The accents are 12-step scales of opaque ARGB
 * colours (background … text), null when the club has none or they can't be read.
 */
data class ClubSettingsData(
    val accentLight: List<Long>? = null,
    val accentDark: List<Long>? = null,
    val enableRegistration: Boolean = false,
    val useTrainerInitials: Boolean = false,
)

object ClubSettings {
    private val _state = MutableStateFlow(ClubSettingsData())
    val state: StateFlow<ClubSettingsData> = _state.asStateFlow()

    /** Applies the stored settings, then the current ones. Failures keep what is already applied. */
    suspend fun refresh(
        client: IGraphQlClient = ServiceLocator.graphQlClient,
        storage: OfflineDataStorage = ServiceLocator.offlineDataStorage,
    ) {
        try {
            storage.load(OfflineKeys.CLUB_SETTINGS)?.takeIf { it.isNotBlank() }?.let { raw ->
                (AppJson.parseToJsonElement(raw) as? JsonObject)?.let { _state.value = parse(it) }
            }
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("ClubSettings", "stored settings unreadable: ${ex.message}")
        }
        try {
            val data = (client.post(GraphQlOperations.ClubSettings, null) as? JsonObject)?.get("data") as? JsonObject
            val tenant = data?.get("getCurrentTenant") as? JsonObject ?: return
            _state.value = parse(tenant)
            storage.save(OfflineKeys.CLUB_SETTINGS, tenant.toString())
        } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.d("ClubSettings", "refresh failed: ${ex.message}")
        }
    }

    internal fun parse(tenant: JsonObject) = ClubSettingsData(
        accentLight = parseScale(tenant["accentLight"] as? JsonArray),
        accentDark = parseScale(tenant["accentDark"] as? JsonArray),
        enableRegistration = tenant.bool("enableRegistration") ?: false,
        useTrainerInitials = tenant.bool("useTrainerInitials") ?: false,
    )

    private fun parseScale(values: JsonArray?): List<Long>? =
        values?.mapNotNull { v -> (v as? JsonPrimitive)?.contentOrNull?.let(::parseHsl) }?.takeIf { it.size == SCALE_STEPS }

    private val HSL = Regex("""hsl\(\s*(-?[\d.]+)(?:deg)?[\s,]+([\d.]+)%[\s,]+([\d.]+)%\s*\)""")

    /** `hsl(352deg 86% 51%)` as 0xFFRRGGBB. */
    internal fun parseHsl(text: String): Long? {
        val (hRaw, sRaw, lRaw) = HSL.matchEntire(text.trim())?.destructured ?: return null
        val h = ((hRaw.toDoubleOrNull() ?: return null) % 360 + 360) % 360
        val s = (sRaw.toDoubleOrNull() ?: return null).coerceIn(0.0, 100.0) / 100
        val l = (lRaw.toDoubleOrNull() ?: return null).coerceIn(0.0, 100.0) / 100
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs((h / 60) % 2 - 1))
        val m = l - c / 2
        val (r, g, b) = when ((h / 60).toInt()) {
            0 -> Triple(c, x, 0.0)
            1 -> Triple(x, c, 0.0)
            2 -> Triple(0.0, c, x)
            3 -> Triple(0.0, x, c)
            4 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        fun ch(v: Double) = ((v + m) * 255).roundToInt().coerceIn(0, 255).toLong()
        return 0xFF000000L or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    private const val SCALE_STEPS = 12
}

/** "Mgr. Jan Novák" → "JN"; blank names stay as they are. */
fun trainerInitials(name: String): String =
    stripTitles(name).split(' ', '-').mapNotNull { it.firstOrNull { c -> c.isLetter() }?.uppercaseChar() }
        .joinToString("").ifEmpty { name }
