package me.magnum.melonds.ui.layouteditor

import android.graphics.Bitmap
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LayoutEditorPreviewStore @Inject constructor() {
    internal data class Frame(val top: Bitmap?, val bottom: Bitmap?)

    private var active: Pair<String, Frame>? = null

    @Synchronized
    internal fun retain(top: Bitmap?, bottom: Bitmap?): String? {
        if (top == null && bottom == null) return null
        val token = UUID.randomUUID().toString()
        active = token to Frame(top, bottom)
        return token
    }

    @Synchronized
    internal fun get(token: String?): Frame? = active?.takeIf { it.first == token }?.second

    @Synchronized
    internal fun release(token: String?) {
        if (active?.first == token) active = null
    }
}
