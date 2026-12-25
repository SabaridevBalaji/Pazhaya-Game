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
    private var flaskProgram = 0
    private var texProgram = 0
    private var alanTextureId = 0

    private lateinit var cubeBuf: FloatBuffer
    private lateinit var quadBuf: FloatBuffer
    private var lastFrameNs = System.nanoTime()

    private val cubeVerts = floatArrayOf(
        // Front
        -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,
        -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
        // Back
         0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
         0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
        // Top
        -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,
        -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
        // Bottom
        -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,
        -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,
        // Left
        -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
        -0.5f, -0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f,
        // Right
         0.5f, -0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
         0.5f, -0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f
    )

    // pos.x, pos.y, pos.z, u, v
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

        cubeBuf = makeBuffer(cubeVerts)
        quadBuf = makeBuffer(quadVerts)

        colorProgram = buildProgram(
            """
            uniform mat4 uMVP;
            attribute vec4 aPos;
            varying float vLocalY;
            void main() {
                vLocalY = aPos.y;
                gl_Position = uMVP * aPos;
            }
            """.trimIndent(),
            """
            precision mediump float;
            uniform vec4 uColor;
            varying float vLocalY;
            void main() {
                float shade = 0.82 + (vLocalY + 0.5) * 0.28;
                gl_FragColor = vec4(uColor.rgb * shade, uColor.a);
            }
            """.trimIndent()
        )

        // Custom glossy pink -> purple -> sky-blue gradient shader for the large steel flask bottles!
        flaskProgram = buildProgram(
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
                float sheen = smoothstep(0.18, 0.3, vX) * (1.0 - smoothstep(0.3, 0.44, vX)) * 0.42;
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
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / maxOf(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 62f, ratio, 0.1f, 95f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = (now - lastFrameNs) / 1_000_000_000f
        lastFrameNs = now
        state.update(dt)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val sx = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.9f else 0f
        val sy = if (state.shake > 0f) (Math.random().toFloat() - 0.5f) * state.shake * 0.7f else 0f
        Matrix.setLookAtM(
            viewMatrix, 0,
            state.playerX * 0.42f + sx, 5.85f + state.playerY * 0.25f + sy, 11.4f,
            state.playerX * 0.52f, 1.3f + state.playerY * 0.14f, -10f,
            0f, 1f, 0f
        )

        // Draw scrolling sunlit hallway + arched wooden doorways
        for (i in 0 until RunnerConfig.SEG_COUNT) {
            val segZ = -i * RunnerConfig.SEG_LEN + 8f + state.scrollZ
            drawBox(0f, -0.25f, segZ, RunnerConfig.HALL_HALF_W * 2f, 0.5f, RunnerConfig.SEG_LEN, 0.73f, 0.50f, 0.30f)
            drawBox(0f, 0.02f, segZ, 1.9f, 0.04f, RunnerConfig.SEG_LEN - 0.4f, 0.55f, 0.24f, 0.21f)
            drawBox(-RunnerConfig.HALL_HALF_W - 0.3f, 3.0f, segZ, 0.6f, 6.0f, RunnerConfig.SEG_LEN, 0.95f, 0.89f, 0.77f)
            drawBox(RunnerConfig.HALL_HALF_W + 0.3f, 3.0f, segZ, 0.6f, 6.0f, RunnerConfig.SEG_LEN, 0.95f, 0.89f, 0.77f)
            // Arched doorway frame
            val dz = segZ - RunnerConfig.SEG_LEN * 0.5f
            drawBox(-RunnerConfig.HALL_HALF_W + 0.2f, 2.2f, dz, 0.55f, 4.4f, 0.75f, 0.36f, 0.21f, 0.10f)
            drawBox(RunnerConfig.HALL_HALF_W - 0.2f, 2.2f, dz, 0.55f, 4.4f, 0.75f, 0.36f, 0.21f, 0.10f)
            drawBox(0f, 4.55f, dz, RunnerConfig.HALL_HALF_W * 2f, 0.55f, 0.78f, 0.36f, 0.21f, 0.10f)
        }

        // Draw playable 3D hamster
        val skin = state.skin
        val slideScaleY = if (state.slideTimer > 0f) 0.52f else 1.0f
        val bounce = if (state.playerY <= 0.01f && state.slideTimer <= 0f) abs(sin(state.runTime * 13f)) * 0.18f else 0f
        val py = state.playerY + bounce
        drawBox(state.playerX, py + 0.48f * slideScaleY, 0f, 0.95f, 0.82f * slideScaleY, 1.15f, skin.baseR, skin.baseG, skin.baseB)
        if (skin.hasSpot) {
            drawBox(state.playerX - 0.18f, py + 0.66f * slideScaleY, 0.08f, 0.46f, 0.46f * slideScaleY, 0.55f, skin.spotR, skin.spotG, skin.spotB)
        }
        // Hamster ears
        drawBox(state.playerX - 0.28f, py + 0.96f * slideScaleY, -0.25f, 0.22f, 0.22f * slideScaleY, 0.22f, 0.95f, 0.56f, 0.69f)
        drawBox(state.playerX + 0.28f, py + 0.96f * slideScaleY, -0.25f, 0.22f, 0.22f * slideScaleY, 0.22f, 0.95f, 0.56f, 0.69f)

        // Draw 3D Alan H.R Berg chaser (scaled cleanly with 3D head, hair, ears & glasses!)
        val aPhase = state.runTime * 15f
        val ax = state.alanX
        val az = state.alanZ
        val ay = abs(sin(aPhase)) * 0.14f
        val legSwing = sin(aPhase) * 0.22f
        drawBox(ax - 0.22f, ay + 0.44f, az + legSwing, 0.25f, 0.88f, 0.25f, 0.1f, 0.1f, 0.12f)
        drawBox(ax + 0.22f, ay + 0.44f, az - legSwing, 0.25f, 0.88f, 0.25f, 0.1f, 0.1f, 0.12f)
        drawBox(ax, ay + 1.34f, az, 0.88f, 0.94f, 0.52f, 0.97f, 0.97f, 0.98f)
        drawBox(ax - 0.58f, ay + 1.38f, az - legSwing, 0.22f, 0.72f, 0.22f, 0.1f, 0.1f, 0.12f)
        drawBox(ax + 0.58f, ay + 1.38f, az + legSwing, 0.22f, 0.72f, 0.22f, 0.1f, 0.1f, 0.12f)
        // 3D Head, hair cap, ears & black-rimmed glasses
        drawBox(ax, ay + 2.16f, az, 0.68f, 0.70f, 0.66f, 0.83f, 0.59f, 0.42f)
        drawBox(ax, ay + 2.48f, az + 0.04f, 0.72f, 0.24f, 0.70f, 0.10f, 0.08f, 0.07f)
        drawBox(ax, ay + 2.20f, az + 0.34f, 0.70f, 0.44f, 0.10f, 0.10f, 0.08f, 0.07f)
        drawBox(ax - 0.38f, ay + 2.15f, az, 0.12f, 0.20f, 0.16f, 0.83f, 0.59f, 0.42f)
        drawBox(ax + 0.38f, ay + 2.15f, az, 0.12f, 0.20f, 0.16f, 0.83f, 0.59f, 0.42f)
        drawBox(ax - 0.15f, ay + 2.18f, az - 0.35f, 0.24f, 0.16f, 0.05f, 0.08f, 0.08f, 0.09f)
        drawBox(ax + 0.15f, ay + 2.18f, az - 0.35f, 0.24f, 0.16f, 0.05f, 0.08f, 0.08f, 0.09f)
        drawTexturedHead(ax, ay + 2.16f, az + 0.40f, 0.54f, alanTextureId)

        // Snapshot entities safely for drawing
        val obsSnap: List<ObstacleEntity>
        val flaskSnap: List<FlaskEntity>
        synchronized(state) {
            obsSnap = state.obstacles.toList()
            flaskSnap = state.flasks.toList()
        }

        // Draw obstacles
        for (o in obsSnap) {
            val ox = RunnerConfig.LANE_X[o.lane]
            when (o.kind) {
                ObstacleKind.TABLE -> {
                    drawBox(ox, 0.86f, o.z, 2.0f, 0.22f, 1.25f, 0.56f, 0.35f, 0.20f)
                    drawBox(ox, 0.99f, o.z, 2.04f, 0.08f, 1.28f, 0.98f, 0.75f, 0.14f)
                    drawBox(ox - 0.8f, 0.4f, o.z, 0.18f, 0.8f, 0.18f, 0.31f, 0.18f, 0.08f)
                    drawBox(ox + 0.8f, 0.4f, o.z, 0.18f, 0.8f, 0.18f, 0.31f, 0.18f, 0.08f)
                }
                ObstacleKind.BANNER -> {
                    drawBox(ox - 1.0f, 1.35f, o.z, 0.22f, 2.7f, 0.22f, 0.36f, 0.21f, 0.10f)
                    drawBox(ox + 1.0f, 1.35f, o.z, 0.22f, 2.7f, 0.22f, 0.36f, 0.21f, 0.10f)
                    drawBox(ox, 1.84f, o.z, 2.22f, 1.32f, 0.32f, 0.94f, 0.27f, 0.27f)
                    drawBox(ox, 1.24f, o.z, 1.72f, 0.12f, 0.36f, 0.99f, 0.94f, 0.54f)
                }
                ObstacleKind.SOFA -> {
                    drawBox(ox, 0.68f, o.z, 2.15f, 1.36f, 2.5f, 0.23f, 0.42f, 0.53f)
                    drawBox(ox, 1.48f, o.z - 0.98f, 2.15f, 1.7f, 0.52f, 0.15f, 0.29f, 0.38f)
                }
                ObstacleKind.BALL -> {
                    drawBox(ox, 0.78f, o.z, 1.36f, 1.36f, 1.36f, 0.96f, 0.45f, 0.71f, 0.78f)
                }
            }
        }

        // Draw spinning large pink-to-blue gradient steel flask bottles!
        for (f in flaskSnap) {
            drawFlaskBottle(f.x, f.y + 0.55f, f.z, f.spin)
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
        val posLoc = GLES20.glGetAttribLocation(colorProgram, "aPos")
        val mvpLoc = GLES20.glGetUniformLocation(colorProgram, "uMVP")
        val colLoc = GLES20.glGetUniformLocation(colorProgram, "uColor")

        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cubeBuf)
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colLoc, r, g, b, a)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawFlaskBottle(x: Float, y: Float, z: Float, spin: Float) {
        // Gradient body
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(spin.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.56f, 0.98f, 0.56f)
        Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)

        GLES20.glUseProgram(flaskProgram)
        val posLoc = GLES20.glGetAttribLocation(flaskProgram, "aPos")
        val mvpLoc = GLES20.glGetUniformLocation(flaskProgram, "uMVP")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cubeBuf)
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(posLoc)

        // Steel neck + black cap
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
        val posLoc = GLES20.glGetAttribLocation(texProgram, "aPos")
        val uvLoc = GLES20.glGetAttribLocation(texProgram, "aUV")
        val mvpLoc = GLES20.glGetUniformLocation(texProgram, "uMVP")

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)

        quadBuf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 20, quadBuf)

        quadBuf.position(3)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 20, quadBuf)

        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
    }

    private fun loadTexture(resId: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val bmp = BitmapFactory.decodeResource(context.resources, resId)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vs)
            GLES20.glAttachShader(it, fs)
            GLES20.glLinkProgram(it)
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        return GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, src)
            GLES20.glCompileShader(it)
        }
    }

    private fun makeBuffer(arr: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(arr); position(0) }
    }
}
