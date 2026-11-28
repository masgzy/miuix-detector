package io.github.masgzy.miuixdetector.engine

/**
 * Signature database for detecting the miuix Compose UI library
 * (https://github.com/compose-miuix-ui/miuix) inside installed APKs.
 *
 * Every signature below is a byte pattern intrinsic to the *library itself* — class
 * descriptors, Kotlin metadata strings, navigation metadata keys and AGSL shader cache
 * keys. No target application package name is ever hardcoded, which is also why this
 * detector finds itself: it bundles miuix, so its own APK matches the very same
 * signatures through the exact same code path.
 *
 * Signature tiers:
 *  - CONFIRMED: library-intrinsic. Only a build that actually contains miuix code can
 *    produce these bytes. R8 obfuscation renames classes but keeps string *values*, so
 *    the navigation and shader keys survive minified builds in the wild.
 *  - SUSPECTED: contextual. Generic "miuix" fragments or repo URL references — strong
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

    /** miuix-blur/material shader cache keys: `MiBlendModesStd/Ext/StdRamp/ExtRamp`. */
    const val ID_BLEND_SHADER = "blend_shader_keys"

    /** miuix-glass/material glass shader keys: `MiuixGlass*`. */
    const val ID_GLASS_SHADER = "glass_shader_keys"

    /** miuix-material edge stroke shader key: `MiuixEdgeStroke`. */
    const val ID_EDGE_STROKE = "edge_stroke_shader"

    // --- suspected tier: contextual ------------------------------------------------------

    /** Reference to the library repository URL in app strings. */
    const val ID_REPO_URL = "repo_url"

    /** Case-tolerant miuix fragments (`iuix`/`ukong`), e.g. app-internal "Miuix" identifiers. */
    const val ID_GENERIC = "generic_strings"

    val CONFIRMED_IDS = setOf(
        ID_DEX_DESCRIPTOR,
        ID_PKG_SLASHED,
        ID_PKG_DOTTED,
        ID_NAV_KEYS,
        ID_BLEND_SHADER,
        ID_GLASS_SHADER,
        ID_EDGE_STROKE,
    )

    /** Display order (confirmed first, then suspected). */
    private val ORDER = listOf(
        ID_DEX_DESCRIPTOR, ID_PKG_SLASHED, ID_PKG_DOTTED, ID_NAV_KEYS,
        ID_BLEND_SHADER, ID_GLASS_SHADER, ID_EDGE_STROKE, ID_REPO_URL, ID_GENERIC,
    )

    fun rank(id: String): Int = ORDER.indexOf(id).let { if (it < 0) ORDER.size else it }
}
