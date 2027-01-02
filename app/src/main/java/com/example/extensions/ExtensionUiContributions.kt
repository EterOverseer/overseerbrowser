package com.example.extensions

/**
 * Declarative UI contribution supplied by an installed Overseer-compatible XPI.
 *
 * Contributions are deliberately metadata-only: they can add a host button or
 * explicitly replace a supported action slot, but they do not receive arbitrary
 * native objects or execute Kotlin code in the Browser process.
 */
enum class ExtensionUiContributionMode(val manifestValue: String) {
    ADD("add"),
    REPLACE("replace");

    companion object {
        fun fromManifestValue(value: String?): ExtensionUiContributionMode? =
            entries.firstOrNull { it.manifestValue == value?.trim()?.lowercase() }
    }
}

data class ExtensionUiContribution(
    val extensionId: String,
    val contributionId: String,
    val surfaceId: String,
    val mode: ExtensionUiContributionMode,
    val title: String,
    val targetActionId: String? = null,
) {
    /** Globally unique key. Local IDs may safely repeat in other Extensions. */
    val runtimeId: String
        get() = "extension:$extensionId:$contributionId"
}

object ExtensionUiSurfaces {
    const val MANGA_SAVE_ACTIONS = "manga.save.actions"
}

object MangaSaveActionIds {
    const val QUICK_SCAN = "quick_scan"
    const val WHOLE_PAGE_SCAN = "whole_page_scan"
    const val READ_NOW = "read_now"
    const val PROCEED_TO_FORM = "proceed_to_form"

    val replaceable: Set<String> = setOf(
        QUICK_SCAN,
        WHOLE_PAGE_SCAN,
        READ_NOW,
        PROCEED_TO_FORM,
    )
}

data class ExtensionUiContributionResolution(
    val additions: List<ExtensionUiContribution>,
    /** Only unique, unambiguous replacements are activated. */
    val replacements: Map<String, ExtensionUiContribution>,
    /** Multiple replacements for one target are surfaced as choices, never last-wins. */
    val replacementConflicts: Map<String, List<ExtensionUiContribution>>,
)

object ExtensionUiContributionPolicy {
    private val safeId = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")
    private val safeExtensionId = Regex("^[A-Za-z0-9][A-Za-z0-9._@+_-]{0,199}$")

    fun resolve(
        contributions: List<ExtensionUiContribution>,
        surfaceId: String,
    ): ExtensionUiContributionResolution {
        val valid = contributions
            .asSequence()
            .filter { it.surfaceId == surfaceId && isValid(it) }
            .distinctBy { it.runtimeId }
            .sortedWith(compareBy<ExtensionUiContribution>({ it.extensionId.lowercase() }, { it.contributionId.lowercase() }))
            .toList()

        val additions = valid.filter { it.mode == ExtensionUiContributionMode.ADD }
        val groups = valid
            .filter { it.mode == ExtensionUiContributionMode.REPLACE }
            .groupBy { it.targetActionId.orEmpty() }

        val replacements = groups
            .filterValues { it.size == 1 }
            .mapValues { (_, values) -> values.single() }

        val conflicts = groups.filterValues { it.size > 1 }
        return ExtensionUiContributionResolution(
            additions = additions,
            replacements = replacements,
            replacementConflicts = conflicts,
        )
    }

    fun isValid(contribution: ExtensionUiContribution): Boolean {
        if (!safeExtensionId.matches(contribution.extensionId)) return false
        if (!safeId.matches(contribution.contributionId)) return false
        if (contribution.title.isBlank() || contribution.title.length > 80) return false
        if (!safeId.matches(contribution.surfaceId.replace('.', '-'))) return false
        return when (contribution.mode) {
            ExtensionUiContributionMode.ADD -> contribution.targetActionId == null
            ExtensionUiContributionMode.REPLACE -> contribution.targetActionId?.let { it in MangaSaveActionIds.replaceable } == true
        }
    }
}
