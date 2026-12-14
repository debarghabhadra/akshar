package com.aksharlens

import android.app.Application
import com.aksharlens.core.di.AppGraph

class AksharApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
