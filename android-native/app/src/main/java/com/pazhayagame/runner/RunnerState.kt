package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class GamePhase { MENU, INTRO, PLAYING, PAUSED, CAUGHT, OVER }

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
    BLACK("Black", 0.20f, 0.21f, 0.25f, 0.20f, 0.21f, 0.25f, false),
    WHITE_BROWN("White w/ Brown", 0.97f, 0.95f, 0.90f, 0.62f, 0.35f, 0.16f, true),
    BROWN_WHITE("Brown w/ White", 0.62f, 0.36f, 0.18f, 0.98f, 0.96f, 0.92f, true),
    BLACK_WHITE("Black w/ White", 0.18f, 0.19f, 0.24f, 0.96f, 0.96f, 0.94f, true),
    WHITE_BLACK("White w/ Spots", 0.98f, 0.98f, 0.97f, 0.14f, 0.15f, 0.19f, true)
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
    const val HALL_HALF_W = 6.9f
    const val SEG_LEN = 18f
    const val SEG_COUNT = 7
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
    @Volatile var playerTilt: Float = 0f
    @Volatile var playerSquash: Float = 1f
    @Volatile var groundY: Float = 0f
    private var vy: Float = 0f
    private var jumpsLeft: Int = 2
    private var coyoteTimer: Float = 0f
    private var jumpBuffer: Float = 0f
    @Volatile var slideTimer: Float = 0f

    @Volatile var speed: Float = 17.5f
    @Volatile var distance: Float = 0f
    @Volatile var score: Float = 0f
    @Volatile var baseMult: Int = 1
    @Volatile var permMult: Int = 1
    @Volatile var bottlesCollected: Int = 0

    @Volatile var alanDangerTimer: Float = 0f
    @Volatile var alanZ: Float = 15.5f
    @Volatile var alanX: Float = 0f
    @Volatile var introTimer: Float = 0f
    @Volatile var caughtTimer: Float = 0f
    @Volatile var runTime: Float = 0f
    @Volatile var shake: Float = 0f
    @Volatile var scrollZ: Float = 0f
    @Volatile var recycledSegments: Int = 0
    @Volatile var stumbleFlash: Float = 0f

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
    private var nextSpawnZ = -26f
    private var hudAccum = 0f

    fun activeMult(): Int = baseMult * (if (doubleTime > 0f) 2 else 1) * (if (feverTime > 0f) 2 else 1)

    @Synchronized
    fun seedMenuPreview() {
        obstacles.clear()
        flasks.clear()
        powerups.clear()
        lane = 1
        playerX = 0f
        playerY = 0f
        playerTilt = 0f
        playerSquash = 1f
        groundY = 0f
        alanX = 0f
        alanZ = 15.5f
        for (i in 0 until 5) {
            flasks.add(FlaskEntity(0f, 0.34f, -6f - i * 2.2f, spin = i * 0.5f))
        }
        obstacles.add(ObstacleEntity(ObstacleKind.SOFA, 0, -14f, 0f, 2.35f, 1.18f))
        obstacles.add(ObstacleEntity(ObstacleKind.TABLE, 2, -11f, 0f, 1.05f, 0.64f))
        obstacles.add(ObstacleEntity(ObstacleKind.RAMP, 2, -26f, 0f, 2.1f, 2.7f, walkable = true))
        obstacles.add(ObstacleEntity(ObstacleKind.DECK, 2, -35f, 0f, 2.1f, 6.3f, walkable = true))
        powerups.add(PowerupEntity(PowerupKind.JETPACK, -RunnerConfig.LANE_WIDTH, 0.45f, -9f))
    }

    @Synchronized
    fun startRun() {
        obstacles.clear()
        flasks.clear()
        powerups.clear()
        lane = 1
        playerX = 0f
        playerY = 0f
        playerTilt = 0f
        playerSquash = 1f
        groundY = 0f
        vy = 0f
        jumpsLeft = 2
        coyoteTimer = 0.12f
        jumpBuffer = 0f
        slideTimer = 0f
        speed = if (age == HamsterAge.PUTHIYA) 17.8f else 16.6f
        distance = 0f
        score = 0f
        baseMult = permMult
        bottlesCollected = 0
        alanDangerTimer = 0f
        alanZ = 5.4f
        alanX = 0f
        introTimer = 0f
        caughtTimer = 0f
        runTime = 0f
        shake = 0f
        stumbleFlash = 0f
        shieldTime = 0f
        magnetTime = 0f
        doubleTime = 0f
        jetpackTime = 0f
        landGrace = 0f
        feverCharge = 0f
        feverTime = 0f
        skyBottleTimer = 0f
        nextSpawnZ = -26f
        LevelGenerator.reset()
        repeat(4) {
            val spacing = LevelGenerator.spawnPattern(nextSpawnZ, speed, false, obstacles, flasks, powerups)
            nextSpawnZ -= spacing
        }
        phase = GamePhase.INTRO
        onCallout("HEY! STOP THAT HAMSTER!")
        SoundManager.playWoodStumble()
        onHudUpdate()
    }

    @Synchronized
    fun togglePause() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
            onHudUpdate()
        } else if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
            onHudUpdate()
        }
    }

    @Synchronized
    fun moveLane(delta: Int) {
        if (phase != GamePhase.PLAYING && phase != GamePhase.INTRO) return
        val next = max(0, min(2, lane + delta))
        if (next != lane) {
            lane = next
            playerTilt = delta * 0.42f
        }
    }

    @Synchronized
    fun jump() {
        if (phase != GamePhase.PLAYING || jetpackTime > 0f) return
        if (playerY <= groundY + 0.2f || coyoteTimer > 0f) {
            performJump(false)
        } else if (jumpsLeft > 0) {
            performJump(true)
        } else {
            jumpBuffer = 0.14f
        }
    }

    private fun performJump(isDouble: Boolean) {
        vy = if (isDouble) {
            if (age == HamsterAge.PUTHIYA) 13.8f else 13.0f
        } else {
            if (age == HamsterAge.PUTHIYA) 14.4f else 13.5f
        }
        jumpsLeft = if (isDouble) 0 else 1
        coyoteTimer = 0f
        jumpBuffer = 0f
        slideTimer = 0f
        playerSquash = 1.24f
        SoundManager.playJump(isDouble)
        if (isDouble) onCallout("DOUBLE JUMP!")
    }

    @Synchronized
    fun slide() {
        if (phase != GamePhase.PLAYING) return
        if (playerY > groundY + 0.15f) vy = -24f
        slideTimer = 0.62f
        playerSquash = 0.62f
    }

    @Synchronized
    fun update(rawDt: Float) {
        val dt = min(0.05f, max(0f, rawDt))
        if (phase == GamePhase.PAUSED) return
        runTime += dt

        if (phase == GamePhase.MENU) {
            for (f in flasks) f.spin += dt * 2.8f
            for (p in powerups) p.spin += dt * 2.6f
            return
        }

        if (phase == GamePhase.INTRO) {
            introTimer += dt
            val p = min(1f, introTimer / 1.85f)
            val ease = 1f - (1f - p) * (1f - p) * (1f - p)
            alanZ = 5.4f + ease * 11.2f
            playerY = sin(min(1f, p / 0.55f) * 3.14159f) * 1.15f
            val targetX = RunnerConfig.LANE_X[lane]
            playerX += (targetX - playerX) * min(1f, dt * 15f)
            playerTilt += (0f - playerTilt) * min(1f, dt * 10f)
            if (p >= 1f) {
                phase = GamePhase.PLAYING
                playerY = 0f
                alanZ = 16.5f
            }
            return
        }

        if (phase == GamePhase.CAUGHT) {
            caughtTimer += dt
            alanX += (0f - alanX) * min(1f, dt * 7.0f)
            alanZ += (1.3f - alanZ) * min(1f, dt * 7.0f)
            if (shake > 0f) shake = max(0f, shake - dt * 1.6f)
            if (stumbleFlash > 0f) stumbleFlash = max(0f, stumbleFlash - dt * 2.0f)
            if (caughtTimer >= 1.35f) {
                phase = GamePhase.OVER
                onGameOver(score.toInt(), distance.toInt(), bottlesCollected)
            }
            return
        }

        if (phase != GamePhase.PLAYING) return

        speed = min(31f, speed + dt * 0.20f)
        val effSpeed = if (feverTime > 0f) speed * 1.24f else speed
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
        if (stumbleFlash > 0f) stumbleFlash = max(0f, stumbleFlash - dt * 2.6f)
        if (jetpackTime > 0f) {
            jetpackTime = max(0f, jetpackTime - dt)
            if (jetpackTime == 0f) landGrace = 1.9f
        }
        if (shake > 0f) shake = max(0f, shake - dt * 1.8f)

        val targetX = RunnerConfig.LANE_X[lane]
        val snap = if (age == HamsterAge.PUTHIYA) 16.5f else 13.0f
        playerX += (targetX - playerX) * min(1f, dt * snap)
        playerTilt += (0f - playerTilt) * min(1f, dt * 10f)
        playerSquash += (1f - playerSquash) * min(1f, dt * 11f)

        // Elevated 6-step stair & countertop deck collision with prevY anti-tunneling
        val prevY = playerY
        val prevGroundY = groundY
        groundY = 0f
        for (o in obstacles) {
            if (!o.walkable) continue
            val ox = RunnerConfig.LANE_X[o.lane]
            if (abs(ox - playerX) < 1.34f && abs(o.z) < o.halfZ + 0.56f) {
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
            coyoteTimer = 0.12f
        }

        if (jetpackTime > 0f) {
            playerY += (7.8f - playerY) * min(1f, dt * 4.8f)
            vy = 0f
            slideTimer = 0f
            jumpsLeft = 2
            coyoteTimer = 0.12f
            skyBottleTimer -= dt
            if (skyBottleTimer <= 0f) {
                skyBottleTimer = 0.24f
                val skyLane = (Math.random() * 3).toInt()
                flasks.add(FlaskEntity(RunnerConfig.LANE_X[skyLane], 7.7f, -52f))
            }
        } else if (playerY > groundY || vy > 0f) {
            if (prevY <= prevGroundY + 0.12f && vy <= 0f) coyoteTimer = 0.12f
            if (coyoteTimer > 0f) coyoteTimer = max(0f, coyoteTimer - dt)
            playerY += vy * dt
            vy -= 36f * dt
            if (playerY <= groundY) {
                playerY = groundY
                if (vy < -6f) playerSquash = 0.78f
                vy = 0f
                jumpsLeft = 2
                coyoteTimer = 0.12f
                if (jumpBuffer > 0f) performJump(false)
            }
        } else {
            coyoteTimer = 0.12f
            if (jumpBuffer > 0f) performJump(false)
        }
        if (jumpBuffer > 0f) jumpBuffer = max(0f, jumpBuffer - dt)
        if (slideTimer > 0f) slideTimer = max(0f, slideTimer - dt)

        // Authentic Subway Surfers spacing: Alan stays hidden behind camera unless danger!
        val targetAlanZ = if (alanDangerTimer > 0f) 3.4f else 16.5f
        alanZ += (targetAlanZ - alanZ) * min(1f, dt * 6.5f)
        alanX += (playerX - alanX) * min(1f, dt * 6.5f)

        // Spawn non-overlapping chunks far down the hall so player always sees them early!
        nextSpawnZ += effSpeed * dt
        while (nextSpawnZ > -62f) {
            val spacing = LevelGenerator.spawnPattern(nextSpawnZ, effSpeed, jetpackTime > 0f, obstacles, flasks, powerups)
            nextSpawnZ -= spacing
        }

        // Obstacles
        val hTop = if (slideTimer > 0f) playerY + 0.56f else playerY + 0.96f
        val obsIter = obstacles.iterator()
        while (obsIter.hasNext()) {
            val o = obsIter.next()
            o.z += (effSpeed + o.speedZ) * dt
            val ox = RunnerConfig.LANE_X[o.lane]
            if (!o.walkable && !o.hit && jetpackTime <= 0f && landGrace <= 0f && abs(o.z) < o.halfZ + 0.30f && abs(ox - playerX) < 0.84f) {
                if (playerY < o.height - 0.12f && hTop > o.minY + 0.08f) {
                    o.hit = true
                    if (shieldTime > 0f) {
                        shieldTime = 0f
                        shake = 0.25f
                        SoundManager.playPowerup()
                        onCallout("SHIELD SAVED YOU!")
                        obsIter.remove()
                        continue
                    } else if (o.kind == ObstacleKind.SOFA || o.kind == ObstacleKind.BALL || alanDangerTimer > 0f) {
                        triggerCaught()
                        return
                    } else {
                        alanDangerTimer = 4.6f
                        shake = 0.45f
                        stumbleFlash = 0.85f
                        SoundManager.playWoodStumble()
                        onCallout("STUMBLED! ALAN IS CLOSE!")
                    }
                }
            }
            if (!o.walkable && !o.hit && !o.nearMiss && o.z > 0.7f && o.z < 1.9f && abs(ox - playerX) < 2.65f) {
                o.nearMiss = true
                val bonus = 50 * activeMult()
                score += bonus
                onCallout("CLOSE CALL! +$bonus")
            }
            if (o.z > 14f) obsIter.remove()
        }

        // Pink-blue gradient Bottles (magnetized ONLY while magnetTime > 0!)
        val fIter = flasks.iterator()
        while (fIter.hasNext()) {
            val f = fIter.next()
            f.z += effSpeed * dt
            f.spin += dt * 3.2f
            if (magnetTime > 0f && f.z > -15f && f.z < 2.5f) {
                f.x += (playerX - f.x) * min(1f, dt * 11f)
                f.y += ((playerY + 0.45f) - f.y) * min(1f, dt * 11f)
            }
            val dx = f.x - playerX
            val dy = f.y - (playerY + 0.48f)
            if (!f.collected && dx * dx + dy * dy + f.z * f.z < 1.6f) {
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
            if (f.z > 12f) fIter.remove()
        }

        // Power-ups
        val pIter = powerups.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.z += effSpeed * dt
            p.spin += dt * 3.3f
            if (!p.collected && abs(p.x - playerX) < 1.3f && abs(p.y - playerY) < 2.2f && abs(p.z) < 1.3f) {
                p.collected = true
                when (p.kind) {
                    PowerupKind.SHIELD -> { shieldTime = 9f; onCallout("SHIELD!") }
                    PowerupKind.MAGNET -> { magnetTime = 8f; onCallout("MAGNET!") }
                    PowerupKind.DOUBLE -> { doubleTime = 10f; onCallout("2x MULT!") }
                    PowerupKind.JETPACK -> { jetpackTime = 7.5f; skyBottleTimer = 0.08f; onCallout("JETPACK!") }
                }
                SoundManager.playPowerup()
                pIter.remove()
                continue
            }
            if (p.z > 12f) pIter.remove()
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
        shake = 0.6f
        stumbleFlash = 1.0f
        alanCaughtCount += 1
        val d = distance.toInt()
        if (d > bestDistance) bestDistance = d
        totalBottlesBank += bottlesCollected
        SoundManager.playCaught()
        onHudUpdate()
    }
}
