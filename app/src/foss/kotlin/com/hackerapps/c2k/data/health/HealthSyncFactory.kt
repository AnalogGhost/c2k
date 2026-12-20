package com.hackerapps.c2k.data.health

import android.content.Context

/** F-Droid builds have no health store integration. */
@Suppress("UNUSED_PARAMETER")
fun createHealthSync(context: Context): HealthSync = NoHealthSync
