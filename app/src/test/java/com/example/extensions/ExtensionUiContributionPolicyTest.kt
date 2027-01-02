package com.example.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionUiContributionPolicyTest {

    private fun contribution(
        extensionId: String,
        id: String,
        mode: ExtensionUiContributionMode = ExtensionUiContributionMode.ADD,
        target: String? = null,
    ) = ExtensionUiContribution(
        extensionId = extensionId,
        contributionId = id,
        surfaceId = ExtensionUiSurfaces.MANGA_SAVE_ACTIONS,
        mode = mode,
        title = id,
        targetActionId = target,
    )

    @Test
    fun sameLocalContributionIdFromDifferentExtensionsDoesNotCollide() {
        val resolved = ExtensionUiContributionPolicy.resolve(
            listOf(
                contribution("translator-a@example", "translate"),
                contribution("translator-b@example", "translate"),
            ),
            ExtensionUiSurfaces.MANGA_SAVE_ACTIONS,
        )

        assertEquals(2, resolved.additions.size)
        assertEquals(2, resolved.additions.map { it.runtimeId }.distinct().size)
        assertTrue(resolved.replacements.isEmpty())
        assertTrue(resolved.replacementConflicts.isEmpty())
    }

    @Test
    fun oneExtensionCanReplaceAnExplicitlySupportedBuiltInSlot() {
        val replacement = contribution(
            extensionId = "scanner@example",
            id = "alternate-quick-scan",
            mode = ExtensionUiContributionMode.REPLACE,
            target = MangaSaveActionIds.QUICK_SCAN,
        )
        val resolved = ExtensionUiContributionPolicy.resolve(
            listOf(replacement),
            ExtensionUiSurfaces.MANGA_SAVE_ACTIONS,
        )

        assertEquals(replacement, resolved.replacements[MangaSaveActionIds.QUICK_SCAN])
        assertTrue(resolved.replacementConflicts.isEmpty())
    }

    @Test
    fun competingReplacementsAreReportedInsteadOfLastInstalledWinning() {
        val first = contribution(
            "translator-a@example",
            "replace-read-now",
            ExtensionUiContributionMode.REPLACE,
            MangaSaveActionIds.READ_NOW,
        )
        val second = contribution(
            "reader-b@example",
            "replace-read-now",
            ExtensionUiContributionMode.REPLACE,
            MangaSaveActionIds.READ_NOW,
        )
        val resolved = ExtensionUiContributionPolicy.resolve(
            listOf(second, first),
            ExtensionUiSurfaces.MANGA_SAVE_ACTIONS,
        )

        assertFalse(resolved.replacements.containsKey(MangaSaveActionIds.READ_NOW))
        assertEquals(2, resolved.replacementConflicts[MangaSaveActionIds.READ_NOW]?.size)
    }

    @Test
    fun unsupportedTargetsAndMalformedIdsAreRejected() {
        val unsupportedTarget = contribution(
            "translate@example",
            "replace-library",
            ExtensionUiContributionMode.REPLACE,
            "library_delete",
        )
        val invalidId = contribution(
            "translate@example",
            "../inject",
        )
        val resolved = ExtensionUiContributionPolicy.resolve(
            listOf(unsupportedTarget, invalidId),
            ExtensionUiSurfaces.MANGA_SAVE_ACTIONS,
        )

        assertTrue(resolved.additions.isEmpty())
        assertTrue(resolved.replacements.isEmpty())
        assertTrue(resolved.replacementConflicts.isEmpty())
    }
}
