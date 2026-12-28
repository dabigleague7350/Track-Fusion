package com.biasnil.audioforge.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * Full-viewport ray-traced glass & chrome studio (Android 13+ AGSL RuntimeShader).
 * Renders a real atmospheric sky dome, wet-mirror tiled studio floor with caustics,
 * a refractive chromatic glass orb, mirror chrome sphere, glossy accent sphere, and
 * soft studio rim lighting — no floating lightbulb dot.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun RayTracedScene(
    shader: RuntimeShader,
    light: Boolean,
    accent: Color,
    strength: Float,
    quality: Int,
    modifier: Modifier,
) {
    val q = quality.coerceIn(0, 3)
    val scale = floatArrayOf(0.35f, 0.45f, 0.6f, 0.75f)[q]
    val animate = LocalBackdropAnimated.current
    var time by remember { mutableFloatStateOf(1.5f) }
    LaunchedEffect(animate) {
        var last = 0L
        while (animate) withFrameNanos { now ->
            if (last == 0L) last = now
            if (now - last >= 32_000_000L) {
                time += (now - last) / 1e9f
                last = now
            }
        }
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(
        modifier.layout { measurable, c ->
            val small = measurable.measure(
                Constraints.fixed((c.maxWidth * scale).toInt().coerceAtLeast(1), (c.maxHeight * scale).toInt().coerceAtLeast(1)),
            )
            layout(c.maxWidth, c.maxHeight) {
                small.placeWithLayer(0, 0) {
                    scaleX = 1f / scale
                    scaleY = 1f / scale
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
        },
    ) {
        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uAlpha", 0.22f + 0.56f * strength.coerceIn(0f, 1f))
        shader.setFloatUniform("uLight", if (light) 1f else 0f)
        shader.setFloatUniform("uBounces", floatArrayOf(2f, 3f, 4f, 6f)[q])
        shader.setColorUniform("uAccent", accent.toArgb())
        drawRect(brush)
    }
}

internal const val RAY_TRACER_PROGRAM = """
uniform float2 uSize;
uniform float uTime;
uniform float uAlpha;
uniform float uLight;
uniform float uBounces;
layout(color) uniform half4 uAccent;

float3 keyDir() { return normalize(float3(0.55 * sin(uTime * 0.28) + 0.45, 0.72, -0.52)); }
float3 rimDir() { return normalize(float3(-0.75, 0.45, 0.48)); }

float3 centre(float id) {
    // Orbits stay cleanly separated so spheres never collide or clip behind UI headers.
    if (id < 1.5) return float3(0.0, 0.98 + 0.07 * sin(uTime * 0.75), 5.8);            // Mirror chrome hero
    if (id < 2.5) return float3(-1.38 + 0.10 * cos(uTime * 0.65), 0.60 + 0.06 * sin(uTime * 1.1), 4.15); // Chromatic glass
    if (id < 3.5) return float3(1.36 + 0.18 * sin(uTime * 0.48 + 0.9), 0.56 + 0.05 * cos(uTime * 1.3), 4.55 + 0.35 * cos(uTime * 0.48 + 0.9)); // Glossy accent
    return float3(0.0, 2.45 + 0.05 * cos(uTime * 0.6), 8.2);                           // Distant prism orb
}

float radius(float id) {
    if (id < 1.5) return 0.96;
    if (id < 2.5) return 0.56;
    if (id < 3.5) return 0.44;
    return 0.62;
}

float2 trace(float3 ro, float3 rd) {
    float2 best = float2(1000.0, 0.0);
    for (int i = 1; i <= 4; i++) {
        float id = float(i);
        float3 oc = ro - centre(id);
        float b = dot(oc, rd);
        float r = radius(id);
        float h = b * b - dot(oc, oc) + r * r;
        if (h > 0.0) {
            float t = -b - sqrt(h);
            if (t > 0.002 && t < best.x) best = float2(t, id);
        }
    }
    if (rd.y < -0.0002) {
        float t = -ro.y / rd.y;
        if (t > 0.002 && t < best.x) best = float2(t, 5.0);
    }
    return best;
}

float softShadow(float3 ro, float3 rd) {
    float lit = 1.0;
    for (int i = 1; i <= 4; i++) {
        float id = float(i);
        float3 oc = ro - centre(id);
        float b = dot(oc, rd);
        if (b < 0.0) {
            float r = radius(id);
            float d = sqrt(max(dot(oc, oc) - b * b, 0.0)) - r;
            float s = smoothstep(-0.08, 0.14, d / max(-b, 0.2));
            lit *= (id == 2.0 || id == 4.0) ? (0.62 + 0.38 * s) : s;
        }
    }
    return lit;
}

// Smooth studio environment dome — soft gradients + subtle horizon light band (no lightbulb dot).
float3 studioSky(float3 rd, float3 accent) {
    float h = clamp(rd.y * 0.5 + 0.5, 0.0, 1.0);
    float3 darkTop = float3(0.03, 0.06, 0.14);
    float3 darkMid = mix(float3(0.06, 0.12, 0.24), accent * 0.42, 0.55);
    float3 lightTop = float3(0.76, 0.87, 0.99);
    float3 lightMid = mix(float3(0.95, 0.98, 1.0), accent * 0.85, 0.24);
    float3 top = mix(darkTop, lightTop, uLight);
    float3 mid = mix(darkMid, lightMid, uLight);
    float band = pow(1.0 - min(abs(rd.y - 0.04), 1.0), 6.0);
    float sweep = 0.5 + 0.5 * sin(rd.x * 2.8 + uTime * 0.35);
    float3 sky = mix(mid, top, smoothstep(0.45, 1.0, h));
    sky += mix(accent, float3(1.0), 0.35) * band * (0.18 + 0.14 * sweep) * mix(1.0, 0.45, uLight);
    return sky;
}

// Animated caustic shimmer projected onto the studio floor near the glass orb.
float caustic(float2 p) {
    float w1 = sin(p.x * 4.2 + uTime * 1.1) * cos(p.y * 3.8 - uTime * 0.9);
    float w2 = sin((p.x + p.y) * 3.1 - uTime * 0.7);
    return pow(clamp(0.5 + 0.5 * (w1 * 0.6 + w2 * 0.4), 0.0, 1.0), 4.0);
}

half4 main(float2 fragCoord) {
    float scale = min(uSize.x, uSize.y);
    float2 uv = (fragCoord - float2(0.5 * uSize.x, 0.52 * uSize.y)) / max(scale, 1.0);
    float3 ro = float3(0.22 * sin(uTime * 0.24), 1.48, -0.35);
    float3 rd = normalize(float3(uv.x, -uv.y, 1.28));
    float3 accent = float3(uAccent.rgb);
    float3 kDir = keyDir();
    float3 rDir = rimDir();
    float3 col = float3(0.0);
    float3 weight = float3(1.0);
    float firstHitAlpha = 1.0;

    for (int i = 0; i < 6; i++) {
        if (float(i) >= uBounces) break;
        float2 hit = trace(ro, rd);
        float id = hit.y;
        if (id == 0.0) {
            float3 sky = studioSky(rd, accent);
            if (i == 0) {
                // Soft see-through horizon wash so the theme behind stays vibrant instead of black.
                float haze = pow(1.0 - min(abs(rd.y), 1.0), 2.4) * 0.42;
                col += sky * haze;
                firstHitAlpha = haze + 0.14;
            } else {
                col += weight * sky;
            }
            weight = float3(0.0);
            break;
        }
        float3 p = ro + rd * hit.x;
        float3 n = id == 5.0 ? float3(0.0, 1.0, 0.0) : normalize(p - centre(id));
        if (i == 0 && id == 5.0) {
            firstHitAlpha = clamp(exp(-max(hit.x - 6.0, 0.0) * 0.11), 0.16, 1.0);
        }
        float sh = softShadow(p + n * 0.004, kDir);
        float diff = max(dot(n, kDir), 0.0) * sh;
        float rim = pow(1.0 - clamp(dot(n, -rd), 0.0, 1.0), 3.2) * max(dot(n, rDir) * 0.5 + 0.5, 0.0);
        float spec = pow(max(dot(reflect(rd, n), kDir), 0.0), 72.0) * sh;
        float fres = pow(1.0 - clamp(dot(n, -rd), 0.0, 1.0), 5.0);

        if (id == 2.0 || id == 4.0) {
            // Double-refracted glass with subtle prism rim tint.
            float3 inside = refract(rd, n, 0.67);
            float3 exitP = p + inside * (-2.0 * dot(p - centre(id), inside));
            float3 n2 = normalize(exitP - centre(id));
            float3 away = refract(inside, -n2, 1.48);
            if (dot(away, away) < 0.01) away = reflect(inside, -n2);
            float3 prism = float3(0.92 + 0.18 * fres, 0.96, 1.08 + 0.16 * rim);
            col += weight * (float3(spec * 1.15) + studioSky(reflect(rd, n), accent) * (0.08 + 0.85 * fres));
            weight *= mix(float3(1.0), accent, 0.16) * prism * (1.0 - 0.55 * fres);
            ro = exitP + n2 * 0.004;
            rd = away;
            continue;
        }
        if (id == 1.0) {
            // Mirror chrome hero orb with subtle theme rim.
            col += weight * (float3(spec * 1.2) + accent * rim * 0.35);
            weight *= mix(0.84, 0.98, fres);
        } else if (id == 3.0) {
            // Satin accent ceramic orb.
            col += weight * (accent * (0.20 + 0.78 * diff) + float3(spec * 0.85) + float3(0.85, 0.94, 1.0) * rim * 0.3);
            weight *= 0.16 + 0.56 * fres;
        } else {
            // Wet-mirror studio floor with subtle tile sheen and glass caustic ripples.
            float tile = mod(floor(p.x * 0.85) + floor(p.z * 0.85), 2.0);
            float3 darkTile = mix(float3(0.04, 0.06, 0.10), mix(accent, float3(0.65, 0.8, 1.0), 0.45) * 0.30, tile);
            float3 lightTile = mix(float3(0.82, 0.88, 0.95), mix(accent, float3(1.0), 0.72), tile);
            float3 base = mix(darkTile, lightTile, uLight);
            float distGlass = length(p.xz - centre(2.0).xz);
            float caust = caustic(p.xz) * exp(-distGlass * 0.65) * 0.65;
            col += weight * (base * (0.28 + 0.72 * diff) + mix(accent, float3(1.0), 0.5) * caust);
            weight *= 0.24 + 0.52 * fres;
        }
        ro = p + n * 0.004;
        rd = reflect(rd, n);
    }
    col += weight * studioSky(rd, accent) * 0.55;
    // Soft tone map + UI text-safe collision fade so glare frames the edges instead of washing over headers.
    col = col / (1.0 + col * 0.48);
    float2 norm = fragCoord / max(uSize, float2(1.0));
    float headerGuard = smoothstep(0.02, 0.24, norm.y);
    float centerRead = 1.0 - 0.52 * (1.0 - smoothstep(0.18, 0.48, abs(norm.x - 0.5))) * smoothstep(0.10, 0.28, norm.y) * (1.0 - smoothstep(0.68, 0.92, norm.y));
    float uiMask = mix(0.26, 1.0, headerGuard) * centerRead;
    float a = clamp(firstHitAlpha * uAlpha * uiMask, 0.0, 0.80);
    return half4(half3(col * a), half(a));
}
"""
