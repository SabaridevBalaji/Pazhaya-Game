package com.pazhayagame.runner

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.abs

class RunnerGLSurfaceView(
    context: Context,
    private val state: RunnerState
) : GLSurfaceView(context) {

    private var startX = 0f
    private var startY = 0f
    private var swiped = false

    init {
        setEGLContextClientVersion(2)
        setRenderer(RunnerGLRenderer(context, state))
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                swiped = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (swiped) return true
                val dx = event.x - startX
                val dy = event.y - startY
                if (abs(dx) > 48f || abs(dy) > 48f) {
                    swiped = true
                    if (abs(dx) > abs(dy)) {
                        state.moveLane(if (dx > 0f) 1 else -1)
                    } else {
                        if (dy < 0f) state.jump() else state.slide()
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
