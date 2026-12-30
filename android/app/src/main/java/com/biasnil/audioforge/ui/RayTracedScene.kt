package com.biasnil.audioforge.ui

import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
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
 * Redone volumetric ray-traced glass & sky shader (Android 13+ AGSL RuntimeShader).
 * Inspired by luminous cinematic sky lighting: volumetric god rays, backlit FBM cloud sea,
 * chromatic crystal glass orbs with Fresnel sky reflections, celestial sun/moon halo, and
 * subtle touch-reactive glint tracking — all synced live to the 10-phase Day/Night system.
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
    val scale = floatArrayOf(0.40f, 0.50f, 0.62f, 0.72f)[q]
    val animate = LocalBackdropAnimated.current
    val spec = dayPhaseSpec(currentDayPhase())
    val activeDay = TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0
    var time by remember { mutableFloatStateOf(2.4f) }
    LaunchedEffect(animate) {
        var last = 0L
        while (animate) withFrameNanos { now ->
            if (last == 0L) last = now
            if (now - last >= 30_000_000L) {
                time += (now - last) / 1e9f
                last = now
            }
        }
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(
        modifier.layout { measurable, c ->
            val small = measurable.measure(
                Constraints.fixed(
                    (c.maxWidth * scale).toInt().coerceAtLeast(1),
                    (c.maxHeight * scale).toInt().coerceAtLeast(1),
                ),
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
        BackdropTouch.version
        val touchAlive = BackdropTouch.atMs > 0L && (SystemClock.uptimeMillis() - BackdropTouch.atMs) < BackdropTouch.LIFE_MS
        val tx = if (touchAlive) (BackdropTouch.x * scale).coerceIn(0f, size.width) / size.width.coerceAtLeast(1f) else spec.sunX
        val ty = if (touchAlive) (BackdropTouch.y * scale).coerceIn(0f, size.height) / size.height.coerceAtLeast(1f) else spec.sunY
        val touchStrength = if (touchAlive) {
            (1f - (SystemClock.uptimeMillis() - BackdropTouch.atMs) / BackdropTouch.LIFE_MS.toFloat()).coerceIn(0f, 1f)
        } else 0f

        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uAlpha", (if (activeDay) 0.72f else 0.56f) * strength.coerceIn(0f, 1f))
        shader.setFloatUniform("uLight", if (light) 1f else 0f)
        shader.setFloatUniform("uSunPos", spec.sunX, spec.sunY)
        shader.setFloatUniform("uTouch", tx, ty, touchStrength)
        shader.setFloatUniform("uMoon", spec.moonAmount)
        shader.setFloatUniform("uRayPow", spec.rayStrength)
        shader.setColorUniform("uSkyTop", spec.skyTop.toArgb())
        shader.setColorUniform("uSkyHor", spec.skyHorizon.toArgb())
        shader.setColorUniform("uSunCol", spec.sunColor.toArgb())
        shader.setColorUniform("uCloudLit", spec.cloudLit.toArgb())
        shader.setColorUniform("uCloudShade", spec.cloudShade.toArgb())
        shader.setColorUniform("uAccent", accent.toArgb())
        drawRect(brush)
    }
}

internal const val RAY_TRACER_PROGRAM = """
uniform float2 uSize;
uniform float uTime;
uniform float uAlpha;
uniform float uLight;
uniform float2 uSunPos;
uniform float3 uTouch;
uniform float uMoon;
uniform float uRayPow;
layout(color) uniform half4 uSkyTop;
layout(color) uniform half4 uSkyHor;
layout(color) uniform half4 uSunCol;
layout(color) uniform half4 uCloudLit;
layout(color) uniform half4 uCloudShade;
layout(color) uniform half4 uAccent;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.07 + float2(13.1, 7.7);
        a *= 0.48;
    }
    return v;
}

float3 envSky(float3 rd, float3 skyTop, float3 skyHor, float3 sunCol, float3 sunDir) {
    float h = clamp(rd.y * 0.5 + 0.5, 0.0, 1.0);
    float3 base = mix(skyHor, skyTop, pow(h, 0.72));
    float sunDot = max(dot(normalize(rd), sunDir), 0.0);
    float halo = pow(sunDot, 10.0) * 0.45 + pow(sunDot, 64.0) * 0.95;
    float horGlow = pow(1.0 - min(abs(rd.y), 1.0), 3.6) * 0.42;
    return base + sunCol * (halo + horGlow);
}

float3 orbCenter(float id) {
    if (id < 1.5) return float3(-1.18 + 0.14 * sin(uTime * 0.42), 0.62 + 0.09 * cos(uTime * 0.65), 4.1);
    if (id < 2.5) return float3(1.16 + 0.16 * cos(uTime * 0.36 + 1.2), 0.18 + 0.08 * sin(uTime * 0.58 + 0.7), 3.65);
    return float3(0.08 + 0.20 * sin(uTime * 0.28 + 2.4), 1.18 + 0.07 * sin(uTime * 0.52), 5.6);
}

float orbRadius(float id) {
    if (id < 1.5) return 0.52;
    if (id < 2.5) return 0.39;
    return 0.66;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));
    float aspect = uSize.x / max(uSize.y, 1.0);
    float2 p = float2((uv.x - 0.5) * aspect, 0.5 - uv.y);

    float3 skyTop = float3(uSkyTop.rgb);
    float3 skyHor = float3(uSkyHor.rgb);
    float3 sunCol = float3(uSunCol.rgb);
    float3 cLit = float3(uCloudLit.rgb);
    float3 cShade = float3(uCloudShade.rgb);
    float3 accent = float3(uAccent.rgb);

    // Interactive subtle sun/light shift following touch.
    float2 sunUv = mix(uSunPos, uTouch.xy, uTouch.z * 0.28);
    float2 sunP = float2((sunUv.x - 0.5) * aspect, 0.5 - sunUv.y);
    float3 sunDir = normalize(float3(sunP.x * 1.4, max(sunP.y + 0.15, 0.08), 1.0));

    // Volumetric god rays fanning from the celestial origin.
    float2 toSun = p - sunP;
    float sunDist = length(toSun);
    float ang = atan(toSun.y, toSun.x);
    float shaftNoise = fbm(float2(ang * 3.8 + uTime * 0.08, sunDist * 1.3 - uTime * 0.12));
    float shaftBands = 0.55 + 0.45 * sin(ang * 11.0 + shaftNoise * 3.5 + uTime * 0.15);
    float shafts = smoothstep(0.22, 0.92, shaftBands) * exp(-sunDist * 1.35) * uRayPow;

    // Celestial sun bloom or crisp crescent moon glow.
    float bloom = exp(-sunDist * 3.4) * 0.72 + exp(-sunDist * 11.0) * 1.15;
    float3 col = sunCol * (bloom + shafts * 0.55);
    if (uMoon > 0.2) {
        float disc = smoothstep(0.068, 0.056, sunDist);
        float cut = smoothstep(0.052, 0.064, length(toSun - float2(0.022, 0.014)));
        col += mix(sunCol, float3(0.75, 0.95, 1.0), 0.5) * disc * cut * uMoon * 1.25;
    }

    // Backlit atmospheric FBM cloud-sea across the lower horizon.
    float cloudMask = smoothstep(0.32, 0.88, uv.y);
    float c1 = fbm(float2(p.x * 2.1 + uTime * 0.045, (uv.y - 0.58) * 3.6));
    float c2 = fbm(float2(p.x * 4.2 - uTime * 0.032, (uv.y - 0.62) * 5.2 + c1 * 0.8));
    float density = smoothstep(0.36, 0.82, mix(c1, c2, 0.45)) * cloudMask;
    float backLit = exp(-length(float2(p.x - sunP.x, (uv.y - sunUv.y) * 0.75)) * 1.8);
    float edgeGlow = smoothstep(0.25, 0.75, c2) * (1.0 - smoothstep(0.65, 1.0, density));
    float3 cloudCol = mix(cShade, cLit, clamp(0.35 + backLit * 0.75 + edgeGlow * 0.65, 0.0, 1.0));
    col += cloudCol * density * mix(0.62, 0.44, uLight);
    float alpha = clamp(density * 0.46 + (bloom * 0.34 + shafts * 0.24), 0.0, 0.72);

    // Ray-traced floating crystal-glass orbs with Fresnel reflection & chromatic refraction.
    float3 ro = float3(0.0, 0.55, -0.4);
    float3 rd = normalize(float3(p.x * 1.05, p.y * 1.05, 1.32));
    float bestT = 100.0;
    float hitId = 0.0;
    for (int i = 1; i <= 3; i++) {
        float id = float(i);
        float3 oc = ro - orbCenter(id);
        float b = dot(oc, rd);
        float r = orbRadius(id);
        float h = b * b - dot(oc, oc) + r * r;
        if (h > 0.0) {
            float t = -b - sqrt(h);
            if (t > 0.05 && t < bestT) { bestT = t; hitId = id; }
        }
    }
    if (hitId > 0.0) {
        float3 hp = ro + rd * bestT;
        float3 n = normalize(hp - orbCenter(hitId));
        float ndotv = clamp(dot(n, -rd), 0.0, 1.0);
        float fres = pow(1.0 - ndotv, 3.2);
        float3 refl = envSky(reflect(rd, n), skyTop, skyHor, sunCol, sunDir);
        float3 refrR = envSky(refract(rd, n, 0.64), skyTop, skyHor, sunCol, sunDir);
        float3 refrG = envSky(refract(rd, n, 0.68), skyTop, skyHor, sunCol, sunDir);
        float3 refrB = envSky(refract(rd, n, 0.73), skyTop, skyHor, sunCol, sunDir);
        float3 prism = float3(refrR.r, refrG.g, refrB.b);
        float spec = pow(max(dot(reflect(rd, n), sunDir), 0.0), 64.0);
        float rim = pow(1.0 - ndotv, 2.1) * (0.45 + 0.55 * max(dot(n, sunDir), 0.0));
        float3 glassCol = mix(prism * 0.72, refl, 0.25 + 0.68 * fres);
        glassCol += sunCol * (spec * 1.45 + rim * 0.65) + accent * fres * 0.22;
        float glassAlpha = clamp(0.20 + 0.68 * fres + spec * 0.75, 0.0, 0.90);
        col = mix(col, glassCol, glassAlpha);
        alpha = max(alpha, glassAlpha * 0.85);
    }

    // Touch flare pulse.
    if (uTouch.z > 0.01) {
        float td = length(uv - uTouch.xy);
        float pulse = exp(-td * 10.0) * uTouch.z * 0.55;
        col += mix(sunCol, accent, 0.35) * pulse;
        alpha = max(alpha, pulse * 0.75);
    }

    // Soft tone map + UI readability guard so header/list text remains razor sharp.
    col = col / (1.0 + col * 0.45);
    float headerGuard = smoothstep(0.03, 0.22, uv.y);
    float uiSafe = mix(0.32, 1.0, headerGuard);
    float finalA = clamp(alpha * uAlpha * uiSafe, 0.0, 0.78);
    return half4(half3(col * finalA), half(finalA));
}
"""
