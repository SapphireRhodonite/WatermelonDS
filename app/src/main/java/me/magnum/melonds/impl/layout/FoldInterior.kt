package me.magnum.melonds.impl.layout

internal fun isFoldInterior(internal: Boolean, crossingFold: Boolean, foldCapable: Boolean, shortestDisplayDp: Float): Boolean =
    internal && (crossingFold || (foldCapable && shortestDisplayDp >= 600f))
