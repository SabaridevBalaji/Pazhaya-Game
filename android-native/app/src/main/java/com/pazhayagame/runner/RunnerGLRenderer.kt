package com.pazhayagame.runner

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.sin

class RunnerGLRenderer(
    private val context: Context,
    private val state: RunnerState
) : GLSurfaceView.Renderer {

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tmpMatrix = FloatArray(16)

    private var colorProgram = 0
    private var colorPosLoc = 0
    private var colorMvpLoc = 0
    private var colorColLoc = 0
    private var bottleProgram = 0
    private var bottlePosLoc = 0
    private var bottleMvpLoc = 0
    private var texProgram = 0
    private var texPosLoc = 0
    private var texUvLoc = 0
    private var texMvpLoc = 0
    private var texSamplerLoc = 0
    private var alanTextureId = 0

    private lateinit var cubeBuf: FloatBuffer
    private lateinit var quadBuf: FloatBuffer
    private var lastFrameNs = System.nanoTime()

    // 4 Rotating house zones (Living Room -> Kitchen -> Sunset Veranda -> Cozy Loft!)
    private data class Zone(val wall: FloatArray, val base: FloatArray, val rug: FloatArray, val floor: FloatArray, val arch: FloatArray)
    private val zones = arrayOf(
        Zone(floatArrayOf(0.95f, 0.89f, 0.77f), floatArrayOf(0.62f, 0.42f, 0.24f), floatArrayOf(0.55f, 0.24f, 0.21f), floatArrayOf(0.76f, 0.54f, 0.34f), floatArrayOf(0.36f, 0.21f, 0.10f)),
        Zone(floatArrayOf(0.86f, 0.99f, 0.91f), floatArrayOf(0.28f, 0.33f, 0.41f), floatArrayOf(0.06f, 0.46f, 0.43f), floatArrayOf(0.90f, 0.92f, 0.94f), floatArrayOf(0.20f, 0.25f, 0.33f)),
        Zone(floatArrayOf(0.99f, 0.84f, 0.67f), floatArrayOf(0.49f, 0.18f, 0.07f), floatArrayOf(0.71f, 0.33f, 0.04f), floatArrayOf(0.76f, 0.54f, 0.36f), floatArrayOf(0.27f, 0.10f, 0.01f)),
        Zone(floatArrayOf(0.87f, 0.84f, 0.99f), floatArrayOf(0.26f, 0.22f, 0.79f), floatArrayOf(0.43f, 0.16f, 0.85f), floatArrayOf(0.72f, 0.64f, 0.55f), floatArrayOf(0.19f, 0.18f, 0.51f))
    )

    private val cubeVerts = floatArrayOf(
        -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,
        -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
         0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
         0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
        -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,
        -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
        -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,
        -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,
        -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
        -0.5f, -0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f,
         0.5f, -0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
         0.5f, -0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f
    )

    private val quadVerts = floatArrayOf(
        -0.5f, -0.5f, 0f, 0f, 1f,
         0.5f, -0.5f, 0f, 1f, 1f,
         0.5f,  0.5f, 0f, 1f, 0f,
        -0.5f, -0.5f, 0f, 0f, 1f,
         0.5f,  0.5f, 0f, 1f, 0f,
        -0.5f,  0.5f, 0f, 0f, 0f
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.95f, 0.87f, 0.75f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        cubeBuf = makeBuffer(cubeVerts)
        quadBuf = makeBuffer(quadVerts)

        colorProgram = buildProgram(
            """
            uniform mat4 uMVP;
            attribute vec4 aPos;
            varying float vLocalY;
            varying float vLocalX;
            void main() {
                vLocalY = aPos.y;
                vLocalX = aPos.x;
                gl_Position = uMVP * aPos;
            }
            """.trimIndent(),
            """
            precision mediump float;
            uniform vec4 uColor;
            varying float vLocalY;
            varying float vLocalX;
            void main() {
                float shade = 0.80 + (vLocalY + 0.5) * 0.30 + (vLocalX * 0.08);
                gl_FragColor = vec4(uColor.rgb * shade, uColor.a);
            }
            """.trimIndent()
        )

        bottleProgram = buildProgram(
            """
            uniform mat4 uMVP;
            attribute vec4 aPos;
            varying float vY;
            varying float vX;
            void main() {
                vY = aPos.y + 0.5;
                vX = aPos.x + 0.5;
                gl_Position = uMVP * aPos;
            }
            """.trimIndent(),
            """
            precision mediump float;
            varying float vY;
            varying float vX;
            void main() {
                vec3 pink = vec3(0.96, 0.31, 0.64);
                vec3 purple = vec3(0.66, 0.33, 0.97);
                vec3 blue = vec3(0.22, 0.74, 0.97);
                vec3 col = vY > 0.5 ? mix(purple, pink, (vY - 0.5) * 2.0) : mix(blue, purple, vY * 2.0);
                float sheen = smoothstep(0.18, 0.30, vX) * (1.0 - smoothstep(0.30, 0.44, vX)) * 0.45;
                gl_FragColor = vec4(col + vec3(sheen), 1.0);
            }
            """.trimIndent()
        )

        texProgram = buildProgram(
            """
            uniform mat4 uMVP;
            attribute vec4 aPos;
            attribute vec2 aUV;
            varying vec2 vUV;
            void main() {
                vUV = aUV;
                gl_Position = uMVP * aPos;
            }
            """.trimIndent(),
            """
            precision mediump float;
            uniform sampler2D uTex;
            varying vec2 vUV;
            void main() {
                gl_FragColor = texture2D(uTex, vUV);
            }
            """.trimIndent()
        )

        alanTextureId = loadTexture(R.drawable.alan_face)
        colorPosLoc = GLES20.glGetAttribLocation(colorProgram, "aPos")
        colorMvpLoc = GLES20.glGetUniformLocation(colorProgram, "uMVP")
        colorColLoc = GLES20.glGetUniformLocation(colorProgram, "uColor")
        bottlePosLoc = GLES20.glGetAttribLocation(bottleProgram, "aPos")
        bottleMvpLoc = GLES20.glGetUniformLocation(bottleProgram, "uMVP")
        texPosLoc = GLES20.glGetAttribLocation(texProgram, "aPos")
        texUvLoc = GLES20.glGetAttribLocation(texProgram, "aUV")
        texMvpLoc = GLES20.glGetUniformLocation(texProgram, "uMVP")
        texSamplerLoc = GLES20.glGetUniformLocation(texProgram, "uTex")
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 66f, ratio, 0.1f, 110f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = (now - lastFrameNs) / 1_000_000_000f
        lastFrameNs = now
        state.update(dt)

        val zone = zones[((state.recycledSegments / 2) % zones.size)]
        GLES20.glClearColor(zone.wall[0], zone.wall[1], zone.wall[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val sx = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.9f else 0f
        val sy = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.7f else 0f
        if (state.phase == GamePhase.CAUGHT || state.phase == GamePhase.OVER) {
            Matrix.setLookAtM(viewMatrix, 0, sx, 2.55f + sy, 5.4f, 0f, 2.0f, 1.2f, 0f, 1f, 0f)
        } else if (state.phase == GamePhase.MENU) {
            val ox = sin(state.runTime * 0.45).toFloat() * 1.5f
            Matrix.setLookAtM(viewMatrix, 0, ox, 3.8f, 7.6f, 0f, 1.1f, -0.4f, 0f, 1f, 0f)
        } else {
            val camZ = if (state.jetpackTime > 0f) 12.6f else 11.6f
            Matrix.setLookAtM(
                viewMatrix, 0,
                state.playerX * 0.36f + sx, 6.2f + state.playerY * 0.52f + sy, camZ,
                state.playerX * 0.45f, 1.4f + state.playerY * 0.48f, -12f,
                0f, 1f, 0f
            )
        }

        // Towering 3-story open mansion hallway with exact lane divider strips!
        for (i in 0 until RunnerConfig.SEG_COUNT) {
            val segZ = -i * RunnerConfig.SEG_LEN + 8f + state.scrollZ
            val hw = RunnerConfig.HALL_HALF_W
            drawBox(0f, -0.25f, segZ, hw * 2f, 0.5f, RunnerConfig.SEG_LEN, zone.floor[0], zone.floor[1], zone.floor[2])
            // Exact lane dividers at -LANE_WIDTH/2 and +LANE_WIDTH/2
            drawBox(-RunnerConfig.LANE_WIDTH * 0.5f, 0.02f, segZ, 0.12f, 0.04f, RunnerConfig.SEG_LEN, 1f, 0.96f, 0.8f)
            drawBox(RunnerConfig.LANE_WIDTH * 0.5f, 0.02f, segZ, 0.12f, 0.04f, RunnerConfig.SEG_LEN, 1f, 0.96f, 0.8f)
            // Center woven rug
            drawBox(0f, 0.01f, segZ, RunnerConfig.LANE_WIDTH - 0.35f, 0.03f, RunnerConfig.SEG_LEN - 0.4f, zone.rug[0], zone.rug[1], zone.rug[2])
            // 3-story walls + two balcony rails
            drawBox(-hw - 0.35f, 11f, segZ, 0.7f, 22f, RunnerConfig.SEG_LEN, zone.wall[0], zone.wall[1], zone.wall[2])
            drawBox(hw + 0.35f, 11f, segZ, 0.7f, 22f, RunnerConfig.SEG_LEN, zone.wall[0], zone.wall[1], zone.wall[2])
            drawBox(-hw - 0.3f, 0.9f, segZ, 0.76f, 1.8f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            drawBox(hw + 0.3f, 0.9f, segZ, 0.76f, 1.8f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            drawBox(-hw - 0.25f, 6.2f, segZ, 0.9f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            drawBox(hw + 0.25f, 6.2f, segZ, 0.9f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            drawBox(-hw - 0.25f, 12.6f, segZ, 0.9f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            drawBox(hw + 0.25f, 12.6f, segZ, 0.9f, 0.42f, RunnerConfig.SEG_LEN, zone.base[0], zone.base[1], zone.base[2])
            // Tall sunlit windows (3 tiers, both walls)
            drawBox(-hw + 0.04f, 3.6f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            drawBox(-hw + 0.04f, 9.4f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            drawBox(-hw + 0.04f, 15.8f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            drawBox(hw - 0.04f, 3.6f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            drawBox(hw - 0.04f, 9.4f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            drawBox(hw - 0.04f, 15.8f, segZ, 0.08f, 2.8f, 3.8f, 1f, 0.97f, 0.84f)
            // Towering doorway arch frame
            val dz = segZ - RunnerConfig.SEG_LEN * 0.5f
            drawBox(-hw + 0.22f, 4.8f, dz, 0.65f, 9.6f, 0.88f, zone.arch[0], zone.arch[1], zone.arch[2])
            drawBox(hw - 0.22f, 4.8f, dz, 0.65f, 9.6f, 0.88f, zone.arch[0], zone.arch[1], zone.arch[2])
            drawBox(0f, 9.6f, dz, hw * 2f, 0.82f, 0.9f, zone.arch[0], zone.arch[1], zone.arch[2])
        }

        // Playable 3D Hamster (dangles in Alan's raised hand when caught!)
        val skin = state.skin
        val isCaught = state.phase == GamePhase.CAUGHT || state.phase == GamePhase.OVER
        val hx = if (isCaught) state.alanX - 0.58f else state.playerX
        val hy = if (isCaught) 2.55f + abs(sin(state.runTime * 16)).toFloat() * 0.08f else state.playerY + (if (state.playerY <= state.groundY + 0.01f && state.slideTimer <= 0f) abs(sin(state.runTime * 13)).toFloat() * 0.16f else 0f)
        val hz = if (isCaught) state.alanZ + 0.18f else 0f
        val syScale = if (state.slideTimer > 0f && !isCaught) 0.52f else 1.0f

        drawBox(hx, hy + 0.48f * syScale, hz, 0.96f, 0.82f * syScale, 1.15f, skin.baseR, skin.baseG, skin.baseB)
        if (skin.hasSpot) {
            drawBox(hx - 0.18f, hy + 0.66f * syScale, hz + 0.08f, 0.46f, 0.44f * syScale, 0.54f, skin.spotR, skin.spotG, skin.spotB)
        }
        drawBox(hx - 0.28f, hy + 0.96f * syScale, hz - 0.25f, 0.22f, 0.22f * syScale, 0.22f, 0.95f, 0.56f, 0.69f)
        drawBox(hx + 0.28f, hy + 0.96f * syScale, hz - 0.25f, 0.22f, 0.22f * syScale, 0.22f, 0.95f, 0.56f, 0.69f)

        // Jetpack twin tanks when soaring!
        if (state.jetpackTime > 0f && !isCaught) {
            drawBox(hx - 0.22f, hy + 0.68f, hz + 0.45f, 0.24f, 0.56f, 0.24f, 0.98f, 0.45f, 0.09f)
            drawBox(hx + 0.22f, hy + 0.68f, hz + 0.45f, 0.24f, 0.56f, 0.24f, 0.98f, 0.45f, 0.09f)
            drawBox(hx - 0.22f, hy + 0.25f, hz + 0.52f, 0.16f, 0.42f, 0.16f, 1f, 0.94f, 0.54f)
            drawBox(hx + 0.22f, hy + 0.25f, hz + 0.52f, 0.16f, 0.42f, 0.16f, 1f, 0.94f, 0.54f)
        }
        // Shield bubble ring indicator (translucent, no depth write!)
        if (state.shieldTime > 0f && !isCaught) {
            GLES20.glDepthMask(false)
            drawBox(hx, hy + 0.55f, hz, 1.48f, 1.48f, 1.48f, 0.22f, 0.74f, 0.97f, 0.32f)
            GLES20.glDepthMask(true)
        }

        // Draw Alan H.R Berg only when visible (menu, intro, stumble, or caught!)
        if (state.alanZ < 11.4f || isCaught || state.phase == GamePhase.MENU) {
            val aPhase = state.runTime * 15.0
            val ax = state.alanX
            val az = state.alanZ
            val ay = if (isCaught) 0f else abs(sin(aPhase)).toFloat() * 0.14f
            val legSwing = if (isCaught) 0f else sin(aPhase).toFloat() * 0.22f
            drawBox(ax - 0.22f, ay + 0.44f, az + legSwing, 0.25f, 0.88f, 0.25f, 0.1f, 0.1f, 0.12f)
            drawBox(ax + 0.22f, ay + 0.44f, az - legSwing, 0.25f, 0.88f, 0.25f, 0.1f, 0.1f, 0.12f)
            drawBox(ax, ay + 1.34f, az, 0.88f, 0.94f, 0.52f, 0.97f, 0.97f, 0.98f)
            // Left arm raised holding hamster when caught!
            if (isCaught) {
                drawBox(ax - 0.58f, ay + 2.1f, az + 0.18f, 0.24f, 0.95f, 0.24f, 0.1f, 0.1f, 0.12f)
            } else {
                drawBox(ax - 0.58f, ay + 1.38f, az - legSwing, 0.22f, 0.72f, 0.22f, 0.1f, 0.1f, 0.12f)
            }
            // Right arm
            drawBox(ax + 0.58f, ay + 1.38f, az + legSwing, 0.22f, 0.72f, 0.22f, 0.1f, 0.1f, 0.12f)
            // 3D Head with visible forehead, tilted-back hair cap & black-rimmed glasses!
            drawBox(ax, ay + 2.16f, az, 0.68f, 0.70f, 0.66f, 0.83f, 0.59f, 0.42f)
            drawBox(ax, ay + 2.52f, az + 0.08f, 0.72f, 0.20f, 0.64f, 0.10f, 0.08f, 0.07f)
            drawBox(ax - 0.15f, ay + 2.18f, az + (if (isCaught) 0.35f else -0.35f), 0.24f, 0.16f, 0.06f, 0.07f, 0.07f, 0.08f)
            drawBox(ax + 0.15f, ay + 2.18f, az + (if (isCaught) 0.35f else -0.35f), 0.24f, 0.16f, 0.06f, 0.07f, 0.07f, 0.08f)
            // Photo emblem on front chest/face when facing camera
            drawTexturedHead(ax, ay + 1.38f, az + 0.28f, 0.48f, alanTextureId)
        }

        val obsSnap: List<ObstacleEntity>
        val flaskSnap: List<FlaskEntity>
        val puSnap: List<PowerupEntity>
        synchronized(state) {
            obsSnap = state.obstacles.toList()
            flaskSnap = state.flasks.toList()
            puSnap = state.powerups.toList()
        }

        for (o in obsSnap) {
            val ox = RunnerConfig.LANE_X[o.lane]
            when (o.kind) {
                ObstacleKind.TABLE -> {
                    // Grooved slatted wooden chair/table
                    drawBox(ox, 0.86f, o.z, 2.12f, 0.20f, 1.34f, 0.65f, 0.41f, 0.23f)
                    drawBox(ox, 0.97f, o.z - 0.4f, 2.14f, 0.05f, 0.08f, 0.29f, 0.16f, 0.07f)
                    drawBox(ox, 0.97f, o.z, 2.14f, 0.05f, 0.08f, 0.29f, 0.16f, 0.07f)
                    drawBox(ox, 0.98f, o.z + 0.60f, 2.14f, 0.07f, 0.16f, 0.98f, 0.75f, 0.14f)
                    drawBox(ox - 0.84f, 0.43f, o.z, 0.2f, 0.86f, 0.2f, 0.29f, 0.16f, 0.07f)
                    drawBox(ox + 0.84f, 0.43f, o.z, 0.2f, 0.86f, 0.2f, 0.29f, 0.16f, 0.07f)
                }
                ObstacleKind.BANNER -> {
                    drawBox(ox - 1.02f, 1.35f, o.z, 0.22f, 2.7f, 0.22f, 0.36f, 0.21f, 0.10f)
                    drawBox(ox + 1.02f, 1.35f, o.z, 0.22f, 2.7f, 0.22f, 0.36f, 0.21f, 0.10f)
                    drawBox(ox, 1.84f, o.z, 2.24f, 1.32f, 0.34f, 0.94f, 0.27f, 0.27f)
                    drawBox(ox, 1.24f, o.z, 1.72f, 0.12f, 0.38f, 0.99f, 0.94f, 0.54f)
                }
                ObstacleKind.SOFA -> {
                    // Grooved tufted sofa with armrests & golden pillow!
                    drawBox(ox, 0.39f, o.z, 2.16f, 0.78f, 2.54f, 0.13f, 0.27f, 0.36f)
                    drawBox(ox, 0.92f, o.z - 0.6f, 1.84f, 0.32f, 1.1f, 0.23f, 0.42f, 0.53f)
                    drawBox(ox, 0.92f, o.z + 0.6f, 1.84f, 0.32f, 1.1f, 0.23f, 0.42f, 0.53f)
                    drawBox(ox, 1.5f, o.z - 1.04f, 2.16f, 1.48f, 0.46f, 0.13f, 0.27f, 0.36f)
                    drawBox(ox - 0.96f, 0.9f, o.z, 0.28f, 0.95f, 2.54f, 0.23f, 0.42f, 0.53f)
                    drawBox(ox + 0.96f, 0.9f, o.z, 0.28f, 0.95f, 2.54f, 0.23f, 0.42f, 0.53f)
                    drawBox(ox - 0.42f, 1.32f, o.z - 0.66f, 0.52f, 0.42f, 0.22f, 0.98f, 0.75f, 0.14f)
                }
                ObstacleKind.BALL -> {
                    drawBox(ox, 0.78f, o.z, 1.32f, 1.32f, 1.32f, 0.96f, 0.45f, 0.71f, 0.85f)
                }
                ObstacleKind.RAMP -> {
                    // 6-step 3D wooden staircase!
                    val steps = 6
                    for (s in 0 until steps) {
                        val sh = ((s + 1).toFloat() / steps) * 2.08f
                        val sz = o.z + 2.7f - (s + 0.5f) * (5.4f / steps)
                        val c = if (s % 2 == 0) floatArrayOf(0.76f, 0.47f, 0.24f) else floatArrayOf(0.43f, 0.24f, 0.10f)
                        drawBox(ox, sh * 0.5f, sz, 2.28f, sh, (5.4f / steps) + 0.04f, c[0], c[1], c[2])
                        drawBox(ox, sh + 0.02f, sz + 0.4f, 2.3f, 0.05f, 0.08f, 1f, 0.94f, 0.54f)
                    }
                }
                ObstacleKind.DECK -> {
                    drawBox(ox, 1.0f, o.z, 2.3f, 2.0f, 12.6f, 0.28f, 0.33f, 0.41f)
                    drawBox(ox, 2.04f, o.z, 2.38f, 0.16f, 12.7f, 0.94f, 0.96f, 0.98f)
                    drawBox(ox, 1.7f, o.z, 2.42f, 0.16f, 12.7f, 0.22f, 0.74f, 0.97f)
                }
            }
        }

        // Spinning pink-blue gradient Bottles!
        for (f in flaskSnap) {
            drawBottle(f.x, f.y + 0.55f, f.z, f.spin)
        }

        // Distinct 3D power-ups (Magnet, Jetpack, Shield, 2x)
        for (p in puSnap) {
            when (p.kind) {
                PowerupKind.MAGNET -> {
                    drawBox(p.x - 0.25f, p.y + 0.8f, p.z, 0.18f, 0.58f, 0.18f, 0.94f, 0.27f, 0.27f)
                    drawBox(p.x + 0.25f, p.y + 0.8f, p.z, 0.18f, 0.58f, 0.18f, 0.94f, 0.27f, 0.27f)
                    drawBox(p.x, p.y + 1.08f, p.z, 0.68f, 0.18f, 0.18f, 0.94f, 0.27f, 0.27f)
                    drawBox(p.x - 0.25f, p.y + 0.52f, p.z, 0.2f, 0.16f, 0.2f, 0.88f, 0.91f, 0.95f)
                    drawBox(p.x + 0.25f, p.y + 0.52f, p.z, 0.2f, 0.16f, 0.2f, 0.88f, 0.91f, 0.95f)
                }
                PowerupKind.JETPACK -> {
                    drawBox(p.x - 0.18f, p.y + 0.92f, p.z, 0.24f, 0.66f, 0.24f, 0.98f, 0.45f, 0.09f)
                    drawBox(p.x + 0.18f, p.y + 0.92f, p.z, 0.24f, 0.66f, 0.24f, 0.98f, 0.45f, 0.09f)
                    drawBox(p.x, p.y + 0.52f, p.z, 0.46f, 0.26f, 0.16f, 1f, 0.94f, 0.54f)
                }
                PowerupKind.SHIELD -> drawBox(p.x, p.y + 0.92f, p.z, 0.68f, 0.68f, 0.68f, 0.22f, 0.74f, 0.97f)
                PowerupKind.DOUBLE -> drawBox(p.x, p.y + 0.92f, p.z, 0.72f, 0.72f, 0.18f, 0.98f, 0.75f, 0.14f)
            }
        }
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)

        GLES20.glUseProgram(colorProgram)
        GLES20.glEnableVertexAttribArray(colorPosLoc)
        GLES20.glVertexAttribPointer(colorPosLoc, 3, GLES20.GL_FLOAT, false, 0, cubeBuf)
        GLES20.glUniformMatrix4fv(colorMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorColLoc, r, g, b, a)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(colorPosLoc)
    }

    private fun drawBottle(x: Float, y: Float, z: Float, spin: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(spin.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.56f, 0.98f, 0.56f)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)

        GLES20.glUseProgram(bottleProgram)
        GLES20.glEnableVertexAttribArray(bottlePosLoc)
        GLES20.glVertexAttribPointer(bottlePosLoc, 3, GLES20.GL_FLOAT, false, 0, cubeBuf)
        GLES20.glUniformMatrix4fv(bottleMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(bottlePosLoc)

        drawBox(x, y + 0.56f, z, 0.36f, 0.16f, 0.36f, 0.88f, 0.91f, 0.95f)
        drawBox(x, y + 0.72f, z, 0.38f, 0.18f, 0.38f, 0.08f, 0.10f, 0.15f)
    }

    private fun drawTexturedHead(x: Float, y: Float, z: Float, size: Float, texId: Int) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, size, size, 1f)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)

        GLES20.glUseProgram(texProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(texSamplerLoc, 0)
        quadBuf.position(0)
        GLES20.glEnableVertexAttribArray(texPosLoc)
        GLES20.glVertexAttribPointer(texPosLoc, 3, GLES20.GL_FLOAT, false, 20, quadBuf)
        quadBuf.position(3)
        GLES20.glEnableVertexAttribArray(texUvLoc)
        GLES20.glVertexAttribPointer(texUvLoc, 2, GLES20.GL_FLOAT, false, 20, quadBuf)
        GLES20.glUniformMatrix4fv(texMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(texPosLoc)
        GLES20.glDisableVertexAttribArray(texUvLoc)
    }

    private fun loadTexture(resId: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val bmp = BitmapFactory.decodeResource(context.resources, resId)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also { GLES20.glShaderSource(it, vsSrc); GLES20.glCompileShader(it) }
        val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also { GLES20.glShaderSource(it, fsSrc); GLES20.glCompileShader(it) }
        return GLES20.glCreateProgram().also { GLES20.glAttachShader(it, vs); GLES20.glAttachShader(it, fs); GLES20.glLinkProgram(it) }
    }

    private fun makeBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(arr); position(0) }
}
