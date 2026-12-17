package com.speedyzyzz.auralis

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlinx.coroutines.isActive

private const val AURALIS_AGSL = """
uniform float2 u_resolution;
uniform float u_time;
uniform float u_grain;

float3 mod289_3(float3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
float2 mod289_2(float2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
float3 permute(float3 x) { return mod289_3(((x * 34.0) + 1.0) * x); }

float snoise(float2 v) {
    const float4 C = float4(0.211324865405187, 0.366025403784439, -0.577350269189626, 0.024390243902439);
    float2 i  = floor(v + dot(v, C.yy));
    float2 x0 = v - i + dot(i, C.xx);
    float2 i1 = (x0.x > x0.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);
    float4 x12 = x0.xyxy + C.xxzz;
    x12.xy -= i1;
    i = mod289_2(i);
    float3 p = permute(permute(i.y + float3(0.0, i1.y, 1.0)) + i.x + float3(0.0, i1.x, 1.0));
    float3 m = max(0.5 - float3(dot(x0, x0), dot(x12.xy, x12.xy), dot(x12.zw, x12.zw)), 0.0);
    m = m * m;
    m = m * m;
    float3 x = 2.0 * fract(p * C.www) - 1.0;
    float3 h = abs(x) - 0.5;
    float3 ox = floor(x + 0.5);
    float3 a0 = x - ox;
    m *= 1.79284291400159 - 0.85373472095314 * (a0 * a0 + h * h);
    float3 g;
    g.x  = a0.x  * x0.x  + h.x  * x0.y;
    g.yz = a0.yz * x12.xz + h.yz * x12.yw;
    return 130.0 * dot(m, g);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(u_resolution, float2(1.0, 1.0));
    float ratio = u_resolution.x / max(u_resolution.y, 1.0);
    float2 p = uv * float2(ratio, 1.0);
    float t = u_time * 0.2;

    float n1 = snoise(p * 0.5 + t);
    float n2 = snoise(p * 0.9 - t * 0.5 + n1);
    float light = pow(abs(n2), 2.5) * 0.5;

    float3 col = float3(0.02, 0.01, 0.01);
    float3 c0 = float3(0.937, 0.267, 0.267); // #ef4444
    float3 c1 = float3(0.863, 0.149, 0.149); // #dc2626

    col += c0 * smoothstep(0.1, 1.0, n1) * 0.5;
    col += c1 * light;

    float grain = fract(sin(dot(uv, float2(12.9898, 78.233))) * 43758.5453 + u_time);
    col += (grain - 0.5) * u_grain * 0.12;

    float dist = length(uv - float2(0.5, 0.5));
    col *= smoothstep(1.2, 0.2, dist);

    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

@Composable
fun AuralisShaderBackground(
    modifier: Modifier = Modifier,
    speed: Float = 0.3f,
    grain: Float = 0.6f
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(AURALIS_AGSL) }
        var timeSec by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(speed) {
            var startNanos = -1L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (startNanos < 0L) startNanos = frameNanos
                    timeSec = ((frameNanos - startNanos) / 1_000_000_000f) * speed
                }
            }
        }

        Canvas(modifier = modifier.background(Color(0xFF010103))) {
            shader.setFloatUniform("u_resolution", size.width, size.height)
            shader.setFloatUniform("u_time", timeSec)
            shader.setFloatUniform("u_grain", grain)
            drawRect(brush = ShaderBrush(shader))
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF450A0A),
                            Color(0xFF1A0404),
                            Color(0xFF010103)
                        ),
                        center = Offset(300f, 300f),
                        radius = 900f
                    )
                )
        )
    }
}
