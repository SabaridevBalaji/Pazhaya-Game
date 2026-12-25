package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class GamePhase { MENU, INTRO, PLAYING, CAUGHT, OVER }

enum class HamsterAge(val label: String, val speedBonus: Float, val bonusChance: Float) {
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

enum class ObstacleKind { TABLE, BANNER, SOFA, BALL, RAMP, DECK }
enum class PowerupKind { SHIELD, MAGNET, DOUBLE, JETPACK }

data class ObstacleEntity(
    val kind: ObstacleKind,
    val lane: Int,
    var z: Float,
    val minY: Float,
    val height: Float,
    val halfZ: Float,
    val speedZ: Float = 0f,
    val walkable: Boolean = false,
    var hit: Boolean = false,
    var nearMiss: Boolean = false
)

data class FlaskEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var spin: Float = 0f,
    var collected: Boolean = false
)

data class PowerupEntity(
    val kind: PowerupKind,
    var x: Float,
    var y: Float,
    var z: Float,
    var spin: Float = 0f,
    var collected: Boolean = false
)

object RunnerConfig {
    const val LANE_WIDTH = 2.65f
    val LANE_X = floatArrayOf(-LANE_WIDTH, 0f, LANE_WIDTH)
    const val HALL_HALF_W = 7.2f
    const val SEG_LEN = 18f
    const val SEG_COUNT = 5
}

class RunnerState(
    private val onHudUpdate: () -> Unit,
    private val onCallout: (String) -> Unit,
    private val onGameOver: (Int, Int, Int) -> Unit
) {
    @Volatile var phase: GamePhase = GamePhase.MENU
    @Volatile var skin: HamsterSkin = HamsterSkin.WHITE_BROWN
    @Volatile var age: HamsterAge = HamsterAge.PUTHIYA

    @Volatile var lane: Int = 1
    @Volatile var playerX: Float = 0f
    @Volatile var playerY: Float = 0f
    @Volatile var groundY: Float = 0f
    private var vy: Float = 0f
    private var jumpsLeft: Int = 2
    @Volatile var slideTimer: Float = 0f

    @Volatile var speed: Float = 17.5f
    @Volatile var distance: Float = 0f
    @Volatile var score: Float = 0f
    @Volatile var baseMult: Int = 1
    @Volatile var permMult: Int = 1
    @Volatile var bottlesCollected: Int = 0

    @Volatile var alanDangerTimer: Float = 0f
    @Volatile var alanZ: Float = 14.5f
    @Volatile var alanX: Float = 0f
    @Volatile var introTimer: Float = 0f
    @Volatile var caughtTimer: Float = 0f
    @Volatile var runTime: Float = 0f
    @Volatile var shake: Float = 0f
    @Volatile var scrollZ: Float = 0f
    @Volatile var recycledSegments: Int = 0

    @Volatile var shieldTime: Float = 0f
    @Volatile var magnetTime: Float = 0f
    @Volatile var doubleTime: Float = 0f
    @Volatile var jetpackTime: Float = 0f
    @Volatile var landGrace: Float = 0f
    @Volatile var feverCharge: Float = 0f
    @Volatile var feverTime: Float = 0f
    private var skyBottleTimer: Float = 0f

    @Volatile var bestDistance: Int = 0
    @Volatile var totalBottlesBank: Int = 0
    @Volatile var alanCaughtCount: Int = 54

    val obstacles = mutableListOf<ObstacleEntity>()
    val flasks = mutableListOf<FlaskEntity>()
    val powerups = mutableListOf<PowerupEntity>()
    private var nextSpawnZ = -24f
    private var hudAccum = 0f

    fun activeMult(): Int = baseMult * (if (doubleTime > 0f) 2 else 1) * (if (feverTime > 0f) 2 else 1)

    @Synchronized
    fun startRun() {
        obstacles.clear()
        flasks.clear()
        powerups.clear()
        lane = 1
        playerX = 0f
        playerY = 0f
        groundY = 0f
        vy = 0f
        jumpsLeft = 2
        slideTimer = 0f
        speed = if (age == HamsterAge.PUTHIYA) 18.2f else 17.0f
        distance = 0f
        score = 0f
        baseMult = permMult
        bottlesCollected = 0
        alanDangerTimer = 0f
        alanZ = 4.9f
        alanX = 0f
        introTimer = 0f
        caughtTimer = 0f
        runTime = 0f
        shake = 0f
        shieldTime = 0f
        magnetTime = 0f
        doubleTime = 0f
        jetpackTime = 0f
        landGrace = 0f
        feverCharge = 0f
        feverTime = 0f
        skyBottleTimer = 0f
        nextSpawnZ = -24f
        repeat(4) {
            LevelGenerator.spawnPattern(nextSpawnZ, obstacles, flasks, powerups)
            nextSpawnZ -= 18f
        }
        phase = GamePhase.INTRO
        onCallout("HEY! STOP THAT HAMSTER!")
        SoundManager.playWoodStumble()
        onHudUpdate()
    }

    @Synchronized
    fun moveLane(delta: Int) {
        if (phase != GamePhase.PLAYING) return
        lane = max(0, min(2, lane + delta))
    }

    @Synchronized
    fun jump() {
        if (phase != GamePhase.PLAYING || jetpackTime > 0f) return
        if (playerY <= groundY + 0.16f) {
            vy = if (age == HamsterAge.PUTHIYA) 14.0f else 13.2f
            jumpsLeft = 1
            slideTimer = 0f
            SoundManager.playJump(false)
        } else if (jumpsLeft > 0) {
            vy = if (age == HamsterAge.PUTHIYA) 13.6f else 12.8f
            jumpsLeft -= 1
            slideTimer = 0f
            SoundManager.playJump(true)
            onCallout("DOUBLE JUMP!")
        }
    }

    @Synchronized
    fun slide() {
        if (phase != GamePhase.PLAYING) return
        if (playerY > groundY + 0.1f) vy = -22f
        slideTimer = 0.62f
    }

    @Synchronized
    fun update(rawDt: Float) {
        val dt = min(0.05f, max(0f, rawDt))
        runTime += dt

        if (phase == GamePhase.INTRO) {
            introTimer += dt
            val p = min(1f, introTimer / 2.2f)
            val ease = 1f - (1f - p) * (1f - p) * (1f - p)
            alanZ = 4.9f + ease * 10.2f
            playerY = sinVal(min(1f, p / 0.55f) * 3.14159f) * 1.1f
            if (p >= 1f) {
                phase = GamePhase.PLAYING
                playerY = 0f
                alanZ = 14.5f
            }
            return
        }

        if (phase == GamePhase.CAUGHT) {
            caughtTimer += dt
            alanX += (0f - alanX) * min(1f, dt * 6.5f)
            alanZ += (1.25f - alanZ) * min(1f, dt * 6.5f)
            if (shake > 0f) shake = max(0f, shake - dt * 1.6f)
            if (caughtTimer >= 1.2f) {
                phase = GamePhase.OVER
                onGameOver(score.toInt(), distance.toInt(), bottlesCollected)
            }
            return
        }

        if (phase != GamePhase.PLAYING) return

        speed = min(33f, speed + dt * 0.22f)
        val effSpeed = if (feverTime > 0f) speed * 1.28f else speed
        if (feverTime > 0f) feverTime = max(0f, feverTime - dt)
        distance += effSpeed * dt * 0.65f
        baseMult = min(12, permMult + (distance / 160f).toInt())
        score += effSpeed * dt * 1.4f * activeMult()

        scrollZ += effSpeed * dt
        if (scrollZ >= RunnerConfig.SEG_LEN) {
            scrollZ -= RunnerConfig.SEG_LEN
            recycledSegments += 1
        }

        if (alanDangerTimer > 0f) alanDangerTimer = max(0f, alanDangerTimer - dt)
        if (shieldTime > 0f) shieldTime = max(0f, shieldTime - dt)
        if (magnetTime > 0f) magnetTime = max(0f, magnetTime - dt)
        if (doubleTime > 0f) doubleTime = max(0f, doubleTime - dt)
        if (landGrace > 0f) landGrace = max(0f, landGrace - dt)
        if (jetpackTime > 0f) {
            jetpackTime = max(0f, jetpackTime - dt)
            if (jetpackTime == 0f) landGrace = 1.8f
        }
        if (shake > 0f) shake = max(0f, shake - dt * 1.8f)

        val targetX = RunnerConfig.LANE_X[lane]
        val snap = if (age == HamsterAge.PUTHIYA) 15.5f else 12.2f
        playerX += (targetX - playerX) * min(1f, dt * snap)

        // Elevated stair / deck collision with prevY anti-tunneling!
        val prevY = playerY
        groundY = 0f
        for (o in obstacles) {
            if (!o.walkable) continue
            val ox = RunnerConfig.LANE_X[o.lane]
            if (abs(ox - playerX) < 1.32f && abs(o.z) < o.halfZ + 0.52f) {
                if (o.kind == ObstacleKind.RAMP) {
                    val t = max(0f, min(1f, (o.z + o.halfZ + 0.48f) / (o.halfZ * 2f)))
                    val stepY = (ceil(t * 6f) / 6f) * 2.22f
                    groundY = max(groundY, stepY)
                } else if (o.kind == ObstacleKind.DECK && (playerY >= 0.85f || prevY >= 0.85f)) {
                    groundY = max(groundY, 2.22f)
                }
            }
        }
        if (playerY < groundY && jetpackTime <= 0f) {
            playerY = groundY
            if (vy < 0f) vy = 0f
            jumpsLeft = 2
        }

        // Jetpack flight OR gravity jump
        if (jetpackTime > 0f) {
            playerY += (8.2f - playerY) * min(1f, dt * 4.8f)
            vy = 0f
            slideTimer = 0f
            jumpsLeft = 2
            skyBottleTimer -= dt
            if (skyBottleTimer <= 0f) {
                skyBottleTimer = 0.24f
                val skyLane = (Math.random() * 3).toInt()
                flasks.add(FlaskEntity(RunnerConfig.LANE_X[skyLane], 8.1f, -46f))
            }
        } else if (playerY > groundY || vy > 0f) {
            playerY += vy * dt
            vy -= 36f * dt
            if (playerY <= groundY) {
                playerY = groundY
                vy = 0f
                jumpsLeft = 2
            }
        }
        if (slideTimer > 0f) slideTimer = max(0f, slideTimer - dt)

        // Authentic Subway Surfers Alan chaser: hidden behind camera unless danger!
        val targetAlanZ = if (alanDangerTimer > 0f) 3.2f else 14.8f
        alanZ += (targetAlanZ - alanZ) * min(1f, dt * 6.5f)
        alanX += (playerX - alanX) * min(1f, dt * 6.5f)

        // Spawn chunks ahead
        nextSpawnZ += effSpeed * dt
        if (nextSpawnZ > -42f) {
            LevelGenerator.spawnPattern(nextSpawnZ - 18f, obstacles, flasks, powerups)
            nextSpawnZ -= max(13.5f, 19f - (effSpeed - 17f) * 0.24f)
        }

        // Obstacles
        val hTop = if (slideTimer > 0f) playerY + 0.56f else playerY + 1.0f
        val obsIter = obstacles.iterator()
        while (obsIter.hasNext()) {
            val o = obsIter.next()
            o.z += (effSpeed + o.speedZ) * dt
            val ox = RunnerConfig.LANE_X[o.lane]
            if (!o.walkable && !o.hit && jetpackTime <= 0f && landGrace <= 0f && abs(o.z) < o.halfZ + 0.34f && abs(ox - playerX) < 0.86f) {
                if (playerY < o.height - 0.1f && hTop > o.minY + 0.06f) {
                    o.hit = true
                    if (shieldTime > 0f) {
                        shieldTime = 0f
                        SoundManager.playPowerup()
                        obsIter.remove()
                        continue
                    } else if (o.kind == ObstacleKind.SOFA || o.kind == ObstacleKind.BALL || alanDangerTimer > 0f) {
                        triggerCaught()
                        return
                    } else {
                        alanDangerTimer = 4.6f
                        shake = 0.42f
                        SoundManager.playWoodStumble()
                        onCallout("STUMBLED! ALAN IS CLOSE!")
                    }
                }
            }
            if (!o.hit && !o.nearMiss && o.z > 0.6f && o.z < 1.8f && abs(ox - playerX) < 2.65f) {
                o.nearMiss = true
                val bonus = 50 * activeMult()
                score += bonus
                onCallout("CLOSE CALL! +$bonus")
            }
            if (o.z > 12f) obsIter.remove()
        }

        // Pink-blue Bottles (strictly magnetized ONLY while magnetTime > 0!)
        val fIter = flasks.iterator()
        while (fIter.hasNext()) {
            val f = fIter.next()
            f.z += effSpeed * dt
            f.spin += dt * 3.1f
            if (magnetTime > 0f && f.z > -12f && f.z < 2f) {
                f.x += (playerX - f.x) * dt * 11f
                f.y += ((playerY + 0.45f) - f.y) * dt * 11f
            }
            val dx = f.x - playerX
            val dy = f.y - (playerY + 0.45f)
            if (!f.collected && dx * dx + dy * dy + f.z * f.z < 1.42f) {
                f.collected = true
                val gain = (if (doubleTime > 0f) 2 else 1) + (if (Math.random() < age.bonusChance) 1 else 0)
                bottlesCollected += gain
                score += 15 * activeMult()
                if (feverTime <= 0f) {
                    feverCharge = min(100f, feverCharge + 7f)
                    if (feverCharge >= 100f) {
                        feverCharge = 0f
                        feverTime = 6f
                        SoundManager.playPowerup()
                        onCallout("FEVER RUSH! 2x SPEED & SCORE!")
                    }
                }
                SoundManager.playBottleClang()
                fIter.remove()
                continue
            }
            if (f.z > 10f) fIter.remove()
        }

        // Power-ups
        val pIter = powerups.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.z += effSpeed * dt
            p.spin += dt * 3.4f
            if (!p.collected && abs(p.x - playerX) < 1.25f && abs(p.y - playerY) < 2.2f && abs(p.z) < 1.25f) {
                p.collected = true
                when (p.kind) {
                    PowerupKind.SHIELD -> { shieldTime = 9f; onCallout("SHIELD!") }
                    PowerupKind.MAGNET -> { magnetTime = 8f; onCallout("MAGNET!") }
                    PowerupKind.DOUBLE -> { doubleTime = 10f; onCallout("2x MULT!") }
                    PowerupKind.JETPACK -> { jetpackTime = 7.5f; skyBottleTimer = 0.1f; onCallout("JETPACK!") }
                }
                SoundManager.playPowerup()
                pIter.remove()
                continue
            }
            if (p.z > 10f) pIter.remove()
        }

        hudAccum += dt
        if (hudAccum >= 0.08f) {
            hudAccum = 0f
            onHudUpdate()
        }
    }

    private fun triggerCaught() {
        phase = GamePhase.CAUGHT
        caughtTimer = 0f
        shake = 0.55f
        alanCaughtCount += 1
        val d = distance.toInt()
        if (d > bestDistance) bestDistance = d
        totalBottlesBank += bottlesCollected
        SoundManager.playCaught()
        onHudUpdate()
    }

    private fun sinVal(x: Float): Float = kotlin.math.sin(x.toDouble()).toFloat()
}
