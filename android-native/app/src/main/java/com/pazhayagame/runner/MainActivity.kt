package com.pazhayagame.runner

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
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
    private lateinit var hudText: TextView
    private lateinit var dangerBanner: TextView
    private lateinit var menuOverlay: LinearLayout
    private lateinit var overOverlay: LinearLayout
    private lateinit var overSummary: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("pazhaya_runner", Context.MODE_PRIVATE)
        state = RunnerState(
            onHudUpdate = { runOnUiThread { updateHud() } },
            onGameOver = { dist, flasks ->
                prefs.edit()
                    .putInt("best_dist", state.bestDistance)
                    .putInt("total_flasks", state.totalFlasksBank)
                    .apply()
                runOnUiThread { showGameOver(dist, flasks) }
            }
        ).apply {
            bestDistance = prefs.getInt("best_dist", 0)
            totalFlasksBank = prefs.getInt("total_flasks", 0)
        }

        val root = FrameLayout(this)
        glView = RunnerGLSurfaceView(this, state)
        root.addView(glView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Top HUD
        hudText = TextView(this).apply {
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(28, 16, 28, 16)
            background = pillBg("#CC221710", "#9E6F45")
        }
        val hudLp = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 36
        }
        root.addView(hudText, hudLp)

        dangerBanner = TextView(this).apply {
            text = "ALAN H.R BERG IS RIGHT BEHIND YOU!"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(22, 10, 22, 10)
            background = pillBg("#E6B91C1C", "#FCA5A5")
            visibility = View.GONE
        }
        val dangerLp = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 128
        }
        root.addView(dangerBanner, dangerLp)

        // Start Menu Overlay
        menuOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#B8140D08"))
            setPadding(42, 42, 42, 42)
        }
        menuOverlay.addView(TextView(this).apply {
            text = "PAZHAYA GAME"
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        menuOverlay.addView(TextView(this).apply {
            text = "Run as the hamster! Escape Alan H.R Berg & collect pink-blue steel flasks."
            setTextColor(Color.parseColor("#DBC5AE"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 26)
        })

        val skinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val skinButtons = mutableListOf<Pair<HamsterSkin, Button>>()
        fun refreshSkinButtons() {
            skinButtons.forEach { (skin, btn) ->
                val short = skin.displayName.split(" ").first()
                btn.text = if (state.skin == skin) "✓ $short" else short
            }
        }
        HamsterSkin.values().forEach { skin ->
            val btn = Button(this).apply {
                textSize = 11f
                setOnClickListener {
                    state.skin = skin
                    refreshSkinButtons()
                }
            }
            skinButtons.add(skin to btn)
            skinRow.addView(btn)
        }
        refreshSkinButtons()
        menuOverlay.addView(skinRow)

        val ageRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 28)
        }
        ageRow.addView(Button(this).apply {
            text = "Puthiya (Fast)"
            setOnClickListener { state.age = HamsterAge.PUTHIYA }
        })
        ageRow.addView(Button(this).apply {
            text = "Pazhaya (+25% Flasks)"
            setOnClickListener { state.age = HamsterAge.PAZHAYA }
        })
        menuOverlay.addView(ageRow)

        menuOverlay.addView(Button(this).apply {
            text = "RUN FROM ALAN!"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#2B1304"))
            background = pillBg("#FBBF24", "#78350F")
            setPadding(52, 26, 52, 26)
            setOnClickListener {
                menuOverlay.visibility = View.GONE
                overOverlay.visibility = View.GONE
                state.startRun()
            }
        })
        root.addView(menuOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Game Over Overlay
        overOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#C8140D08"))
            setPadding(42, 42, 42, 42)
            visibility = View.GONE
        }
        overOverlay.addView(TextView(this).apply {
            text = "ALAN GOT YOU!"
            setTextColor(Color.parseColor("#FEF3C7"))
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        overSummary = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE68A"))
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 30)
        }
        overOverlay.addView(overSummary)
        overOverlay.addView(Button(this).apply {
            text = "RUN AGAIN"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#2B1304"))
            background = pillBg("#FBBF24", "#78350F")
            setPadding(48, 24, 48, 24)
            setOnClickListener {
                overOverlay.visibility = View.GONE
                state.startRun()
            }
        })
        root.addView(overOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(root)
        updateHud()
    }

    private fun updateHud() {
        hudText.text = "${state.distance.toInt()}m   ·   Flasks: ${state.flasksCollected}   ·   Best: ${state.bestDistance}m"
        dangerBanner.visibility = if (state.phase == GamePhase.PLAYING && state.alanDangerTimer > 0f) View.VISIBLE else View.GONE
    }

    private fun showGameOver(dist: Int, flasks: Int) {
        updateHud()
        overSummary.text = "Distance: ${dist}m   |   Best: ${state.bestDistance}m\nSteel Flasks: $flasks"
        overOverlay.visibility = View.VISIBLE
    }

    private fun pillBg(fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = 32f
            setColor(Color.parseColor(fillHex))
            setStroke(4, Color.parseColor(strokeHex))
        }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
    }

    override fun onPause() {
        super.onPause()
        glView.onPause()
    }
}
