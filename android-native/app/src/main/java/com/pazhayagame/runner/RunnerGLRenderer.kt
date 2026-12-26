package com.pazhayagame.runner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

class RunnerGLRenderer(
    private val context: Context,
    private val state: RunnerState
) : GLSurfaceView.Renderer {

    private class Mesh(
        val posBuf: FloatBuffer,
        val normBuf: FloatBuffer,
        val uvBuf: FloatBuffer,
        val vertCount: Int
    )

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tmpMatrix = FloatArray(16)
    private val camPos = FloatArray(3)

    // Shaders & cached locations (zero per-frame lookup!)
    private var litProg = 0
    private var litPos = 0; private var litNorm = 0
    private var litMvp = 0; private var litModel = 0; private var litCol = 0
    private var litFogCol = 0; private var litFogRange = 0; private var litSpec = 0

    private var texLitProg = 0
    private var tlPos = 0; private var tlNorm = 0; private var tlUv = 0
    private var tlMvp = 0; private var tlModel = 0; private var tlTint = 0
    private var tlUvScale = 0; private var tlTex = 0; private var tlFogCol = 0; private var tlFogRange = 0

    private var bottleProg = 0
    private var btPos = 0; private var btNorm = 0
    private var btMvp = 0; private var btModel = 0; private var btFogCol = 0; private var btFogRange = 0

    private var unlitTexProg = 0
    private var utPos = 0; private var utUv = 0
    private var utMvp = 0; private var utTex = 0; private var utAlpha = 0

    // Procedural OpenGL meshes
    private lateinit var boxMesh: Mesh
    private lateinit var sphereMesh: Mesh
    private lateinit var cylMesh: Mesh
    private lateinit var bottleMesh: Mesh
    private lateinit var quadMesh: Mesh

    // Procedural + resource textures
    private var alanTex = 0
    private var woodFloorTex = 0
    private var rugTex = 0
    private var wallTex = 0
    private var marbleTex = 0
    private var windowTex = 0
    private var shadowTex = 0
    private var jerseyTex = 0

    private var lastFrameNs = System.nanoTime()

    private data class Zone(
        val wall: FloatArray, val base: FloatArray, val rug: FloatArray,
        val floor: FloatArray, val arch: FloatArray, val fog: FloatArray
    )
    private val zones = arrayOf(
        Zone(
            floatArrayOf(0.96f, 0.90f, 0.78f), floatArrayOf(0.58f, 0.37f, 0.19f),
            floatArrayOf(0.70f, 0.24f, 0.22f), floatArrayOf(0.82f, 0.60f, 0.38f),
            floatArrayOf(0.36f, 0.20f, 0.09f), floatArrayOf(0.96f, 0.89f, 0.76f)
        ),
        Zone(
            floatArrayOf(0.86f, 0.97f, 0.92f), floatArrayOf(0.28f, 0.35f, 0.44f),
            floatArrayOf(0.08f, 0.56f, 0.52f), floatArrayOf(0.92f, 0.94f, 0.96f),
            floatArrayOf(0.20f, 0.26f, 0.34f), floatArrayOf(0.86f, 0.96f, 0.92f)
        ),
        Zone(
            floatArrayOf(0.99f, 0.85f, 0.68f), floatArrayOf(0.50f, 0.20f, 0.08f),
            floatArrayOf(0.80f, 0.36f, 0.08f), floatArrayOf(0.80f, 0.56f, 0.36f),
            floatArrayOf(0.30f, 0.12f, 0.04f), floatArrayOf(0.98f, 0.83f, 0.65f)
        ),
        Zone(
            floatArrayOf(0.88f, 0.85f, 0.99f), floatArrayOf(0.27f, 0.24f, 0.72f),
            floatArrayOf(0.49f, 0.21f, 0.86f), floatArrayOf(0.76f, 0.66f, 0.57f),
            floatArrayOf(0.20f, 0.18f, 0.48f), floatArrayOf(0.88f, 0.84f, 0.98f)
        )
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        boxMesh = buildBoxMesh()
        sphereMesh = buildSphereMesh(10, 14)
        cylMesh = buildCylinderMesh(14)
        bottleMesh = buildBottleMesh(16)
        quadMesh = buildQuadMesh()

        litProg = buildProgram(LIT_VS, LIT_FS)
        litPos = GLES20.glGetAttribLocation(litProg, "aPos")
        litNorm = GLES20.glGetAttribLocation(litProg, "aNormal")
        litMvp = GLES20.glGetUniformLocation(litProg, "uMVP")
        litModel = GLES20.glGetUniformLocation(litProg, "uModel")
        litCol = GLES20.glGetUniformLocation(litProg, "uColor")
        litFogCol = GLES20.glGetUniformLocation(litProg, "uFogColor")
        litFogRange = GLES20.glGetUniformLocation(litProg, "uFogRange")
        litSpec = GLES20.glGetUniformLocation(litProg, "uSpec")

        texLitProg = buildProgram(TEX_LIT_VS, TEX_LIT_FS)
        tlPos = GLES20.glGetAttribLocation(texLitProg, "aPos")
        tlNorm = GLES20.glGetAttribLocation(texLitProg, "aNormal")
        tlUv = GLES20.glGetAttribLocation(texLitProg, "aUV")
        tlMvp = GLES20.glGetUniformLocation(texLitProg, "uMVP")
        tlModel = GLES20.glGetUniformLocation(texLitProg, "uModel")
        tlTint = GLES20.glGetUniformLocation(texLitProg, "uTint")
        tlUvScale = GLES20.glGetUniformLocation(texLitProg, "uUVScale")
        tlTex = GLES20.glGetUniformLocation(texLitProg, "uTex")
        tlFogCol = GLES20.glGetUniformLocation(texLitProg, "uFogColor")
        tlFogRange = GLES20.glGetUniformLocation(texLitProg, "uFogRange")

        bottleProg = buildProgram(BOTTLE_VS, BOTTLE_FS)
        btPos = GLES20.glGetAttribLocation(bottleProg, "aPos")
        btNorm = GLES20.glGetAttribLocation(bottleProg, "aNormal")
        btMvp = GLES20.glGetUniformLocation(bottleProg, "uMVP")
        btModel = GLES20.glGetUniformLocation(bottleProg, "uModel")
        btFogCol = GLES20.glGetUniformLocation(bottleProg, "uFogColor")
        btFogRange = GLES20.glGetUniformLocation(bottleProg, "uFogRange")

        unlitTexProg = buildProgram(UNLIT_TEX_VS, UNLIT_TEX_FS)
        utPos = GLES20.glGetAttribLocation(unlitTexProg, "aPos")
        utUv = GLES20.glGetAttribLocation(unlitTexProg, "aUV")
        utMvp = GLES20.glGetUniformLocation(unlitTexProg, "uMVP")
        utTex = GLES20.glGetUniformLocation(unlitTexProg, "uTex")
        utAlpha = GLES20.glGetUniformLocation(unlitTexProg, "uAlpha")

        alanTex = loadDrawableTexture(R.drawable.alan_face)
        woodFloorTex = uploadBitmap(makeWoodFloorBitmap(), repeat = true)
        rugTex = uploadBitmap(makeRugBitmap(), repeat = true)
        wallTex = uploadBitmap(makeWallBitmap(), repeat = true)
        marbleTex = uploadBitmap(makeMarbleBitmap(), repeat = true)
        windowTex = uploadBitmap(makeWindowBitmap(), repeat = false)
        shadowTex = uploadBitmap(makeShadowBitmap(), repeat = false)
        jerseyTex = uploadBitmap(makeJerseyBitmap(), repeat = false)

        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / max(1, height).toFloat()
        // Keep a wide ~52° minimum horizontal FOV on narrow portrait phones so ALL 3 lanes stay crisp!
        val minHFovRad = Math.toRadians(52.0)
        val neededVFovDeg = Math.toDegrees(2.0 * atan(tan(minHFovRad / 2.0) / aspect.toDouble())).toFloat()
        val vFov = neededVFovDeg.coerceIn(58f, 92f)
        Matrix.perspectiveM(projMatrix, 0, vFov, aspect, 0.2f, 130f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = (now - lastFrameNs) / 1_000_000_000f
        lastFrameNs = now
        state.update(dt)

        val zone = zones[(state.recycledSegments / 2) % zones.size]
        val fog = zone.fog
        val flashBoost = state.stumbleFlash * 0.15f
        GLES20.glClearColor(
            min(1f, fog[0] + flashBoost),
            max(0f, fog[1] - flashBoost * 0.6f),
            max(0f, fog[2] - flashBoost * 0.6f),
            1f
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val sx = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.8f else 0f
        val sy = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.6f else 0f
        val isCaught = state.phase == GamePhase.CAUGHT || state.phase == GamePhase.OVER

        when {
            isCaught -> {
                camPos[0] = sx; camPos[1] = 2.65f + sy; camPos[2] = 6.2f
                Matrix.setLookAtM(viewMatrix, 0, camPos[0], camPos[1], camPos[2], 0f, 1.95f, 1.0f, 0f, 1f, 0f)
            }
            state.phase == GamePhase.MENU -> {
                val ox = sin(state.runTime * 0.48).toFloat() * 1.4f
                camPos[0] = ox; camPos[1] = 3.85f; camPos[2] = 7.4f
                Matrix.setLookAtM(viewMatrix, 0, camPos[0], camPos[1], camPos[2], 0f, 1.25f, -5.0f, 0f, 1f, 0f)
            }
            else -> {
                val camZ = if (state.jetpackTime > 0f) 11.4f else 9.8f
                val camY = 5.45f + state.playerY * 0.62f
                camPos[0] = state.playerX * 0.42f + sx
                camPos[1] = camY + sy
                camPos[2] = camZ
                Matrix.setLookAtM(
                    viewMatrix, 0,
                    camPos[0], camPos[1], camPos[2],
                    state.playerX * 0.52f, 1.35f + state.playerY * 0.55f, -15f,
                    0f, 1f, 0f
                )
            }
        }

        val fogNear = 28f
        val fogFar = 92f

        // 1) Towering 3-story textured mansion hallway + exact lane divider strips
        for (i in 0 until RunnerConfig.SEG_COUNT) {
            val segZ = -i * RunnerConfig.SEG_LEN + 10f + state.scrollZ
            val hw = RunnerConfig.HALL_HALF_W

            // Wood plank floor
            drawTexLit(boxMesh, 0f, -0.25f, segZ, hw * 2f, 0.5f, RunnerConfig.SEG_LEN, woodFloorTex, zone.floor, 2.5f, 3.0f, fog, fogNear, fogFar)
            // Center woven runner rug
            drawTexLit(boxMesh, 0f, 0.015f, segZ, RunnerConfig.LANE_WIDTH - 0.34f, 0.03f, RunnerConfig.SEG_LEN - 0.05f, rugTex, zone.rug, 1.0f, 3.0f, fog, fogNear, fogFar)
            // Crisp lane dividers exactly at -LANE_WIDTH/2 and +LANE_WIDTH/2
            drawLit(boxMesh, -RunnerConfig.LANE_WIDTH * 0.5f, 0.025f, segZ, 0.13f, 0.05f, RunnerConfig.SEG_LEN, 1f, 0.96f, 0.80f, fog, fogNear, fogFar, 0.15f)
            drawLit(boxMesh, RunnerConfig.LANE_WIDTH * 0.5f, 0.025f, segZ, 0.13f, 0.05f, RunnerConfig.SEG_LEN, 1f, 0.96f, 0.80f, fog, fogNear, fogFar, 0.15f)

            // 3-story textured stucco walls
            drawTexLit(boxMesh, -hw - 0.35f, 11f, segZ, 0.7f, 22f, RunnerConfig.SEG_LEN, wallTex, zone.wall, 2.0f, 3.0f, fog, fogNear, fogFar)
            drawTexLit(boxMesh, hw + 0.35f, 11f, segZ, 0.7f, 22f, RunnerConfig.SEG_LEN, wallTex, zone.wall, 2.0f, 3.0f, fog, fogNear, fogFar)

            // Baseboard & two gallery balcony trims
            drawLit(boxMesh, -hw - 0.25f, 0.9f, segZ, 0.76f, 1.8f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.12f)
            drawLit(boxMesh, hw + 0.25f, 0.9f, segZ, 0.76f, 1.8f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.12f)
            drawLit(boxMesh, -hw - 0.2f, 6.2f, segZ, 0.92f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.18f)
            drawLit(boxMesh, hw + 0.2f, 6.2f, segZ, 0.92f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.18f)
            drawLit(boxMesh, -hw - 0.2f, 12.6f, segZ, 0.92f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.18f)
            drawLit(boxMesh, hw + 0.2f, 12.6f, segZ, 0.92f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2], fog, fogNear, fogFar, 0.18f)

            // 3 tiers of sunlit mullioned windows on BOTH walls
            val white = floatArrayOf(1f, 1f, 1f)
            for (wy in floatArrayOf(3.8f, 9.6f, 15.8f)) {
                drawTexLit(boxMesh, -hw + 0.04f, wy, segZ, 0.12f, 3.0f, 3.8f, windowTex, white, 1f, 1f, fog, fogNear, fogFar)
                drawTexLit(boxMesh, hw - 0.04f, wy, segZ, 0.12f, 3.0f, 3.8f, windowTex, white, 1f, 1f, fog, fogNear, fogFar)
            }

            // Doorway arch frame with cylindrical columns
            val dz = segZ - RunnerConfig.SEG_LEN * 0.5f
            drawLit(cylMesh, -hw + 0.42f, 4.9f, dz, 0.65f, 9.8f, 0.65f, zone.arch[0], zone.arch[1], zone.arch[2], fog, fogNear, fogFar, 0.2f)
            drawLit(cylMesh, hw - 0.42f, 4.9f, dz, 0.65f, 9.8f, 0.65f, zone.arch[0], zone.arch[1], zone.arch[2], fog, fogNear, fogFar, 0.2f)
            drawLit(boxMesh, 0f, 9.85f, dz, hw * 2f, 0.85f, 0.92f, zone.arch[0], zone.arch[1], zone.arch[2], fog, fogNear, fogFar, 0.2f)
        }

        // Snapshot entities atomically
        val obsSnap: List<ObstacleEntity>
        val flaskSnap: List<FlaskEntity>
        val puSnap: List<PowerupEntity>
        synchronized(state) {
            obsSnap = state.obstacles.toList()
            flaskSnap = state.flasks.toList()
            puSnap = state.powerups.toList()
        }

        // 2) Draw obstacles
        for (o in obsSnap) {
            val ox = RunnerConfig.LANE_X[o.lane]
            when (o.kind) {
                ObstacleKind.TABLE -> {
                    drawShadow(ox, 0.03f, o.z, 2.3f, 1.55f, 0.36f)
                    // Slatted wooden chair/table with 4 cylindrical legs & yellow bumper
                    drawLit(boxMesh, ox, 0.88f, o.z, 2.16f, 0.18f, 1.32f, 0.68f, 0.43f, 0.23f, fog, fogNear, fogFar, 0.22f)
                    drawLit(boxMesh, ox, 0.985f, o.z - 0.36f, 2.18f, 0.05f, 0.08f, 0.32f, 0.17f, 0.08f, fog, fogNear, fogFar, 0.1f)
                    drawLit(boxMesh, ox, 0.985f, o.z, 2.18f, 0.05f, 0.08f, 0.32f, 0.17f, 0.08f, fog, fogNear, fogFar, 0.1f)
                    drawLit(boxMesh, ox, 0.99f, o.z + 0.56f, 2.20f, 0.09f, 0.18f, 0.99f, 0.78f, 0.14f, fog, fogNear, fogFar, 0.35f)
                    for (lx in floatArrayOf(-0.88f, 0.88f)) {
                        for (lz in floatArrayOf(-0.46f, 0.46f)) {
                            drawLit(cylMesh, ox + lx, 0.42f, o.z + lz, 0.17f, 0.84f, 0.17f, 0.36f, 0.20f, 0.09f, fog, fogNear, fogFar, 0.18f)
                        }
                    }
                }
                ObstacleKind.BANNER -> {
                    drawShadow(ox, 0.03f, o.z, 2.35f, 0.72f, 0.26f)
                    drawLit(cylMesh, ox - 1.02f, 1.38f, o.z, 0.22f, 2.76f, 0.22f, 0.38f, 0.22f, 0.10f, fog, fogNear, fogFar, 0.18f)
                    drawLit(cylMesh, ox + 1.02f, 1.38f, o.z, 0.22f, 2.76f, 0.22f, 0.38f, 0.22f, 0.10f, fog, fogNear, fogFar, 0.18f)
                    drawLit(boxMesh, ox, 1.92f, o.z, 2.28f, 1.30f, 0.32f, 0.93f, 0.26f, 0.26f, fog, fogNear, fogFar, 0.25f)
                    drawLit(boxMesh, ox, 1.32f, o.z, 1.88f, 0.16f, 0.36f, 0.99f, 0.92f, 0.28f, fog, fogNear, fogFar, 0.3f)
                }
                ObstacleKind.SOFA -> {
                    drawShadow(ox, 0.03f, o.z, 2.48f, 2.8f, 0.45f)
                    // Deeply tufted slate sofa with rounded armrests & golden pillow
                    drawLit(boxMesh, ox, 0.40f, o.z, 2.18f, 0.78f, 2.52f, 0.16f, 0.30f, 0.42f, fog, fogNear, fogFar, 0.14f)
                    drawLit(sphereMesh, ox, 0.94f, o.z - 0.56f, 1.86f, 0.38f, 1.12f, 0.26f, 0.46f, 0.58f, fog, fogNear, fogFar, 0.12f)
                    drawLit(sphereMesh, ox, 0.94f, o.z + 0.56f, 1.86f, 0.38f, 1.12f, 0.26f, 0.46f, 0.58f, fog, fogNear, fogFar, 0.12f)
                    drawLit(boxMesh, ox, 1.50f, o.z - 1.02f, 2.18f, 1.48f, 0.46f, 0.15f, 0.28f, 0.40f, fog, fogNear, fogFar, 0.12f)
                    drawLit(cylMesh, ox - 0.96f, 0.94f, o.z, 0.32f, 2.52f, 0.32f, 0.24f, 0.44f, 0.56f, fog, fogNear, fogFar, 0.18f, rotX = 90f)
                    drawLit(cylMesh, ox + 0.96f, 0.94f, o.z, 0.32f, 2.52f, 0.32f, 0.24f, 0.44f, 0.56f, fog, fogNear, fogFar, 0.18f, rotX = 90f)
                    drawLit(sphereMesh, ox - 0.42f, 1.32f, o.z - 0.64f, 0.58f, 0.46f, 0.28f, 0.98f, 0.76f, 0.15f, fog, fogNear, fogFar, 0.18f)
                }
                ObstacleKind.BALL -> {
                    drawShadow(ox, 0.03f, o.z, 1.6f, 1.6f, 0.42f)
                    val rollDeg = (state.runTime * 360f) % 360f
                    // Core ring + translucent sphere shell
                    drawLit(cylMesh, ox, 0.78f, o.z, 1.44f, 0.14f, 1.44f, 0.98f, 0.85f, 0.25f, fog, fogNear, fogFar, 0.45f, rotX = rollDeg)
                    GLES20.glDepthMask(false)
                    drawLit(sphereMesh, ox, 0.78f, o.z, 1.48f, 1.48f, 1.48f, 0.96f, 0.42f, 0.72f, fog, fogNear, fogFar, 0.65f, alpha = 0.68f)
                    GLES20.glDepthMask(true)
                }
                ObstacleKind.RAMP -> {
                    val steps = 6
                    for (s in 0 until steps) {
                        val sh = ((s + 1).toFloat() / steps) * 2.08f
                        val sz = o.z + 2.7f - (s + 0.5f) * (5.4f / steps)
                        val c = if (s % 2 == 0) floatArrayOf(0.78f, 0.49f, 0.25f) else floatArrayOf(0.46f, 0.26f, 0.11f)
                        drawLit(boxMesh, ox, sh * 0.5f, sz, 2.30f, sh, (5.4f / steps) + 0.06f, c[0], c[1], c[2], fog, fogNear, fogFar, 0.2f)
                        drawLit(boxMesh, ox, sh + 0.025f, sz + 0.40f, 2.32f, 0.055f, 0.09f, 1f, 0.93f, 0.42f, fog, fogNear, fogFar, 0.35f)
                    }
                }
                ObstacleKind.DECK -> {
                    drawTexLit(boxMesh, ox, 1.0f, o.z, 2.32f, 2.0f, 12.6f, wallTex, floatArrayOf(0.32f, 0.37f, 0.46f), 1.0f, 2.0f, fog, fogNear, fogFar)
                    drawTexLit(boxMesh, ox, 2.04f, o.z, 2.40f, 0.18f, 12.7f, marbleTex, floatArrayOf(0.97f, 0.98f, 1f), 1.0f, 4.0f, fog, fogNear, fogFar)
                    drawLit(boxMesh, ox, 1.72f, o.z, 2.44f, 0.16f, 12.74f, 0.22f, 0.74f, 0.97f, fog, fogNear, fogFar, 0.4f)
                }
            }
        }

        // 3) Spinning glossy curved pink→purple→blue steel flask Bottles + shadows
        for (f in flaskSnap) {
            val bob = sin(f.spin * 1.4).toFloat() * 0.09f
            drawShadow(f.x, max(0.03f, f.y - 0.30f), f.z, 0.78f, 0.78f, 0.26f)
            drawBottle(f.x, f.y + 0.54f + bob, f.z, f.spin, fog, fogNear, fogFar)
        }

        // 4) Distinct curved 3D Power-Ups
        for (p in puSnap) {
            val bob = sin(p.spin * 1.3).toFloat() * 0.12f
            val deg = Math.toDegrees(p.spin.toDouble()).toFloat()
            drawShadow(p.x, max(0.03f, p.y - 0.34f), p.z, 0.96f, 0.96f, 0.30f)
            when (p.kind) {
                PowerupKind.MAGNET -> {
                    val py = p.y + 0.85f + bob
                    drawLit(cylMesh, p.x - 0.26f, py, p.z, 0.18f, 0.62f, 0.18f, 0.94f, 0.24f, 0.24f, fog, fogNear, fogFar, 0.5f, rotY = deg)
                    drawLit(cylMesh, p.x + 0.26f, py, p.z, 0.18f, 0.62f, 0.18f, 0.94f, 0.24f, 0.24f, fog, fogNear, fogFar, 0.5f, rotY = deg)
                    drawLit(boxMesh, p.x, py + 0.30f, p.z, 0.68f, 0.18f, 0.18f, 0.94f, 0.24f, 0.24f, fog, fogNear, fogFar, 0.5f, rotY = deg)
                    drawLit(boxMesh, p.x - 0.26f, py - 0.34f, p.z, 0.22f, 0.18f, 0.22f, 0.90f, 0.93f, 0.97f, fog, fogNear, fogFar, 0.7f, rotY = deg)
                    drawLit(boxMesh, p.x + 0.26f, py - 0.34f, p.z, 0.22f, 0.18f, 0.22f, 0.90f, 0.93f, 0.97f, fog, fogNear, fogFar, 0.7f, rotY = deg)
                }
                PowerupKind.JETPACK -> {
                    val py = p.y + 0.94f + bob
                    drawLit(cylMesh, p.x - 0.18f, py, p.z, 0.26f, 0.70f, 0.26f, 0.98f, 0.44f, 0.08f, fog, fogNear, fogFar, 0.55f, rotY = deg)
                    drawLit(cylMesh, p.x + 0.18f, py, p.z, 0.26f, 0.70f, 0.26f, 0.98f, 0.44f, 0.08f, fog, fogNear, fogFar, 0.55f, rotY = deg)
                    drawLit(sphereMesh, p.x - 0.18f, py - 0.46f, p.z, 0.22f, 0.32f, 0.22f, 1f, 0.92f, 0.36f, fog, fogNear, fogFar, 0.2f)
                    drawLit(sphereMesh, p.x + 0.18f, py - 0.46f, p.z, 0.22f, 0.32f, 0.22f, 1f, 0.92f, 0.36f, fog, fogNear, fogFar, 0.2f)
                }
                PowerupKind.SHIELD -> {
                    val py = p.y + 0.92f + bob
                    drawLit(sphereMesh, p.x, py, p.z, 0.44f, 0.44f, 0.44f, 0.85f, 0.98f, 1f, fog, fogNear, fogFar, 0.85f)
                    GLES20.glDepthMask(false)
                    drawLit(sphereMesh, p.x, py, p.z, 0.84f, 0.84f, 0.84f, 0.22f, 0.74f, 0.97f, fog, fogNear, fogFar, 0.7f, alpha = 0.42f)
                    GLES20.glDepthMask(true)
                }
                PowerupKind.DOUBLE -> {
                    val py = p.y + 0.92f + bob
                    drawLit(cylMesh, p.x, py, p.z, 0.84f, 0.18f, 0.84f, 0.98f, 0.76f, 0.14f, fog, fogNear, fogFar, 0.72f, rotX = 90f, rotY = deg)
                }
            }
        }

        // 5) Rounded plush 3D Hamster!
        val skin = state.skin
        val hx = if (isCaught) state.alanX - 0.62f else state.playerX
        val hopBob = if (!isCaught && state.playerY <= state.groundY + 0.02f && state.slideTimer <= 0f && state.phase != GamePhase.MENU) {
            abs(sin(state.runTime * 14.5)).toFloat() * 0.16f
        } else if (state.phase == GamePhase.MENU) {
            abs(sin(state.runTime * 6.5)).toFloat() * 0.10f
        } else 0f
        val hy = if (isCaught) 2.52f + abs(sin(state.runTime * 16.0)).toFloat() * 0.10f else state.playerY + hopBob
        val hz = if (isCaught) state.alanZ + 0.22f else 0f
        val squash = if (isCaught) 1f else state.playerSquash
        val syScale = if (state.slideTimer > 0f && !isCaught) 0.56f else squash
        val sxScale = if (state.slideTimer > 0f && !isCaught) 1.24f else 1f / max(0.75f, squash * 0.9f)
        val tiltDeg = Math.toDegrees(state.playerTilt.toDouble()).toFloat()

        // Dynamic ground contact shadow directly beneath hamster (shrinks as hamster jumps higher!)
        if (!isCaught) {
            val hAbove = max(0f, state.playerY - state.groundY)
            val shScale = (1.35f - hAbove * 0.11f).coerceIn(0.45f, 1.35f)
            val shAlpha = (0.48f - hAbove * 0.045f).coerceIn(0.14f, 0.48f)
            drawShadow(hx, state.groundY + 0.03f, hz, shScale, shScale * 1.18f, shAlpha)
        }

        // Body (smooth plush oval, NOT lumpy brain spheres!)
        drawLit(sphereMesh, hx, hy + 0.46f * syScale, hz, 0.96f * sxScale, 0.84f * syScale, 1.18f, skin.baseR, skin.baseG, skin.baseB, fog, fogNear, fogFar, 0.16f, rotZ = -tiltDeg)
        // Soft cream belly
        drawLit(sphereMesh, hx, hy + 0.34f * syScale, hz + 0.08f, 0.68f * sxScale, 0.56f * syScale, 0.86f, 0.99f, 0.95f, 0.88f, fog, fogNear, fogFar, 0.08f, rotZ = -tiltDeg)
        // Coat spot (if multi-color hamster)
        if (skin.hasSpot) {
            drawLit(sphereMesh, hx - 0.16f * sxScale, hy + 0.66f * syScale, hz + 0.08f, 0.50f * sxScale, 0.42f * syScale, 0.58f, skin.spotR, skin.spotG, skin.spotB, fog, fogNear, fogFar, 0.12f, rotZ = -tiltDeg)
        }
        // Subtle rounded cheek puffs + pink ears
        drawLit(sphereMesh, hx - 0.34f * sxScale, hy + 0.50f * syScale, hz - 0.40f, 0.34f, 0.30f * syScale, 0.30f, skin.baseR, skin.baseG, skin.baseB, fog, fogNear, fogFar, 0.1f)
        drawLit(sphereMesh, hx + 0.34f * sxScale, hy + 0.50f * syScale, hz - 0.40f, 0.34f, 0.30f * syScale, 0.30f, skin.baseR, skin.baseG, skin.baseB, fog, fogNear, fogFar, 0.1f)
        drawLit(sphereMesh, hx - 0.28f * sxScale, hy + 0.88f * syScale, hz - 0.22f, 0.24f, 0.26f * syScale, 0.16f, 0.96f, 0.56f, 0.69f, fog, fogNear, fogFar, 0.18f)
        drawLit(sphereMesh, hx + 0.28f * sxScale, hy + 0.88f * syScale, hz - 0.22f, 0.24f, 0.26f * syScale, 0.16f, 0.96f, 0.56f, 0.69f, fog, fogNear, fogFar, 0.18f)
        // Cute face facing forward (-Z), or facing camera (+Z) when held by Alan!
        val faceZ = if (isCaught) hz + 0.52f else hz - 0.52f
        drawLit(sphereMesh, hx - 0.16f, hy + 0.60f * syScale, faceZ, 0.11f, 0.11f, 0.11f, 0.05f, 0.05f, 0.06f, fog, fogNear, fogFar, 0.9f)
        drawLit(sphereMesh, hx + 0.16f, hy + 0.60f * syScale, faceZ, 0.11f, 0.11f, 0.11f, 0.05f, 0.05f, 0.06f, fog, fogNear, fogFar, 0.9f)
        drawLit(sphereMesh, hx, hy + 0.48f * syScale, if (isCaught) hz + 0.58f else hz - 0.58f, 0.12f, 0.09f, 0.09f, 0.98f, 0.48f, 0.62f, fog, fogNear, fogFar, 0.35f)
        // Cute little tail on back
        drawLit(sphereMesh, hx, hy + 0.36f * syScale, if (isCaught) hz - 0.58f else hz + 0.58f, 0.22f, 0.20f, 0.22f, 0.96f, 0.92f, 0.88f, fog, fogNear, fogFar, 0.1f)

        // Running little pink paws
        val pawSwing = sin(state.runTime * 18.0).toFloat() * 0.24f
        if (!isCaught) {
            drawLit(sphereMesh, hx - 0.26f, hy + 0.12f, hz + pawSwing, 0.22f, 0.16f, 0.26f, 0.96f, 0.66f, 0.72f, fog, fogNear, fogFar, 0.15f)
            drawLit(sphereMesh, hx + 0.26f, hy + 0.12f, hz - pawSwing, 0.22f, 0.16f, 0.26f, 0.96f, 0.66f, 0.72f, fog, fogNear, fogFar, 0.15f)
        }

        // Jetpack twin tanks + flickering flame cones while flying!
        if (state.jetpackTime > 0f && !isCaught) {
            drawLit(cylMesh, hx - 0.22f, hy + 0.68f, hz + 0.48f, 0.24f, 0.62f, 0.24f, 0.98f, 0.44f, 0.08f, fog, fogNear, fogFar, 0.55f)
            drawLit(cylMesh, hx + 0.22f, hy + 0.68f, hz + 0.48f, 0.24f, 0.62f, 0.24f, 0.98f, 0.44f, 0.08f, fog, fogNear, fogFar, 0.55f)
            val fLen = 0.45f + abs(sin(state.runTime * 35.0)).toFloat() * 0.28f
            drawLit(sphereMesh, hx - 0.22f, hy + 0.22f, hz + 0.50f, 0.18f, fLen, 0.18f, 1f, 0.90f, 0.28f, fog, fogNear, fogFar, 0.2f)
            drawLit(sphereMesh, hx + 0.22f, hy + 0.22f, hz + 0.50f, 0.18f, fLen, 0.18f, 1f, 0.90f, 0.28f, fog, fogNear, fogFar, 0.2f)
        }

        // Translucent glowing Shield bubble (hamster stays 100% visible inside!)
        if (state.shieldTime > 0f && !isCaught) {
            GLES20.glDepthMask(false)
            drawLit(sphereMesh, hx, hy + 0.52f, hz, 1.54f, 1.44f, 1.66f, 0.22f, 0.74f, 0.97f, fog, fogNear, fogFar, 0.85f, alpha = 0.28f)
            GLES20.glDepthMask(true)
        }

        // 6) Alan H.R Berg — only drawn when close (intro, stumble, or caught!)
        if (state.alanZ < 12.2f || isCaught) {
            val aPhase = state.runTime * 15.0
            val ax = state.alanX
            val az = state.alanZ
            val ay = if (isCaught) 0f else abs(sin(aPhase)).toFloat() * 0.15f
            val legSwing = if (isCaught) 0f else sin(aPhase).toFloat() * 0.28f
            drawShadow(ax, 0.03f, az, 1.35f, 1.35f, 0.44f)

            // Legs
            drawLit(cylMesh, ax - 0.22f, ay + 0.44f, az + legSwing, 0.24f, 0.88f, 0.24f, 0.10f, 0.11f, 0.14f, fog, fogNear, fogFar, 0.15f)
            drawLit(cylMesh, ax + 0.22f, ay + 0.44f, az - legSwing, 0.24f, 0.88f, 0.24f, 0.10f, 0.11f, 0.14f, fog, fogNear, fogFar, 0.15f)
            // Striped #9 Jersey torso
            drawTexLit(boxMesh, ax, ay + 1.34f, az, 0.92f, 0.96f, 0.54f, jerseyTex, floatArrayOf(1f, 1f, 1f), 1f, 1f, fog, fogNear, fogFar)
            // Chest photo emblem (visible when Alan faces camera in CAUGHT/OVER)
            drawUnlitQuad(ax, ay + 1.38f, az + 0.29f, 0.46f, 0.46f, alanTex, 1f)

            // Left arm raises to HOLD the wriggling hamster when caught!
            if (isCaught) {
                drawLit(cylMesh, ax - 0.58f, ay + 2.02f, az + 0.16f, 0.22f, 0.96f, 0.22f, 0.10f, 0.11f, 0.14f, fog, fogNear, fogFar, 0.15f)
            } else {
                drawLit(cylMesh, ax - 0.58f, ay + 1.36f, az - legSwing, 0.22f, 0.78f, 0.22f, 0.10f, 0.11f, 0.14f, fog, fogNear, fogFar, 0.15f)
            }
            // Right arm
            drawLit(cylMesh, ax + 0.58f, ay + 1.36f, az + legSwing, 0.22f, 0.78f, 0.22f, 0.10f, 0.11f, 0.14f, fog, fogNear, fogFar, 0.15f)

            // Sculpted 3D Head with visible forehead, tilted-back hair cap, ears & black-rimmed glasses!
            drawLit(sphereMesh, ax, ay + 2.18f, az, 0.74f, 0.78f, 0.72f, 0.84f, 0.60f, 0.42f, fog, fogNear, fogFar, 0.18f)
            drawLit(sphereMesh, ax, ay + 2.48f, az - 0.04f, 0.76f, 0.36f, 0.68f, 0.09f, 0.07f, 0.06f, fog, fogNear, fogFar, 0.12f)
            drawLit(sphereMesh, ax - 0.38f, ay + 2.18f, az, 0.14f, 0.22f, 0.14f, 0.82f, 0.58f, 0.40f, fog, fogNear, fogFar, 0.15f)
            drawLit(sphereMesh, ax + 0.38f, ay + 2.18f, az, 0.14f, 0.22f, 0.14f, 0.82f, 0.58f, 0.40f, fog, fogNear, fogFar, 0.15f)
            val gz = az + (if (isCaught) 0.34f else -0.34f)
            drawLit(boxMesh, ax - 0.15f, ay + 2.19f, gz, 0.25f, 0.15f, 0.07f, 0.06f, 0.06f, 0.07f, fog, fogNear, fogFar, 0.75f)
            drawLit(boxMesh, ax + 0.15f, ay + 2.19f, gz, 0.25f, 0.15f, 0.07f, 0.06f, 0.06f, 0.07f, fog, fogNear, fogFar, 0.75f)
            drawLit(boxMesh, ax, ay + 2.20f, gz, 0.10f, 0.05f, 0.07f, 0.06f, 0.06f, 0.07f, fog, fogNear, fogFar, 0.75f)
        }
    }

    private fun drawLit(
        mesh: Mesh, x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        fog: FloatArray, fogNear: Float, fogFar: Float,
        spec: Float = 0.2f, alpha: Float = 1f,
        rotX: Float = 0f, rotY: Float = 0f, rotZ: Float = 0f
    ) {
        buildMvp(x, y, z, sx, sy, sz, rotX, rotY, rotZ)
        GLES20.glUseProgram(litProg)
        GLES20.glEnableVertexAttribArray(litPos)
        GLES20.glVertexAttribPointer(litPos, 3, GLES20.GL_FLOAT, false, 0, mesh.posBuf)
        GLES20.glEnableVertexAttribArray(litNorm)
        GLES20.glVertexAttribPointer(litNorm, 3, GLES20.GL_FLOAT, false, 0, mesh.normBuf)
        GLES20.glUniformMatrix4fv(litMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litModel, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(litCol, r, g, b, alpha)
        GLES20.glUniform3f(litFogCol, fog[0], fog[1], fog[2])
        GLES20.glUniform2f(litFogRange, fogNear, fogFar)
        GLES20.glUniform1f(litSpec, spec)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertCount)
        GLES20.glDisableVertexAttribArray(litPos)
        GLES20.glDisableVertexAttribArray(litNorm)
    }

    private fun drawTexLit(
        mesh: Mesh, x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        texId: Int, tint: FloatArray, uvX: Float, uvY: Float,
        fog: FloatArray, fogNear: Float, fogFar: Float
    ) {
        buildMvp(x, y, z, sx, sy, sz, 0f, 0f, 0f)
        GLES20.glUseProgram(texLitProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(tlTex, 0)
        GLES20.glEnableVertexAttribArray(tlPos)
        GLES20.glVertexAttribPointer(tlPos, 3, GLES20.GL_FLOAT, false, 0, mesh.posBuf)
        GLES20.glEnableVertexAttribArray(tlNorm)
        GLES20.glVertexAttribPointer(tlNorm, 3, GLES20.GL_FLOAT, false, 0, mesh.normBuf)
        GLES20.glEnableVertexAttribArray(tlUv)
        GLES20.glVertexAttribPointer(tlUv, 2, GLES20.GL_FLOAT, false, 0, mesh.uvBuf)
        GLES20.glUniformMatrix4fv(tlMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(tlModel, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(tlTint, tint[0], tint[1], tint[2])
        GLES20.glUniform2f(tlUvScale, uvX, uvY)
        GLES20.glUniform3f(tlFogCol, fog[0], fog[1], fog[2])
        GLES20.glUniform2f(tlFogRange, fogNear, fogFar)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertCount)
        GLES20.glDisableVertexAttribArray(tlPos)
        GLES20.glDisableVertexAttribArray(tlNorm)
        GLES20.glDisableVertexAttribArray(tlUv)
    }

    private fun drawBottle(x: Float, y: Float, z: Float, spin: Float, fog: FloatArray, fogNear: Float, fogFar: Float) {
        val deg = Math.toDegrees(spin.toDouble()).toFloat()
        buildMvp(x, y, z, 0.56f, 0.98f, 0.56f, 0f, deg, 0f)
        GLES20.glUseProgram(bottleProg)
        GLES20.glEnableVertexAttribArray(btPos)
        GLES20.glVertexAttribPointer(btPos, 3, GLES20.GL_FLOAT, false, 0, bottleMesh.posBuf)
        GLES20.glEnableVertexAttribArray(btNorm)
        GLES20.glVertexAttribPointer(btNorm, 3, GLES20.GL_FLOAT, false, 0, bottleMesh.normBuf)
        GLES20.glUniformMatrix4fv(btMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(btModel, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(btFogCol, fog[0], fog[1], fog[2])
        GLES20.glUniform2f(btFogRange, fogNear, fogFar)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, bottleMesh.vertCount)
        GLES20.glDisableVertexAttribArray(btPos)
        GLES20.glDisableVertexAttribArray(btNorm)

        // Brushed steel collar + matte black insulated cap
        drawLit(cylMesh, x, y + 0.54f, z, 0.34f, 0.14f, 0.34f, 0.90f, 0.93f, 0.97f, fog, fogNear, fogFar, 0.85f)
        drawLit(cylMesh, x, y + 0.69f, z, 0.36f, 0.18f, 0.36f, 0.08f, 0.10f, 0.14f, fog, fogNear, fogFar, 0.35f)
    }

    private fun drawShadow(x: Float, y: Float, z: Float, sx: Float, sz: Float, alpha: Float) {
        GLES20.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sz, 1f)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)
        drawUnlitQuadMatrix(shadowTex, alpha)
        GLES20.glDepthMask(true)
    }

    private fun drawUnlitQuad(x: Float, y: Float, z: Float, sx: Float, sy: Float, texId: Int, alpha: Float) {
        buildMvp(x, y, z, sx, sy, 1f, 0f, 0f, 0f)
        drawUnlitQuadMatrix(texId, alpha)
    }

    private fun drawUnlitQuadMatrix(texId: Int, alpha: Float) {
        GLES20.glUseProgram(unlitTexProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(utTex, 0)
        GLES20.glUniform1f(utAlpha, alpha)
        GLES20.glEnableVertexAttribArray(utPos)
        GLES20.glVertexAttribPointer(utPos, 3, GLES20.GL_FLOAT, false, 0, quadMesh.posBuf)
        GLES20.glEnableVertexAttribArray(utUv)
        GLES20.glVertexAttribPointer(utUv, 2, GLES20.GL_FLOAT, false, 0, quadMesh.uvBuf)
        GLES20.glUniformMatrix4fv(utMvp, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, quadMesh.vertCount)
        GLES20.glDisableVertexAttribArray(utPos)
        GLES20.glDisableVertexAttribArray(utUv)
    }

    private fun buildMvp(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, rotX: Float, rotY: Float, rotZ: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        if (rotX != 0f) Matrix.rotateM(modelMatrix, 0, rotX, 1f, 0f, 0f)
        if (rotZ != 0f) Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)
    }

    // ---- Procedural OpenGL Mesh Builders ----

    private fun buildBoxMesh(): Mesh {
        val faces = arrayOf(
            floatArrayOf(0f, 0f, 1f,  -0.5f,-0.5f, 0.5f,  0.5f,-0.5f, 0.5f,  0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f),
            floatArrayOf(0f, 0f,-1f,   0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f, 0.5f,-0.5f,  0.5f, 0.5f,-0.5f),
            floatArrayOf(0f, 1f, 0f,  -0.5f, 0.5f, 0.5f,  0.5f, 0.5f, 0.5f,  0.5f, 0.5f,-0.5f, -0.5f, 0.5f,-0.5f),
            floatArrayOf(0f,-1f, 0f,  -0.5f,-0.5f,-0.5f,  0.5f,-0.5f,-0.5f,  0.5f,-0.5f, 0.5f, -0.5f,-0.5f, 0.5f),
            floatArrayOf(-1f,0f, 0f,  -0.5f,-0.5f,-0.5f, -0.5f,-0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f,-0.5f),
            floatArrayOf(1f, 0f, 0f,   0.5f,-0.5f, 0.5f,  0.5f,-0.5f,-0.5f,  0.5f, 0.5f,-0.5f,  0.5f, 0.5f, 0.5f)
        )
        val pos = FloatArray(36 * 3)
        val norm = FloatArray(36 * 3)
        val uv = FloatArray(36 * 2)
        val idx = intArrayOf(0, 1, 2, 0, 2, 3)
        val uvs = arrayOf(0f to 1f, 1f to 1f, 1f to 0f, 0f to 0f)
        var p = 0; var u = 0
        for (f in faces) {
            for (k in idx) {
                pos[p] = f[3 + k * 3]; pos[p + 1] = f[4 + k * 3]; pos[p + 2] = f[5 + k * 3]
                norm[p] = f[0]; norm[p + 1] = f[1]; norm[p + 2] = f[2]
                uv[u] = uvs[k].first; uv[u + 1] = uvs[k].second
                p += 3; u += 2
            }
        }
        return Mesh(makeBuffer(pos), makeBuffer(norm), makeBuffer(uv), 36)
    }

    private fun buildSphereMesh(stacks: Int, slices: Int): Mesh {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val uv = ArrayList<Float>()
        fun push(st: Int, sl: Int) {
            val phi = PI * st / stacks
            val theta = 2.0 * PI * sl / slices
            val x = (sin(phi) * cos(theta)).toFloat()
            val y = cos(phi).toFloat()
            val z = (sin(phi) * sin(theta)).toFloat()
            pos.add(x * 0.5f); pos.add(y * 0.5f); pos.add(z * 0.5f)
            norm.add(x); norm.add(y); norm.add(z)
            uv.add(sl.toFloat() / slices); uv.add(st.toFloat() / stacks)
        }
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                push(st, sl); push(st + 1, sl); push(st + 1, sl + 1)
                push(st, sl); push(st + 1, sl + 1); push(st, sl + 1)
            }
        }
        return Mesh(makeBuffer(pos.toFloatArray()), makeBuffer(norm.toFloatArray()), makeBuffer(uv.toFloatArray()), pos.size / 3)
    }

    private fun buildCylinderMesh(slices: Int): Mesh {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val uv = ArrayList<Float>()
        for (i in 0 until slices) {
            val a0 = (2.0 * PI * i / slices)
            val a1 = (2.0 * PI * (i + 1) / slices)
            val x0 = cos(a0).toFloat() * 0.5f; val z0 = sin(a0).toFloat() * 0.5f
            val x1 = cos(a1).toFloat() * 0.5f; val z1 = sin(a1).toFloat() * 0.5f
            val nx0 = cos(a0).toFloat(); val nz0 = sin(a0).toFloat()
            val nx1 = cos(a1).toFloat(); val nz1 = sin(a1).toFloat()
            // Side quad
            pos.addAll(listOf(x0,-0.5f,z0, x1,-0.5f,z1, x1,0.5f,z1, x0,-0.5f,z0, x1,0.5f,z1, x0,0.5f,z0))
            norm.addAll(listOf(nx0,0f,nz0, nx1,0f,nz1, nx1,0f,nz1, nx0,0f,nz0, nx1,0f,nz1, nx0,0f,nz0))
            repeat(6) { uv.add(0f); uv.add(0f) }
            // Top cap
            pos.addAll(listOf(0f,0.5f,0f, x0,0.5f,z0, x1,0.5f,z1))
            norm.addAll(listOf(0f,1f,0f, 0f,1f,0f, 0f,1f,0f))
            repeat(3) { uv.add(0f); uv.add(0f) }
            // Bottom cap
            pos.addAll(listOf(0f,-0.5f,0f, x1,-0.5f,z1, x0,-0.5f,z0))
            norm.addAll(listOf(0f,-1f,0f, 0f,-1f,0f, 0f,-1f,0f))
            repeat(3) { uv.add(0f); uv.add(0f) }
        }
        return Mesh(makeBuffer(pos.toFloatArray()), makeBuffer(norm.toFloatArray()), makeBuffer(uv.toFloatArray()), pos.size / 3)
    }

    private fun buildBottleMesh(slices: Int): Mesh {
        // Real stainless-steel water flask profile (y, radius)
        val rings = arrayOf(
            -0.50f to 0.34f,
            -0.46f to 0.44f,
             0.18f to 0.45f,
             0.34f to 0.36f,
             0.46f to 0.28f,
             0.52f to 0.29f
        )
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val uv = ArrayList<Float>()
        for (r in 0 until rings.size - 1) {
            val (y0, rad0) = rings[r]
            val (y1, rad1) = rings[r + 1]
            for (i in 0 until slices) {
                val a0 = 2.0 * PI * i / slices
                val a1 = 2.0 * PI * (i + 1) / slices
                val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat()
                val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()
                pos.addAll(listOf(
                    c0*rad0, y0, s0*rad0,  c1*rad0, y0, s1*rad0,  c1*rad1, y1, s1*rad1,
                    c0*rad0, y0, s0*rad0,  c1*rad1, y1, s1*rad1,  c0*rad1, y1, s0*rad1
                ))
                norm.addAll(listOf(
                    c0, 0.2f, s0,  c1, 0.2f, s1,  c1, 0.25f, s1,
                    c0, 0.2f, s0,  c1, 0.25f, s1,  c0, 0.25f, s0
                ))
                repeat(6) { uv.add(0f); uv.add(0f) }
            }
        }
        return Mesh(makeBuffer(pos.toFloatArray()), makeBuffer(norm.toFloatArray()), makeBuffer(uv.toFloatArray()), pos.size / 3)
    }

    private fun buildQuadMesh(): Mesh {
        val pos = floatArrayOf(-0.5f,-0.5f,0f, 0.5f,-0.5f,0f, 0.5f,0.5f,0f, -0.5f,-0.5f,0f, 0.5f,0.5f,0f, -0.5f,0.5f,0f)
        val norm = FloatArray(18) { if (it % 3 == 2) 1f else 0f }
        val uv = floatArrayOf(0f,1f, 1f,1f, 1f,0f, 0f,1f, 1f,0f, 0f,0f)
        return Mesh(makeBuffer(pos), makeBuffer(norm), makeBuffer(uv), 6)
    }

    // ---- Procedural Canvas Textures ----

    private fun makeWoodFloorBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        c.drawColor(Color.WHITE)
        for (row in 0 until 8) {
            val shade = 218 + (row % 3) * 14
            p.color = Color.rgb(shade, shade - 8, shade - 16)
            c.drawRect(0f, row * 32f, 256f, row * 32f + 30f, p)
            p.color = Color.argb(75, 90, 58, 30)
            c.drawRect(0f, row * 32f + 30f, 256f, row * 32f + 32f, p)
            val seamX = ((row * 73) % 200) + 28f
            c.drawRect(seamX, row * 32f, seamX + 2f, row * 32f + 32f, p)
        }
        return bmp
    }

    private fun makeRugBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        c.drawColor(Color.rgb(228, 218, 206))
        // Woven crosshatch threads
        p.color = Color.argb(35, 0, 0, 0)
        for (i in 0 until 256 step 8) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), 256f, p)
            c.drawLine(0f, i.toFloat(), 256f, i.toFloat(), p)
        }
        // Ornamental gold runner borders
        p.color = Color.rgb(252, 224, 128)
        c.drawRect(14f, 0f, 24f, 256f, p)
        c.drawRect(232f, 0f, 242f, 256f, p)
        return bmp
    }

    private fun makeWallBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        c.drawColor(Color.rgb(245, 240, 232))
        p.color = Color.argb(26, 80, 60, 40)
        for (x in 0 until 256 step 64) {
            c.drawRect(x.toFloat(), 0f, x + 4f, 256f, p)
        }
        p.color = Color.argb(20, 120, 95, 70)
        c.drawRect(0f, 124f, 256f, 132f, p)
        return bmp
    }

    private fun makeMarbleBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.rgb(244, 247, 250))
        p.color = Color.argb(38, 120, 140, 165)
        p.strokeWidth = 4f
        c.drawLine(0f, 40f, 256f, 140f, p)
        c.drawLine(0f, 180f, 256f, 95f, p)
        p.strokeWidth = 2f
        c.drawLine(40f, 0f, 185f, 256f, p)
        return bmp
    }

    private fun makeWindowBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        c.drawColor(Color.rgb(255, 247, 212))
        p.color = Color.rgb(186, 230, 253)
        c.drawRect(10f, 10f, 118f, 118f, p)
        // Bright diagonal sunbeam sheen
        p.color = Color.argb(145, 255, 255, 255)
        c.drawRect(18f, 10f, 38f, 118f, p)
        // Wooden mullions
        p.color = Color.rgb(120, 74, 38)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 10f
        c.drawRect(5f, 5f, 123f, 123f, p)
        p.strokeWidth = 6f
        c.drawLine(64f, 0f, 64f, 128f, p)
        c.drawLine(0f, 64f, 128f, 64f, p)
        return bmp
    }

    private fun makeShadowBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(64f, 64f, 60f, Color.argb(215, 20, 12, 8), Color.argb(0, 20, 12, 8), Shader.TileMode.CLAMP)
        c.drawCircle(64f, 64f, 60f, p)
        return bmp
    }

    private fun makeJerseyBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        c.drawColor(Color.rgb(248, 248, 250))
        p.color = Color.rgb(24, 24, 28)
        for (x in 0 until 128 step 32) {
            c.drawRect(x.toFloat(), 0f, x + 16f, 128f, p)
        }
        return bmp
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun loadDrawableTexture(resId: Int): Int {
        val bmp = BitmapFactory.decodeResource(context.resources, resId)
        return uploadBitmap(bmp, repeat = false)
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also { GLES20.glShaderSource(it, vsSrc); GLES20.glCompileShader(it) }
        val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also { GLES20.glShaderSource(it, fsSrc); GLES20.glCompileShader(it) }
        return GLES20.glCreateProgram().also { GLES20.glAttachShader(it, vs); GLES20.glAttachShader(it, fs); GLES20.glLinkProgram(it) }
    }

    private fun makeBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(arr); position(0) }

    companion object {
        private val LIT_VS = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            attribute vec4 aPos;
            attribute vec3 aNormal;
            varying vec3 vN;
            varying float vDepth;
            void main() {
                vec4 clip = uMVP * aPos;
                vN = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);
                vDepth = clip.z;
                gl_Position = clip;
            }
        """.trimIndent()

        private val LIT_FS = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uFogColor;
            uniform vec2 uFogRange;
            uniform float uSpec;
            varying vec3 vN;
            varying float vDepth;
            void main() {
                vec3 n = normalize(vN);
                vec3 sun = normalize(vec3(0.45, 0.85, 0.55));
                float diff = max(dot(n, sun), 0.0);
                float hemi = n.y * 0.16 + 0.16;
                vec3 halfV = normalize(sun + vec3(0.0, 0.35, 1.0));
                float spec = pow(max(dot(n, halfV), 0.0), 18.0) * uSpec;
                vec3 lit = uColor.rgb * (0.48 + hemi + diff * 0.62) + vec3(spec);
                float fogF = clamp((vDepth - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(lit, uFogColor, fogF), uColor.a);
            }
        """.trimIndent()

        private val TEX_LIT_VS = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform vec2 uUVScale;
            attribute vec4 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUV;
            varying vec3 vN;
            varying vec2 vUV;
            varying float vDepth;
            void main() {
                vec4 clip = uMVP * aPos;
                vN = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);
                vUV = aUV * uUVScale;
                vDepth = clip.z;
                gl_Position = clip;
            }
        """.trimIndent()

        private val TEX_LIT_FS = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform vec3 uFogColor;
            uniform vec2 uFogRange;
            varying vec3 vN;
            varying vec2 vUV;
            varying float vDepth;
            void main() {
                vec3 n = normalize(vN);
                vec3 sun = normalize(vec3(0.45, 0.85, 0.55));
                float diff = max(dot(n, sun), 0.0);
                vec3 tex = texture2D(uTex, vUV).rgb * uTint;
                vec3 lit = tex * (0.58 + diff * 0.50 + n.y * 0.12);
                float fogF = clamp((vDepth - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(lit, uFogColor, fogF), 1.0);
            }
        """.trimIndent()

        private val BOTTLE_VS = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            attribute vec4 aPos;
            attribute vec3 aNormal;
            varying vec3 vN;
            varying float vY;
            varying float vDepth;
            void main() {
                vec4 clip = uMVP * aPos;
                vN = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);
                vY = aPos.y + 0.5;
                vDepth = clip.z;
                gl_Position = clip;
            }
        """.trimIndent()

        private val BOTTLE_FS = """
            precision mediump float;
            uniform vec3 uFogColor;
            uniform vec2 uFogRange;
            varying vec3 vN;
            varying float vY;
            varying float vDepth;
            void main() {
                vec3 n = normalize(vN);
                vec3 pink = vec3(0.96, 0.25, 0.58);
                vec3 purple = vec3(0.66, 0.33, 0.97);
                vec3 blue = vec3(0.18, 0.74, 0.98);
                vec3 base = vY > 0.5 ? mix(purple, pink, (vY - 0.5) * 2.0) : mix(blue, purple, vY * 2.0);
                vec3 sun = normalize(vec3(0.45, 0.85, 0.65));
                float diff = max(dot(n, sun), 0.0);
                float spec = pow(max(dot(n, normalize(sun + vec3(0.0, 0.2, 1.0))), 0.0), 26.0) * 0.85;
                float rim = pow(1.0 - max(n.z, 0.0), 2.5) * 0.28;
                vec3 lit = base * (0.62 + diff * 0.45) + vec3(spec) + pink * rim;
                float fogF = clamp((vDepth - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(lit, uFogColor, fogF), 1.0);
            }
        """.trimIndent()

        private val UNLIT_TEX_VS = """
            uniform mat4 uMVP;
            attribute vec4 aPos;
            attribute vec2 aUV;
            varying vec2 vUV;
            void main() {
                vUV = aUV;
                gl_Position = uMVP * aPos;
            }
        """.trimIndent()

        private val UNLIT_TEX_FS = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform float uAlpha;
            varying vec2 vUV;
            void main() {
                vec4 c = texture2D(uTex, vUV);
                gl_FragColor = vec4(c.rgb, c.a * uAlpha);
            }
        """.trimIndent()
    }
}
