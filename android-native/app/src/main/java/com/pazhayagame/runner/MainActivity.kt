package com.pazhayagame.runner

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var state: RunnerState
    private lateinit var glView: RunnerGLSurfaceView
    private lateinit var scoreText: TextView
    private lateinit var bottleText: TextView
    private lateinit var calloutText: TextView
    private lateinit var puText: TextView
    private lateinit var homeOverlay: FrameLayout
    private lateinit var pauseOverlay: LinearLayout
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var overOverlay: LinearLayout
    private lateinit var overSummary: TextView
    private lateinit var homeStats: TextView
    private val uiHandler = Handler(Looper.getMainLooper())
    private val hideCallout = Runnable { calloutText.visibility = View.GONE }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dpf(value: Float): Float = value * resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        SoundManager.warmUp()

        val prefs = getSharedPreferences("pazhaya_runner", Context.MODE_PRIVATE)
        state = RunnerState(
            onHudUpdate = { runOnUiThread { updateHud() } },
            onCallout = { msg -> runOnUiThread { showCallout(msg) } },
            onGameOver = { sc, dist, bottles ->
                prefs.edit()
                    .putInt("best_dist", state.bestDistance)
                    .putInt("total_bottles", state.totalBottlesBank)
                    .putInt("alan_caught", state.alanCaughtCount)
                    .apply()
                runOnUiThread { showGameOver(sc, dist, bottles) }
            }
        ).apply {
            bestDistance = prefs.getInt("best_dist", 0)
            totalBottlesBank = prefs.getInt("total_bottles", 0)
            alanCaughtCount = prefs.getInt("alan_caught", 54)
            seedMenuPreview()
        }

        val root = FrameLayout(this)
        glView = RunnerGLSurfaceView(this, state)
        root.addView(glView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Top-left Pause & Mute buttons (Subway Surfers style, DP-scaled!)
        val leftBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val pauseBtn = Button(this).apply {
            text = "||"
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.parseColor("#2B1304"))
            typeface = Typeface.DEFAULT_BOLD
            background = pillBg("#FDE047", "#FFFFFF", dpf(14f))
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                if (state.phase == GamePhase.PLAYING) {
                    state.togglePause()
                    pauseOverlay.visibility = View.VISIBLE
                } else if (state.phase == GamePhase.PAUSED) {
                    state.togglePause()
                    pauseOverlay.visibility = View.GONE
                    glView.requestFocus()
                }
            }
        }
        leftBtns.addView(pauseBtn, LinearLayout.LayoutParams(dp(46), dp(46)).apply { rightMargin = dp(8) })
        val muteBtn = Button(this).apply {
            text = "SFX"
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = pillBg("#0284C7", "#FFFFFF", dpf(14f))
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                SoundManager.muted = !SoundManager.muted
                text = if (SoundManager.muted) "OFF" else "SFX"
                background = pillBg(if (SoundManager.muted) "#64748B" else "#0284C7", "#FFFFFF", dpf(14f))
            }
        }
        leftBtns.addView(muteBtn, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(leftBtns, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(24); leftMargin = dp(14)
        })

        // Top-right glossy Score + Bottle stack
        val rightHud = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        scoreText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(5), dp(14), dp(5))
            background = pillBg("#B80F172A", "#FFFFFF", dpf(14f))
        }
        bottleText = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(3), dp(12), dp(3))
            background = pillBg("#B80F172A", "#F472B6", dpf(12f))
        }
        rightHud.addView(scoreText)
        rightHud.addView(bottleText, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(6) })
        root.addView(rightHud, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(24); rightMargin = dp(14)
        })

        // Center callout (DOUBLE JUMP!, STUMBLED!, FEVER RUSH!)
        calloutText = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = pillBg("#D42B1304", "#FDE047", dpf(18f))
            visibility = View.GONE
        }
        root.addView(calloutText, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(92)
        })

        // Active Power-Up strip
        puText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = pillBg("#D00284C7", "#FFFFFF", dpf(12f))
            visibility = View.GONE
        }
        root.addView(puText, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(138)
        })

        // Open Subway Surfers Home Screen (live 3D hallway + bobbing hamster behind!)
        homeOverlay = FrameLayout(this)
        val logoWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        logoWrap.addView(TextView(this).apply {
            text = "PAZHAYA\nGAME"
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 40f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            rotation = -3f
            setShadowLayer(dpf(8f), 0f, dpf(5f), Color.BLACK)
        })
        homeStats = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(5), dp(14), dp(5))
            background = pillBg("#CC7E22CE", "#FFFFFF", dpf(14f))
        }
        logoWrap.addView(homeStats, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        homeOverlay.addView(logoWrap, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(86)
        })

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        bottomBar.addView(Button(this).apply {
            text = "TAP TO PLAY"
            textSize = 20f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", dpf(20f))
            setPadding(dp(36), dp(14), dp(36), dp(14))
            setOnClickListener {
                homeOverlay.visibility = View.GONE
                pauseOverlay.visibility = View.GONE
                drawerOverlay.visibility = View.GONE
                overOverlay.visibility = View.GONE
                state.startRun()
                glView.requestFocus()
            }
        })
        bottomBar.addView(Button(this).apply {
            text = "HAMSTERS"
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#EC4899", "#FFFFFF", dpf(16f))
            setPadding(dp(24), dp(9), dp(24), dp(9))
            setOnClickListener {
                homeOverlay.visibility = View.GONE
                drawerOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        bottomBar.addView(TextView(this).apply {
            text = "Swipe to dodge · Up twice for Double Jump · Down to Roll"
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 11f
            setShadowLayer(dpf(4f), 0f, dpf(2f), Color.BLACK)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        homeOverlay.addView(bottomBar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(42)
        })
        root.addView(homeOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Pause Overlay
        pauseOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#BC0F172A"))
            visibility = View.GONE
        }
        pauseOverlay.addView(TextView(this).apply {
            text = "PAUSED"
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(dpf(6f), 0f, dpf(4f), Color.BLACK)
        })
        pauseOverlay.addView(Button(this).apply {
            text = "RESUME"
            textSize = 17f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", dpf(18f))
            setPadding(dp(34), dp(12), dp(34), dp(12))
            setOnClickListener {
                pauseOverlay.visibility = View.GONE
                state.togglePause()
                glView.requestFocus()
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(20) })
        pauseOverlay.addView(Button(this).apply {
            text = "RESTART"
            textSize = 15f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#0284C7", "#FFFFFF", dpf(16f))
            setPadding(dp(28), dp(10), dp(28), dp(10))
            setOnClickListener {
                pauseOverlay.visibility = View.GONE
                state.startRun()
                glView.requestFocus()
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        pauseOverlay.addView(Button(this).apply {
            text = "HOME"
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#64748B", "#FFFFFF", dpf(16f))
            setPadding(dp(26), dp(9), dp(26), dp(9))
            setOnClickListener {
                pauseOverlay.visibility = View.GONE
                state.phase = GamePhase.MENU
                state.seedMenuPreview()
                homeOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        root.addView(pauseOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Hamsters / Age Perk Drawer
        drawerOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#D8140D08"))
            setPadding(dp(22), dp(22), dp(22), dp(22))
            visibility = View.GONE
        }
        drawerOverlay.addView(TextView(this).apply {
            text = "Pick Your Hamster"
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        val skinButtons = mutableListOf<Pair<HamsterSkin, Button>>()
        fun refreshSkins() {
            skinButtons.forEach { (sk, b) ->
                val active = state.skin == sk
                b.text = if (active) "✓  ${sk.displayName}" else sk.displayName
                b.background = pillBg(if (active) "#22C55E" else "#334155", if (active) "#FDE047" else "#94A3B8", dpf(14f))
                b.setTextColor(Color.WHITE)
            }
        }
        val skinRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
        }
        HamsterSkin.values().forEach { skin ->
            val btn = Button(this).apply {
                textSize = 14f
                isAllCaps = false
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener { state.skin = skin; refreshSkins() }
            }
            skinButtons.add(skin to btn)
            skinRow.addView(btn, LinearLayout.LayoutParams(dp(230), WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        refreshSkins()
        drawerOverlay.addView(skinRow)

        val ageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val puthiyaBtn = Button(this).apply { textSize = 13f; isAllCaps = false; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) }
        val pazhayaBtn = Button(this).apply { textSize = 13f; isAllCaps = false; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) }
        fun refreshAges() {
            val pNew = state.age == HamsterAge.PUTHIYA
            puthiyaBtn.text = if (pNew) "✓ Puthiya (Fast)" else "Puthiya (Fast)"
            puthiyaBtn.background = pillBg(if (pNew) "#0284C7" else "#334155", "#FFFFFF", dpf(14f))
            pazhayaBtn.text = if (!pNew) "✓ Pazhaya (+25%)" else "Pazhaya (+25%)"
            pazhayaBtn.background = pillBg(if (!pNew) "#A855F7" else "#334155", "#FFFFFF", dpf(14f))
        }
        puthiyaBtn.setOnClickListener { state.age = HamsterAge.PUTHIYA; refreshAges() }
        pazhayaBtn.setOnClickListener { state.age = HamsterAge.PAZHAYA; refreshAges() }
        refreshAges()
        ageRow.addView(puthiyaBtn, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(8) })
        ageRow.addView(pazhayaBtn)
        drawerOverlay.addView(ageRow)

        drawerOverlay.addView(Button(this).apply {
            text = "DONE"
            textSize = 16f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", dpf(16f))
            setPadding(dp(34), dp(11), dp(34), dp(11))
            setOnClickListener {
                drawerOverlay.visibility = View.GONE
                homeOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(18) })
        root.addView(drawerOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Game Over Overlay
        overOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#B8140D08"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
        }
        overOverlay.addView(TextView(this).apply {
            text = "ALAN GOT YOU!"
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(dpf(6f), 0f, dpf(4f), Color.BLACK)
        })
        overSummary = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(22))
        }
        overOverlay.addView(overSummary)
        overOverlay.addView(Button(this).apply {
            text = "RUN AGAIN"
            textSize = 18f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", dpf(18f))
            setPadding(dp(34), dp(13), dp(34), dp(13))
            setOnClickListener {
                overOverlay.visibility = View.GONE
                state.startRun()
                glView.requestFocus()
            }
        })
        overOverlay.addView(Button(this).apply {
            text = "HOME"
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#64748B", "#FFFFFF", dpf(14f))
            setPadding(dp(24), dp(8), dp(24), dp(8))
            setOnClickListener {
                overOverlay.visibility = View.GONE
                state.phase = GamePhase.MENU
                state.seedMenuPreview()
                homeOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        root.addView(overOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(root)
        updateHud()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::glView.isInitialized && glView.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun showCallout(msg: String) {
        calloutText.text = msg
        calloutText.visibility = View.VISIBLE
        uiHandler.removeCallbacks(hideCallout)
        uiHandler.postDelayed(hideCallout, if (state.phase == GamePhase.INTRO) 1800L else 950L)
    }

    private fun updateHud() {
        scoreText.text = "x${state.activeMult()}  ${state.score.toInt()}"
        bottleText.text = "Bottles: ${state.bottlesCollected}"
        homeStats.text = "Best ${state.bestDistance}m  ·  Bottles ${state.totalBottlesBank}  ·  Caught ${state.alanCaughtCount}"
        val parts = mutableListOf<String>()
        if (state.feverTime > 0f) parts.add("FEVER ${state.feverTime.toInt()}s")
        if (state.shieldTime > 0f) parts.add("SHIELD ${state.shieldTime.toInt()}s")
        if (state.magnetTime > 0f) parts.add("MAGNET ${state.magnetTime.toInt()}s")
        if (state.doubleTime > 0f) parts.add("2x ${state.doubleTime.toInt()}s")
        if (state.jetpackTime > 0f) parts.add("JETPACK ${state.jetpackTime.toInt()}s")
        if (parts.isEmpty()) {
            puText.visibility = View.GONE
        } else {
            puText.text = parts.joinToString("  ·  ")
            puText.visibility = View.VISIBLE
        }
    }

    private fun showGameOver(sc: Int, dist: Int, bottles: Int) {
        updateHud()
        overSummary.text = "Score: $sc  ·  ${dist}m  ·  Best: ${state.bestDistance}m\nBottles: $bottles  ·  Alan's Record: ${state.alanCaughtCount}"
        overOverlay.visibility = View.VISIBLE
    }

    private fun pillBg(fillHex: String, strokeHex: String, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = radiusPx
            setColor(Color.parseColor(fillHex))
            setStroke(dp(2), Color.parseColor(strokeHex))
        }

    override fun onResume() { super.onResume(); glView.onResume() }
    override fun onPause() { super.onPause(); glView.onPause() }
    override fun onDestroy() {
        super.onDestroy()
        SoundManager.release()
    }
}
