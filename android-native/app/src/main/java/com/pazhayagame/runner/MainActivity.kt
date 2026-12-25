package com.pazhayagame.runner

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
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
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var overOverlay: LinearLayout
    private lateinit var overSummary: TextView
    private lateinit var homeStats: TextView
    private val uiHandler = Handler(Looper.getMainLooper())
    private val hideCallout = Runnable { calloutText.visibility = View.GONE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
        }

        val root = FrameLayout(this)
        glView = RunnerGLSurfaceView(this, state)
        root.addView(glView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Top-left Pause & Mute buttons (Subway Surfers style!)
        val leftBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        leftBtns.addView(Button(this).apply {
            text = "||"
            setTextColor(Color.parseColor("#2B1304"))
            typeface = Typeface.DEFAULT_BOLD
            background = pillBg("#FDE047", "#FFFFFF", 28f)
            setOnClickListener {
                state.phase = GamePhase.MENU
                homeOverlay.visibility = View.VISIBLE
                overOverlay.visibility = View.GONE
            }
        }, LinearLayout.LayoutParams(126, 126).apply { rightMargin = 16 })
        val muteBtn = Button(this).apply {
            text = "SFX"
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = pillBg("#0284C7", "#FFFFFF", 28f)
            setOnClickListener {
                SoundManager.muted = !SoundManager.muted
                text = if (SoundManager.muted) "OFF" else "SFX"
            }
        }
        leftBtns.addView(muteBtn, LinearLayout.LayoutParams(126, 126))
        root.addView(leftBtns, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            topMargin = 40; leftMargin = 32
        })

        // Top-right glossy Score + Bottle stack
        val rightHud = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        scoreText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(28, 10, 28, 10)
            background = pillBg("#B80F172A", "#FFFFFF", 26f)
        }
        bottleText = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(24, 6, 24, 6)
            background = pillBg("#B80F172A", "#F472B6", 24f)
        }
        rightHud.addView(scoreText)
        rightHud.addView(bottleText, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = 10 })
        root.addView(rightHud, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            topMargin = 40; rightMargin = 32
        })

        // Center callout (DOUBLE JUMP!, STUMBLED!, FEVER RUSH!)
        calloutText = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(30, 12, 30, 12)
            background = pillBg("#CC2B1304", "#FDE047", 36f)
            visibility = View.GONE
        }
        root.addView(calloutText, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 220
        })

        // Active Power-Up strip
        puText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(22, 8, 22, 8)
            background = pillBg("#CC0284C7", "#FFFFFF", 24f)
            visibility = View.GONE
        }
        root.addView(puText, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 320
        })

        // Open Subway Surfers Home Screen (keeps live 3D hallway visible!)
        homeOverlay = FrameLayout(this)
        val logoWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        logoWrap.addView(TextView(this).apply {
            text = "PAZHAYA\nGAME"
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setShadowLayer(12f, 0f, 8f, Color.BLACK)
        })
        homeStats = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(26, 8, 26, 8)
            background = pillBg("#C8A855F7", "#FFFFFF", 28f)
        }
        logoWrap.addView(homeStats, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = 14 })
        homeOverlay.addView(logoWrap, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 210
        })

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        bottomBar.addView(Button(this).apply {
            text = "TAP TO PLAY"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", 36f)
            setPadding(76, 30, 76, 30)
            setOnClickListener {
                homeOverlay.visibility = View.GONE
                drawerOverlay.visibility = View.GONE
                overOverlay.visibility = View.GONE
                state.startRun()
            }
        })
        bottomBar.addView(Button(this).apply {
            text = "HAMSTERS"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#EC4899", "#FFFFFF", 28f)
            setPadding(44, 18, 44, 18)
            setOnClickListener {
                homeOverlay.visibility = View.GONE
                drawerOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = 22 })
        homeOverlay.addView(bottomBar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = 88
        })
        root.addView(homeOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Hamsters / Age Perk Drawer
        drawerOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#C8140D08"))
            setPadding(42, 42, 42, 42)
            visibility = View.GONE
        }
        drawerOverlay.addView(TextView(this).apply {
            text = "Pick Your Hamster"
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })
        val skinButtons = mutableListOf<Pair<HamsterSkin, Button>>()
        fun refreshSkins() {
            skinButtons.forEach { (sk, b) ->
                val short = sk.displayName.split(" ").first()
                b.text = if (state.skin == sk) "✓ $short" else short
            }
        }
        val skinRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        HamsterSkin.values().forEach { skin ->
            val btn = Button(this).apply {
                textSize = 14f
                setOnClickListener { state.skin = skin; refreshSkins() }
            }
            skinButtons.add(skin to btn)
            skinRow.addView(btn, LinearLayout.LayoutParams(420, WRAP_CONTENT).apply { topMargin = 8 })
        }
        refreshSkins()
        drawerOverlay.addView(skinRow)

        val ageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val puthiyaBtn = Button(this)
        val pazhayaBtn = Button(this)
        fun refreshAges() {
            puthiyaBtn.text = if (state.age == HamsterAge.PUTHIYA) "✓ Puthiya (Fast)" else "Puthiya (Fast)"
            pazhayaBtn.text = if (state.age == HamsterAge.PAZHAYA) "✓ Pazhaya (+25%)" else "Pazhaya (+25%)"
        }
        puthiyaBtn.setOnClickListener { state.age = HamsterAge.PUTHIYA; refreshAges() }
        pazhayaBtn.setOnClickListener { state.age = HamsterAge.PAZHAYA; refreshAges() }
        refreshAges()
        ageRow.addView(puthiyaBtn)
        ageRow.addView(pazhayaBtn)
        drawerOverlay.addView(ageRow)
        drawerOverlay.addView(Button(this).apply {
            text = "DONE"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", 28f)
            setPadding(52, 20, 52, 20)
            setOnClickListener {
                drawerOverlay.visibility = View.GONE
                homeOverlay.visibility = View.VISIBLE
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = 28 })
        root.addView(drawerOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Game Over Overlay
        overOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#B8140D08"))
            setPadding(42, 42, 42, 42)
            visibility = View.GONE
        }
        overOverlay.addView(TextView(this).apply {
            text = "ALAN GOT YOU!"
            setTextColor(Color.parseColor("#FDE047"))
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
        })
        overSummary = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 28)
        }
        overOverlay.addView(overSummary)
        overOverlay.addView(Button(this).apply {
            text = "RUN AGAIN"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = pillBg("#22C55E", "#FFFFFF", 32f)
            setPadding(56, 24, 56, 24)
            setOnClickListener {
                overOverlay.visibility = View.GONE
                state.startRun()
            }
        })
        root.addView(overOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(root)
        updateHud()
    }

    private fun showCallout(msg: String) {
        calloutText.text = msg
        calloutText.visibility = View.VISIBLE
        uiHandler.removeCallbacks(hideCallout)
        uiHandler.postDelayed(hideCallout, if (state.phase == GamePhase.INTRO) 2000L else 950L)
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

    private fun pillBg(fillHex: String, strokeHex: String, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.parseColor(fillHex))
            setStroke(5, Color.parseColor(strokeHex))
        }

    override fun onResume() { super.onResume(); glView.onResume() }
    override fun onPause() { super.onPause(); glView.onPause() }
}
