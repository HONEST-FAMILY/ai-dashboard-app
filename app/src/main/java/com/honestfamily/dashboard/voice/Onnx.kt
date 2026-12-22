package com.honestfamily.dashboard.voice

import ai.onnxruntime.OrtEnvironment

object Onnx {
    val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment().apply { setTelemetry(false) } }
}
