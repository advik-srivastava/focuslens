package com.crazifiedstudios.focuslens.system

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

object Opener {
    /** Opens the first page this phone has. Brands move or remove some of them. */
    fun Context.open(intents: List<Intent>): Boolean = intents.any {
        try {
            startActivity(it)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
