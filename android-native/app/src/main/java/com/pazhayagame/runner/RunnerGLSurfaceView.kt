package com.pazhayagame.runner

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs

class RunnerGLSurfaceView(
    context: Context,
    private val state: RunnerState
) : GLSurfaceView(context) {

    private var startX = 0f
    private var startY = 0f
    private var swipeLocked = false
    private val minSwipePx = 28f * resources.displayMetrics.density

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(RunnerGLRenderer(context, state))
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (state.phase != GamePhase.PLAYING && state.phase != GamePhase.INTRO) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                swipeLocked = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - startX
                val dy = event.y - startY
                if (abs(dx) >= minSwipePx || abs(dy) >= minSwipePx) {
                    if (!swipeLocked) {
                        swipeLocked = true
                        triggerSwipe(dx, dy)
                        // Reset anchor so player can chain e.g. Left -> Jump without lifting!
                        startX = event.x
                        startY = event.y
                    } else if (abs(dx) >= minSwipePx * 1.65f || abs(dy) >= minSwipePx * 1.65f) {
                        triggerSwipe(dx, dy)
                        startX = event.x
                        startY = event.y
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swipeLocked = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun triggerSwipe(dx: Float, dy: Float) {
        if (abs(dx) > abs(dy)) {
            state.moveLane(if (dx > 0f) 1 else -1)
        } else {
            if (dy < 0f) state.jump() else state.slide()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (state.phase == GamePhase.PLAYING || state.phase == GamePhase.INTRO) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> { state.moveLane(-1); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> { state.moveLane(1); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE -> { state.jump(); return true }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { state.slide(); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
