package com.honestfamily.finder

import android.content.Context
import android.content.SharedPreferences

object Shelf {
    fun of(context: Context): SharedPreferences =
        context.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences("finder", Context.MODE_PRIVATE)
}
