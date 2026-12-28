package org.telegram.messenger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalDataPolicyTest {
    @Test
    fun remoteIncomingDeleteKeepsLocalCopyButLocalDeleteDoesNot() {
        assertTrue(LocalDataPolicy.preserveIncomingCopy(42L, false, 7L, false))
        assertFalse(LocalDataPolicy.preserveIncomingCopy(42L, true, 7L, false))
        assertFalse(LocalDataPolicy.preserveIncomingCopy(42L, false, 7L, true))
    }

    @Test
    fun remoteTombstoneAndBurnRemainAddressable() {
        assertTrue(LocalDataPolicy.keepLocalArchiveEntry(false, LocalDataPolicy.TOMBSTONE_REMOTE_DELETED))
        assertTrue(LocalDataPolicy.keepLocalArchiveEntry(false, LocalDataPolicy.TOMBSTONE_BURNED))
        assertFalse(LocalDataPolicy.keepLocalArchiveEntry(false, 0))
    }

    @Test
    fun burnOnlyAppliesToEphemeralMedia() {
        assertTrue(LocalDataPolicy.canBurnMedia(true, false, 0))
        assertTrue(LocalDataPolicy.canBurnMedia(false, false, 10))
        assertFalse(LocalDataPolicy.canBurnMedia(false, false, 0))
    }

    @Test
    fun storyDownloadIsLocalEvenWhenPublisherDisallowsSaving() {
        assertTrue(LocalDataPolicy.canDownloadStoryLocally(true, true))
        assertFalse(LocalDataPolicy.canDownloadStoryLocally(false, true))
    }

    @Test
    fun menuChoosesFreeSideWithoutChangingTextBounds() {
        assertEquals(1, LocalDataPolicy.menuSide(400f, 80f, 180f, 160f, false))
        assertEquals(-1, LocalDataPolicy.menuSide(400f, 220f, 320f, 160f, false))
    }
}
