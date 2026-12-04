package io.github.masgzy.miuixdetector.engine

/**
 * Signature database for detecting the miuix Compose UI library
 * (https://github.com/compose-miuix-ui/miuix) inside installed APKs.
 *
 * Every signature below is a byte pattern intrinsic to the *library itself* — class
 * descriptors, Kotlin metadata strings, navigation metadata keys, AGSL shader cache
 * keys, the author reference and the Compose group keys in [ComposeKeys]. No target
 * application package name is ever hardcoded, which is also why this detector finds
 * itself: it bundles miuix, so its own APK matches the very same signatures through
 * the exact same code path.
 *
 * Signature tiers:
 *  - CONFIRMED: library-intrinsic. Only a build that actually contains miuix code can
 *    produce these bytes. R8 obfuscation renames classes but keeps string *values* and
 *    integer *literals*, so the navigation keys, shader keys and Compose group keys
 *    survive minified builds in the wild.
 *  - SUSPECTED: contextual. Repository URL references or the author handle — strong
 *    hints, but they can also come from app-authored strings.
 */
object Signatures {

    // --- confirmed tier: library-intrinsic ----------------------------------------------

    /** DEX class descriptors, e.g. `Ltop/yukonga/miuix/kmp/basic/Scaffold;`. */
    const val ID_DEX_DESCRIPTOR = "dex_descriptor"

    /** Package strings in slashed form (Compose source info), e.g. `top/yukonga/miuix/kmp/...`. */
    const val ID_PKG_SLASHED = "pkg_slashed"

    /** Package strings in dotted form (Kotlin @Metadata, e.g. `top.yukonga.miuix.kmp.basic.Scaffold`). */
    const val ID_PKG_DOTTED = "pkg_dotted"

    /** miuix-nav metadata keys: `top.yukonga.miuix.kmp.nav.{transition,swipeDismiss,blockInput,opaqueInput}`. */
    const val ID_NAV_KEYS = "nav_metadata_keys"

    /** Raw miuix-nav entry-store key: `miuix-nav-entry-stores:` — merged into [ID_NAV_KEYS] at collection. */
    const val ID_NAV_STORES_RAW = "nav_stores_raw"

    /** miuix-blur/material shader cache keys: `MiBlendModesStd/Ext/StdRamp/ExtRamp`. */
    const val ID_BLEND_SHADER = "blend_shader_keys"

    /** miuix-glass/material glass shader keys: `MiuixGlass*`. */
    const val ID_GLASS_SHADER = "glass_shader_keys"

    /** miuix-material edge stroke shader key: `MiuixEdgeStroke`. */
    const val ID_EDGE_STROKE = "edge_stroke_shader"

    /** Compose group-key literals of every miuix composable — immune to code obfuscation. */
    const val ID_COMPOSE_KEYS = "compose_group_keys"

    // --- suspected tier: contextual ------------------------------------------------------

    /** Reference to the library repository URL in app strings. */
    const val ID_REPO_URL = "repo_url"

    /** miuix author reference (YuKongA). */
    const val ID_AUTHOR_REF = "author_ref"

    /** Distinct Compose group keys required to confirm a hit on their own. */
    const val CONFIRM_KEY_THRESHOLD = 3

    /** Stricter threshold for large APKs, where incidental 4-byte collisions are more likely. */
    const val CONFIRM_KEY_THRESHOLD_SMALL = 2

    /** APKs at least this large use the stricter key threshold. 96 MiB. */
    const val SMALL_APP_BYTES = 100663296L

    val CONFIRMED_IDS = setOf(
        ID_DEX_DESCRIPTOR,
        ID_PKG_SLASHED,
        ID_PKG_DOTTED,
        ID_NAV_KEYS,
        ID_BLEND_SHADER,
        ID_GLASS_SHADER,
        ID_EDGE_STROKE,
        ID_COMPOSE_KEYS,
    )

    /** Confirmed tier minus the key category, which cannot confirm on its own. */
    val CONFIRMED_STRING_IDS = CONFIRMED_IDS - ID_COMPOSE_KEYS

    /** Display order (confirmed first, then suspected). */
    private val ORDER = listOf(
        ID_DEX_DESCRIPTOR, ID_PKG_SLASHED, ID_PKG_DOTTED, ID_NAV_KEYS,
        ID_BLEND_SHADER, ID_GLASS_SHADER, ID_EDGE_STROKE, ID_COMPOSE_KEYS,
        ID_REPO_URL, ID_AUTHOR_REF,
    )

    fun rank(id: String): Int = ORDER.indexOf(id).let { if (it < 0) ORDER.size else it }

    /**
     * CONFIRMED when any confirmed string pattern matched, or enough distinct Compose
     * group keys did (3 normally, 2 for APKs under 96 MiB, 1 when backed by another
     * confirmed hit). SUSPECTED when only contextual patterns matched.
     */
    fun confidenceOf(hits: List<io.github.masgzy.miuixdetector.data.SignatureHit>, bytesScanned: Long): io.github.masgzy.miuixdetector.data.Confidence {
        val hasConfirmedString = hits.any { it.signatureId in CONFIRMED_STRING_IDS }
        val keyTotal = hits.find { it.signatureId == ID_COMPOSE_KEYS }?.total ?: 0
        val keyConfirmed =
            keyTotal >= CONFIRM_KEY_THRESHOLD ||
                (keyTotal >= CONFIRM_KEY_THRESHOLD_SMALL && bytesScanned < SMALL_APP_BYTES) ||
                (keyTotal >= 1 && hasConfirmedString)
        return when {
            hasConfirmedString || keyConfirmed -> io.github.masgzy.miuixdetector.data.Confidence.CONFIRMED
            hits.isNotEmpty() -> io.github.masgzy.miuixdetector.data.Confidence.SUSPECTED
            else -> io.github.masgzy.miuixdetector.data.Confidence.NONE
        }
    }

    /** One needle for the [PatternAutomaton]: a byte pattern plus optional key metadata. */
    data class Pattern(val signatureId: String, val bytes: ByteArray, val keyName: String? = null) {
        override fun equals(other: Any?): Boolean =
            other is Pattern && other.signatureId == signatureId && other.bytes.contentEquals(bytes)
        override fun hashCode(): Int = signatureId.hashCode() * 31 + bytes.contentHashCode()
    }

    private fun str(s: String): ByteArray = s.toByteArray(Charsets.ISO_8859_1)

    private fun keyBytes(key: Int): ByteArray = byteArrayOf(
        (key and 0xFF).toByte(),
        (key shr 8 and 0xFF).toByte(),
        (key shr 16 and 0xFF).toByte(),
        (key shr 24 and 0xFF).toByte(),
    )

    val allPatterns: List<Pattern> by lazy {
        buildList {
            add(Pattern(ID_DEX_DESCRIPTOR, str("Ltop/yukonga/miuix/kmp/")))
            add(Pattern(ID_PKG_SLASHED, str("top/yukonga/miuix/kmp")))
            add(Pattern(ID_PKG_DOTTED, str("top.yukonga.miuix.kmp")))
            add(Pattern(ID_NAV_KEYS, str("top.yukonga.miuix.kmp.nav.")))
            add(Pattern(ID_NAV_STORES_RAW, str("miuix-nav-entry-stores:")))
            add(Pattern(ID_BLEND_SHADER, str("MiBlendModes")))
            add(Pattern(ID_GLASS_SHADER, str("MiuixGlass")))
            add(Pattern(ID_EDGE_STROKE, str("MiuixEdgeStroke")))
            add(Pattern(ID_REPO_URL, str("github.com/compose-miuix-ui/")))
            add(Pattern(ID_AUTHOR_REF, str("YuKongA")))
            ComposeKeys.ENTRIES.forEach { (name, key) ->
                add(Pattern(ID_COMPOSE_KEYS, keyBytes(key), name))
            }
        }
    }
}
