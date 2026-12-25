package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class GamePhase { MENU, PLAYING, OVER }

enum class HamsterAge(val label: String, val speedBonus: Float, val bonusFlaskChance: Float) {
    PUTHIYA("Puthiya (New)", 1.0f, 0.0f),
    PAZHAYA("Pazhaya (Old)", 0.92f, 0.25f)
}

enum class HamsterSkin(
    val displayName: String,
    val baseR: Float, val baseG: Float, val baseB: Float,
    val spotR: Float, val spotG: Float, val spotB: Float,
    val hasSpot: Boolean
) {
    BLACK("Black", 0.16f, 0.17f, 0.21f, 0.16f, 0.17f, 0.21f, false),
    WHITE_BROWN("White w/ Brown", 0.97f, 0.95f, 0.91f, 0.56f, 0.32f, 0.15f, true),
    BROWN_WHITE("Brown w/ White", 0.58f, 0.34f, 0.17f, 0.98f, 0.96f, 0.93f, true),
    BLACK_WHITE("Black w/ White", 0.15f, 0.16f, 0.20f, 0.96f, 0.96f, 0.94f, true),
    WHITE_BLACK("White w/ Spots", 0.98f, 0.98f, 0.98f, 0.12f, 0.13f, 0.16f, true)
}

enum class ObstacleKind { TABLE, BANNER, SOFA, BALL }

data class ObstacleEntity(
    val kind: ObstacleKind,
    val lane: Int,
    var z: Float,
    val minY: Float,
    val height: Float,
    val halfZ: Float,
    val speedZ: Float = 0f,
    var hit: Boolean = false
)

data class FlaskEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var spin: Float = 0f,
    var collected: Boolean = false
)

object RunnerConfig {
    const val LANE_WIDTH = 2.4f
    val LANE_X = floatArrayOf(-LANE_WIDTH, 0f, LANE_WIDTH)
    const val HALL_HALF_W = 4.6f
    const val SEG_LEN = 18f
    const val SEG_COUNT = 5
}

class RunnerState(private val onHudUpdate: () -> Unit, private val onGameOver: (Int, Int) -> Unit) {
    @Volatile var phase: GamePhase = GamePhase.MENU
    @Volatile var skin: HamsterSkin = HamsterSkin.WHITE_BROWN
    @Volatile var age: HamsterAge = HamsterAge.PUTHIYA

    @Volatile var lane: Int = 1
    @Volatile var playerX: Float = 0f
    @Volatile var playerY: Float = 0f
    private var vy: Float = 0f
    @Volatile var slideTimer: Float = 0f
    @Volatile var speed: Float = 17.5f
    @Volatile var distance: Float = 0f
    @Volatile var flasksCollected: Int = 0
    @Volatile var alanDangerTimer: Float = 0f
    @Volatile var alanZ: Float = 5.4f
    @Volatile var alanX: Float = 0.5f
    @Volatile var runTime: Float = 0f
    @Volatile var shake: Float = 0f
    @Volatile var scrollZ: Float = 0f
    @Volatile var bestDistance: Int = 0
    @Volatile var totalFlasksBank: Int = 0

    val obstacles = mutableListOf<ObstacleEntity>()
    val flasks = mutableListOf<FlaskEntity>()
    private var nextSpawnZ = -22f
    private var hudAccum = 0f

    @Synchronized
    fun startRun() {
        obstacles.clear()
        flasks.clear()
        lane = 1
        playerX = 0f
        playerY = 0f
        vy = 0f
        slideTimer = 0f
        speed = if (age == HamsterAge.PUTHIYA) 18.2f else 17.0f
        distance = 0f
        flasksCollected = 0
        alanDangerTimer = 0f
        alanZ = 5.6f
        alanX = 0.5f
        runTime = 0f
        shake = 0f
        nextSpawnZ = -22f
        repeat(4) {
            LevelGenerator.spawnPattern(nextSpawnZ, obstacles, flasks)
            nextSpawnZ -= 18f
        }
        phase = GamePhase.PLAYING
        onHudUpdate()
    }

    @Synchronized
    fun moveLane(delta: Int) {
        if (phase != GamePhase.PLAYING) return
        lane = max(0, min(2, lane + delta))
    }

    @Synchronized
    fun jump() {
        if (phase != GamePhase.PLAYING) return
        if (playerY <= 0.08f) {
            vy = if (age == HamsterAge.PUTHIYA) 13.8f else 13.0f
            slideTimer = 0f
        }
    }

    @Synchronized
    fun slide() {
        if (phase != GamePhase.PLAYING) return
        if (playerY > 0.1f) vy = -22f // Fast-drop
        slideTimer = 0.62f
    }

    @Synchronized
    fun update(rawDt: Float) {
        val dt = min(0.05f, max(0f, rawDt))
        runTime += dt

        if (phase != GamePhase.PLAYING) {
            return
        }

        speed = min(33f, speed + dt * 0.22f)
        distance += speed * dt * 0.65f
        scrollZ = (scrollZ + speed * dt) % RunnerConfig.SEG_LEN
        if (alanDangerTimer > 0f) alanDangerTimer = max(0f, alanDangerTimer - dt)
        if (shake > 0f) shake = max(0f, shake - dt * 1.8f)

        // Smooth lane snap
        val targetX = RunnerConfig.LANE_X[lane]
        val snap = if (age == HamsterAge.PUTHIYA) 15.5f else 12.2f
        playerX += (targetX - playerX) * min(1f, dt * snap)

        // Jump physics
        if (playerY > 0f || vy > 0f) {
            playerY += vy * dt
            vy -= 36f * dt
            if (playerY <= 0f) {
                playerY = 0f
                vy = 0f
            }
        }
        if (slideTimer > 0f) slideTimer = max(0f, slideTimer - dt)

        // Alan H.R Berg chaser position (Subway Surfers spacing — visible, never blocking camera!)
        val targetAlanZ = if (alanDangerTimer > 0f) 2.55f else 4.95f
        alanZ += (targetAlanZ - alanZ) * min(1f, dt * 6f)
        val sideOffset = if (alanDangerTimer > 0f) 0.35f else 0.72f
        alanX += (playerX * 0.85f + sideOffset - alanX) * min(1f, dt * 5f)

        // Spawn hallway chunks ahead
        nextSpawnZ += speed * dt
        if (nextSpawnZ > -40f) {
            LevelGenerator.spawnPattern(nextSpawnZ - 18f, obstacles, flasks)
            nextSpawnZ -= max(13.5f, 19f - (speed - 17f) * 0.24f)
        }

        // Update obstacles & collision checks
        val hTop = if (slideTimer > 0f) playerY + 0.56f else playerY + 1.0f
        val obsIter = obstacles.iterator()
        while (obsIter.hasNext()) {
            val o = obsIter.next()
            o.z += (speed + o.speedZ) * dt
            val ox = RunnerConfig.LANE_X[o.lane]
            if (!o.hit && abs(o.z) < o.halfZ + 0.35f && abs(ox - playerX) < 0.9f) {
                val overlapY = playerY < o.height - 0.12f && hTop > o.minY + 0.08f
                if (overlapY) {
                    o.hit = true
                    if (o.kind == ObstacleKind.SOFA || o.kind == ObstacleKind.BALL || alanDangerTimer > 0f) {
                        triggerGameOver()
                        return
                    } else {
                        alanDangerTimer = 4.6f
                        shake = 0.4f
                    }
                }
            }
            if (o.z > 12f) obsIter.remove()
        }

        // Update pink-blue gradient steel flask bottles
        val fIter = flasks.iterator()
        while (fIter.hasNext()) {
            val f = fIter.next()
            f.z += speed * dt
            f.spin += dt * 3.1f
            val dx = f.x - playerX
            val dy = f.y - (playerY + 0.45f)
            if (!f.collected && dx * dx + dy * dy + f.z * f.z < 1.38f) {
                f.collected = true
                val bonus = if (Math.random() < age.bonusFlaskChance) 1 else 0
                flasksCollected += 1 + bonus
                fIter.remove()
                continue
            }
            if (f.z > 10f) fIter.remove()
        }

        hudAccum += dt
        if (hudAccum >= 0.08f) {
            hudAccum = 0f
            onHudUpdate()
        }
    }

    private fun triggerGameOver() {
        phase = GamePhase.OVER
        shake = 0.6f
        val d = distance.toInt()
        if (d > bestDistance) bestDistance = d
        totalFlasksBank += flasksCollected
        onGameOver(d, flasksCollected)
    }
}
