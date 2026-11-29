package com.xc1.launcher

import android.graphics.drawable.Drawable

data class AppEntry(
    val label: String,
    val packageName: String,
    val icon: Drawable,
    val isGame: Boolean = false
)
