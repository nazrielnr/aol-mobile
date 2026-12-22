/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.aol.moneytracker.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.TransformResult
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Material 3 Expressive's indeterminate LoadingIndicator, taken from androidx.compose.material3 1.5.0
 * (LoadingIndicator.kt, MaterialShapes.kt, internal/ShapeUtil.kt). That release needs Kotlin 2.2 and
 * Compose 1.12; this copy runs on the app's toolchain. The motion is unchanged: seven shapes morphing
 * on a 650 ms low-damping spring, a quarter turn per morph, and a full turn every 4.666 s. What is new
 * is that the drawing is split from the clock, so the voice droplet can paint it inside its own canvas.
 */

/** The indicator's clock. Remember it with [rememberExpressiveLoadingState] and draw it anywhere. */
@Stable
class ExpressiveLoadingState internal constructor() {
    internal val morphProgress = Animatable(0f)
    internal val globalRotation = Animatable(0f)
    internal var morphRotationTargetAngle by mutableFloatStateOf(QuarterRotation)
    internal var currentMorphIndex by mutableIntStateOf(0)
    internal val path = Path()
    internal val scaleMatrix = Matrix()
}

/** Runs the indicator's clock while [running]; it rests where it is otherwise. */
@Composable
fun rememberExpressiveLoadingState(running: Boolean = true): ExpressiveLoadingState {
    val state = remember { ExpressiveLoadingState() }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        launch {
            // The visibility threshold is ten times the default, so the bouncy spring settles in time.
            val morphSpec = spring(dampingRatio = 0.6f, stiffness = 200f, visibilityThreshold = 0.1f)
            while (true) {
                val deferred = async {
                    val result = state.morphProgress.animateTo(1f, morphSpec)
                    if (result.endReason == AnimationEndReason.Finished) {
                        state.currentMorphIndex = (state.currentMorphIndex + 1) % IndicatorMorphs.size
                        state.morphProgress.snapTo(0f)
                        state.morphRotationTargetAngle =
                            (state.morphRotationTargetAngle + QuarterRotation) % FullRotation
                    }
                }
                delay(MorphIntervalMillis)
                deferred.await()
            }
        }
        launch {
            state.globalRotation.snapTo(state.globalRotation.value % FullRotation)
            state.globalRotation.animateTo(
                targetValue = state.globalRotation.value + FullRotation,
                animationSpec = infiniteRepeatable(
                    tween(GlobalRotationDurationMillis, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        }
    }
    return state
}

/**
 * Paints the indicator centred on [center], [diameter] across (the container; the shape itself is
 * the spec's 38/48 of it), filled with [color], or with [sweep] colours run round its centre so the
 * rainbow turns with the shape.
 */
fun DrawScope.drawExpressiveLoadingIndicator(
    state: ExpressiveLoadingState,
    center: Offset,
    diameter: Float,
    color: Color = Color.Unspecified,
    sweep: List<Color>? = null,
    alpha: Float = 1f,
    scale: Float = 1f
) {
    if (alpha <= 0f || scale <= 0f) return
    val progress = state.morphProgress.value
    val size = Size(diameter, diameter)
    translate(center.x - diameter / 2f, center.y - diameter / 2f) {
        scale(scale, pivot = size.center) {
            rotate(progress * 90 + state.morphRotationTargetAngle + state.globalRotation.value, pivot = size.center) {
                val path = processPath(
                    path = IndicatorMorphs[state.currentMorphIndex].toPath(progress, state.path),
                    size = size,
                    scaleFactor = IndicatorScaleFactor * ActiveIndicatorScale,
                    scaleMatrix = state.scaleMatrix
                )
                if (sweep != null) drawPath(path, Brush.sweepGradient(sweep, size.center), alpha = alpha)
                else drawPath(path, color, alpha = alpha)
            }
        }
    }
}

/** The indicator on its own, [size] across. */
@Composable
fun ExpressiveLoadingIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    sweep: List<Color>? = null
) {
    val state = rememberExpressiveLoadingState()
    Canvas(modifier.size(size)) {
        drawExpressiveLoadingIndicator(state, this.size.center, this.size.minDimension, color, sweep)
    }
}

// ---------------------------------------------------------------------------------------------
// From MaterialShapes and LoadingIndicatorDefaults.

private const val GlobalRotationDurationMillis = 4666
private const val MorphIntervalMillis = 650L
private const val FullRotation = 360f
private const val QuarterRotation = FullRotation / 4f

/** LoadingIndicatorTokens: a 38 dp shape in a 48 dp container. */
private const val ActiveIndicatorScale = 38f / 48f

private val cornerRound15 = CornerRounding(radius = .15f)
private val cornerRound50 = CornerRounding(radius = .5f)
private val rotateNeg45 = Matrix().apply { rotateZ(-45f) }
private val rotateNeg90 = Matrix().apply { rotateZ(-90f) }

/** SoftBurst, Cookie9Sided, Pentagon, Pill, Sunny, Cookie4Sided, Oval: the indeterminate sequence. */
private val IndicatorPolygons: List<RoundedPolygon> by lazy {
    listOf(
        customPolygon(
            listOf(
                PointNRound(Offset(0.193f, 0.277f), CornerRounding(0.053f)),
                PointNRound(Offset(0.176f, 0.055f), CornerRounding(0.053f))
            ),
            reps = 10
        ),
        RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = .8f, rounding = cornerRound50)
            .transformed(rotateNeg90),
        customPolygon(
            listOf(
                PointNRound(Offset(0.500f, -0.009f), CornerRounding(0.172f)),
                PointNRound(Offset(1.030f, 0.365f), CornerRounding(0.164f)),
                PointNRound(Offset(0.828f, 0.970f), CornerRounding(0.169f))
            ),
            reps = 1,
            mirroring = true
        ),
        customPolygon(
            listOf(
                PointNRound(Offset(0.961f, 0.039f), CornerRounding(0.426f)),
                PointNRound(Offset(1.001f, 0.428f)),
                PointNRound(Offset(1.000f, 0.609f), CornerRounding(1.000f))
            ),
            reps = 2,
            mirroring = true
        ),
        RoundedPolygon.star(numVerticesPerRadius = 8, innerRadius = .8f, rounding = cornerRound15),
        customPolygon(
            listOf(
                PointNRound(Offset(1.237f, 1.236f), CornerRounding(0.258f)),
                PointNRound(Offset(0.500f, 0.918f), CornerRounding(0.233f))
            ),
            reps = 4
        ),
        RoundedPolygon.circle()
            .transformed(Matrix().apply { scale(1f, 0.64f) })
            .transformed(rotateNeg45)
    ).map { it.normalized() }
}

private val IndicatorMorphs: List<Morph> by lazy {
    val polygons = IndicatorPolygons
    List(polygons.size) { i -> Morph(polygons[i].normalized(), polygons[(i + 1) % polygons.size].normalized()) }
}

/** Room for the shapes as they turn, so none is clipped. */
private val IndicatorScaleFactor: Float by lazy {
    var factor = 1f
    val bounds = FloatArray(4)
    val maxBounds = FloatArray(4)
    IndicatorPolygons.forEach { polygon ->
        polygon.calculateBounds(bounds)
        polygon.calculateMaxBounds(maxBounds)
        val sx = (bounds[2] - bounds[0]) / (maxBounds[2] - maxBounds[0])
        val sy = (bounds[3] - bounds[1]) / (maxBounds[3] - maxBounds[1])
        factor = min(factor, max(sx, sy))
    }
    factor
}

private fun processPath(path: Path, size: Size, scaleFactor: Float, scaleMatrix: Matrix): Path {
    scaleMatrix.reset()
    scaleMatrix.scale(x = size.width * scaleFactor, y = size.height * scaleFactor)
    path.transform(scaleMatrix)
    path.translate(size.center - path.getBounds().center)
    return path
}

private fun RoundedPolygon.transformed(matrix: Matrix): RoundedPolygon = transformed { x, y ->
    val p = matrix.map(Offset(x, y))
    TransformResult(p.x, p.y)
}

private fun Morph.toPath(progress: Float, path: Path): Path {
    path.rewind()
    var first = true
    asCubics(progress).forEach { c: Cubic ->
        if (first) {
            path.moveTo(c.anchor0X, c.anchor0Y)
            first = false
        }
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
    return path
}

private data class PointNRound(val o: Offset, val r: CornerRounding = CornerRounding.Unrounded)

private fun doRepeat(points: List<PointNRound>, reps: Int, center: Offset, mirroring: Boolean) =
    if (mirroring) {
        buildList {
            val angles = points.map { (it.o - center).angleDegrees() }
            val distances = points.map { (it.o - center).getDistance() }
            val actualReps = reps * 2
            val sectionAngle = 360f / actualReps
            repeat(actualReps) {
                points.indices.forEach { index ->
                    val i = if (it % 2 == 0) index else points.lastIndex - index
                    if (i > 0 || it % 2 == 0) {
                        val a = (sectionAngle * it +
                            if (it % 2 == 0) angles[i] else sectionAngle - angles[i] + 2 * angles[0])
                            .toRadians()
                        add(PointNRound(Offset(cos(a), sin(a)) * distances[i] + center, points[i].r))
                    }
                }
            }
        }
    } else {
        (0 until points.size * reps).map {
            val point = points[it % points.size].o.rotateDegrees((it / points.size) * 360f / reps, center)
            PointNRound(point, points[it % points.size].r)
        }
    }

private fun Offset.rotateDegrees(angle: Float, center: Offset) = angle.toRadians().let { a ->
    val off = this - center
    Offset(off.x * cos(a) - off.y * sin(a), off.x * sin(a) + off.y * cos(a)) + center
}

private fun Float.toRadians(): Float = this / 360f * 2 * PI.toFloat()

private fun Offset.angleDegrees() = atan2(y, x) * 180f / PI.toFloat()

private fun customPolygon(
    pnr: List<PointNRound>,
    reps: Int,
    center: Offset = Offset(0.5f, 0.5f),
    mirroring: Boolean = false
): RoundedPolygon {
    val points = doRepeat(pnr, reps, center, mirroring)
    return RoundedPolygon(
        vertices = FloatArray(points.size * 2) { ix -> points[ix / 2].o.let { if (ix % 2 == 0) it.x else it.y } },
        perVertexRounding = points.map { it.r },
        centerX = center.x,
        centerY = center.y
    )
}
