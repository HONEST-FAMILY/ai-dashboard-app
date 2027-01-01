package com.honestfamily.finder.ear

import ai.onnxruntime.OrtEnvironment

object Onnx {
    val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment().apply { setTelemetry(false) } }
}
