package com.projectmediapro.app.editor

import com.projectmediapro.core.model.MorphMotionMode
import com.projectmediapro.core.model.MorphShapePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloraAssetsCatalogTest {

    @Test
    fun `grid layout uses 6 columns and 4 visible rows`() {
        assertEquals(6, FloraAssetsCatalog.GRID_COLUMNS)
        assertEquals(4, FloraAssetsCatalog.VISIBLE_ROWS)
    }

    @Test
    fun `Flora Assets is always folder 1 and Project Media is folder 2`() {
        val pinned = listOf(
            MediaFolderEntry("saf_2", "Screenshots", 5, MediaFolderKind.SAF_TREE),
            MediaFolderEntry("saf_1", "Camera", 12, MediaFolderKind.SAF_TREE),
            MediaFolderEntry("saf_3", "downloads", 3, MediaFolderKind.SAF_TREE),
        )
        val ordered = FloraAssetsCatalog.buildOrderedFolders(
            pinnedFolders = pinned,
            projectMediaCount = 4,
            floraItemCount = 20,
        )
        assertEquals(FloraAssetsCatalog.FOLDER_NAME, ordered[0].name)
        assertEquals(MediaFolderKind.FLORA_ASSETS, ordered[0].kind)
        assertEquals(FloraAssetsCatalog.PROJECT_MEDIA_FOLDER_NAME, ordered[1].name)
        assertEquals(MediaFolderKind.PROJECT_MEDIA, ordered[1].kind)
        assertEquals(listOf("Camera", "downloads", "Screenshots"), ordered.drop(2).map { it.name })
    }

    @Test
    fun `layer Flora Assets include transparent image, transparent editable shape, and solid editable shapes`() {
        val items = FloraAssetsCatalog.itemsFor(MediaBrowserMode.LAYER_MEDIA)
        assertEquals(FloraAssetItem.TransparentImage, items.first())

        val editableShapes = items.filterIsInstance<FloraAssetItem.EditableShape>()
        assertEquals(FloraAssetsCatalog.SOLID_COLOR_RECTANGLES.size + 1, editableShapes.size)

        val clearShape = editableShapes.first()
        assertTrue(clearShape.isTransparentPreview)
        assertEquals(MorphShapePreset.RECTANGLE, clearShape.config.startShape)
        assertEquals(MorphShapePreset.RECTANGLE, clearShape.config.endShape)
        assertEquals(MorphMotionMode.STATIC, clearShape.config.motionMode)
        assertEquals(0f, clearShape.config.fillOpacity, 0.0001f)

        val solidShapes = editableShapes.drop(1)
        assertTrue(solidShapes.all { it.config.startShape == MorphShapePreset.RECTANGLE })
        assertTrue(solidShapes.all { it.config.endShape == MorphShapePreset.RECTANGLE })
        assertTrue(solidShapes.all { it.config.fillOpacity == 1f })
        assertTrue(solidShapes.all { it.config.motionMode == MorphMotionMode.STATIC })
        assertEquals(FloraAssetItem.CustomShape, items.last())
    }

    @Test
    fun `main media Flora Assets include transparent image, solid color rects, and custom shape shortcut`() {
        val items = FloraAssetsCatalog.itemsFor(MediaBrowserMode.MAIN_MEDIA)
        assertEquals(FloraAssetItem.TransparentImage, items.first())
        val solidRects = items.filterIsInstance<FloraAssetItem.SolidColorRect>()
        assertEquals(FloraAssetsCatalog.SOLID_COLOR_RECTANGLES.size, solidRects.size)
        assertEquals(FloraAssetItem.CustomShape, items.last())
    }
}
