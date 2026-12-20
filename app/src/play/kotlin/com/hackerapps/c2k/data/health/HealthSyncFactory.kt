package com.hackerapps.c2k.data.health

import android.content.Context

/** Play builds write finished runs to Health Connect when the runner switches it on. */
fun createHealthSync(context: Context): HealthSync = HealthConnectSync(context.applicationContext)
