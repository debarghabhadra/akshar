package com.aksharlens.lens

import kotlinx.coroutines.flow.StateFlow

/** Implemented by the live engine: the phone's torch, offered when the page is too dark (RISKS R1). */
interface TorchControl {
    val torchAvailable: StateFlow<Boolean>
    val torchOn: StateFlow<Boolean>
    fun setTorch(on: Boolean)
}
