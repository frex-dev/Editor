package com.projectmediapro.app.playback.effects

import com.projectmediapro.app.data.media.ProjectMediaStorage
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FrozenMatteStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun saveAndLoadMatte_roundTripsExact320x320Payload() {
        val storage = ProjectMediaStorage(tempFolder.newFolder("media"))
        val alpha = ByteArray(FrozenMatteStore.PAYLOAD_BYTES) { i -> (i and 0xFF).toByte() }

        val rel = FrozenMatteStore.saveMatte(storage, "proj_1", "clip_1", alpha)
        assertEquals("proj_1/clip_1_roto.zmat", rel)

        val resolved = storage.resolve(requireNotNull(rel))
        assertNotNull(resolved)
        assertEquals(FrozenMatteStore.TOTAL_FILE_BYTES, requireNotNull(resolved).length())

        val loaded = FrozenMatteStore.loadMatte(resolved.absolutePath)
        assertNotNull(loaded)
        assertArrayEquals(alpha, loaded)
    }

    @Test
    fun saveMatte_rejectsTraversalIdsAndWrongPayloadSize() {
        val storage = ProjectMediaStorage(tempFolder.newFolder("media2"))
        val alpha = ByteArray(FrozenMatteStore.PAYLOAD_BYTES)

        assertNull(FrozenMatteStore.saveMatte(storage, "../escape", "clip_1", alpha))
        assertNull(FrozenMatteStore.saveMatte(storage, "proj_1", "bad/id", alpha))
        assertNull(FrozenMatteStore.saveMatte(storage, "proj_1", "clip_1", ByteArray(100)))
    }

    @Test
    fun loadMatte_rejectsCorruptedMagicOrTruncatedFile() {
        val badFile = File(tempFolder.root, "corrupt.zmat")
        badFile.writeBytes(ByteArray(FrozenMatteStore.TOTAL_FILE_BYTES.toInt()) { 0 })
        assertNull(FrozenMatteStore.loadMatte(badFile.absolutePath))

        val shortFile = File(tempFolder.root, "short.zmat")
        shortFile.writeBytes(byteArrayOf('Z'.code.toByte(), 'M'.code.toByte(), 'A'.code.toByte(), 'T'.code.toByte()))
        assertNull(FrozenMatteStore.loadMatte(shortFile.absolutePath))
    }
}
