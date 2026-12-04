package com.qalam.privatejournal

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

internal interface AtmosphericMist {
    fun brush(width: Float, height: Float, phase: Float, color: Color): Brush

    companion object {
        fun available(): AtmosphericMist? = if (Build.VERSION.SDK_INT < 33) null else runCatching { ShaderMist() }.getOrNull()
    }
}

@RequiresApi(33)
private class ShaderMist : AtmosphericMist {
    private val shader = RuntimeShader("""
        uniform float2 extent;
        uniform float phase;
        uniform float3 tint;

        half4 main(float2 position) {
            float2 uv = position / max(extent, float2(1.0));
            float distance = length((uv - float2(0.54 + phase * 0.14, 0.43)) * float2(1.15, 4.0));
            float band = (1.0 - smoothstep(0.04, 0.69, distance)) *
                         (0.68 + 0.32 * sin(4.0 * uv.x + 1.3 * phase));
            float alpha = band * 0.18;
            return half4(tint * alpha, alpha);
        }
    """.trimIndent())
    private val output = ShaderBrush(shader)

    override fun brush(width: Float, height: Float, phase: Float, color: Color): Brush {
        shader.setFloatUniform("extent", width, height)
        shader.setFloatUniform("phase", phase)
        shader.setFloatUniform("tint", color.red, color.green, color.blue)
        return output
    }
}
