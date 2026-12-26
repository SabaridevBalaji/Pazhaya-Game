package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

object LevelGenerator {
    private var chunksSincePowerup = 2
    private var jetpackCooldown = 2

    fun reset() {
        chunksSincePowerup = 2
        jetpackCooldown = 2
    }

    private fun pickPowerupKind(jetpackActive: Boolean): PowerupKind {
        // Weighted like Subway Surfers: Jetpack is RARE (~10% weight + cooldown + never while flying!)
        val allowJetpack = jetpackCooldown <= 0 && !jetpackActive
        val r = Random.nextFloat()
        return if (allowJetpack) {
            when {
                r < 0.34f -> PowerupKind.MAGNET
                r < 0.64f -> PowerupKind.SHIELD
                r < 0.90f -> PowerupKind.DOUBLE
                else -> PowerupKind.JETPACK
            }
        } else {
            when {
                r < 0.38f -> PowerupKind.MAGNET
                r < 0.72f -> PowerupKind.SHIELD
                else -> PowerupKind.DOUBLE
            }
        }
    }

    /**
     * Spawns one fair, readable obstacle pattern starting around [baseZ]
     * and returns the distance to advance before the next pattern so chunks NEVER overlap.
     */
    fun spawnPattern(
        baseZ: Float,
        speed: Float,
        jetpackActive: Boolean,
        obstacles: MutableList<ObstacleEntity>,
        flasks: MutableList<FlaskEntity>,
        powerups: MutableList<PowerupEntity>
    ): Float {
        val safeLane = Random.nextInt(3)
        val others = listOf(0, 1, 2).filter { it != safeLane }
        chunksSincePowerup += 1
        if (jetpackCooldown > 0) jetpackCooldown -= 1
        val r = Random.nextFloat()

        val spacing = when {
            r < 0.28f -> {
                // 6-step wooden stairs -> Elevated Countertop Deck with 6 gradient Bottles + optional rare Power-up!
                obstacles.add(ObstacleEntity(ObstacleKind.RAMP, safeLane, baseZ, 0f, 2.1f, 2.7f, walkable = true))
                obstacles.add(ObstacleEntity(ObstacleKind.DECK, safeLane, baseZ - 9.0f, 0f, 2.1f, 6.3f, walkable = true))
                val sideKind = if (Random.nextBoolean()) ObstacleKind.SOFA else ObstacleKind.TABLE
                val sideH = if (sideKind == ObstacleKind.SOFA) 2.35f else 1.05f
                val sideHalfZ = if (sideKind == ObstacleKind.SOFA) 1.18f else 0.64f
                obstacles.add(ObstacleEntity(sideKind, others[0], baseZ - 4.5f, 0f, sideH, sideHalfZ))
                if (Random.nextFloat() < 0.65f) {
                    obstacles.add(ObstacleEntity(ObstacleKind.TABLE, others[1], baseZ - 10.2f, 0f, 1.05f, 0.64f))
                }
                for (i in 0 until 6) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 2.42f, baseZ - 3.6f - i * 1.9f))
                }
                if (chunksSincePowerup >= 2 && Random.nextFloat() < 0.45f) {
                    val kind = pickPowerupKind(jetpackActive)
                    powerups.add(PowerupEntity(kind, RunnerConfig.LANE_X[safeLane], 2.42f, baseZ - 14.5f))
                    chunksSincePowerup = 0
                    if (kind == PowerupKind.JETPACK) jetpackCooldown = 6
                }
                return 23.5f
            }
            r < 0.54f -> {
                // Jump Table -> Slide Banner rhythm chain with Bottle jump arc
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, safeLane, baseZ, 0f, 1.05f, 0.64f))
                obstacles.add(ObstacleEntity(ObstacleKind.BANNER, safeLane, baseZ - 9.2f, 1.16f, 2.65f, 0.58f))
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ - 3.2f, 0f, 2.35f, 1.18f))
                for (i in -1..1) {
                    val fy = max(0.36f, 2.35f - abs(i) * 0.55f)
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], fy, baseZ + i * 2.1f))
                }
                flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.34f, baseZ - 9.2f))
                19.0f
            }
            r < 0.78f -> {
                // Crisp diagonal weave across all 3 lanes
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ, 0f, 2.35f, 1.18f))
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, safeLane, baseZ - 7.0f, 0f, 1.05f, 0.64f))
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[1], baseZ - 7.0f, 0f, 2.35f, 1.18f))
                for (i in 0 until 4) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.34f, baseZ + 2.4f - i * 1.8f))
                }
                17.5f
            }
            else -> {
                // Rolling hamster ball + side table with clean safe lane trail of Bottles
                val ballSpeed = minOf(6.8f, 3.8f + (speed - 17f) * 0.14f)
                obstacles.add(ObstacleEntity(ObstacleKind.BALL, others[0], baseZ - 6.0f, 0f, 1.48f, 0.68f, speedZ = ballSpeed))
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, others[1], baseZ, 0f, 1.05f, 0.64f))
                for (i in -1..3) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.34f, baseZ - i * 2.1f))
                }
                17.0f
            }
        }

        if (chunksSincePowerup >= 2 && Random.nextFloat() < 0.22f) {
            val kind = pickPowerupKind(jetpackActive)
            powerups.add(PowerupEntity(kind, RunnerConfig.LANE_X[safeLane], 0.38f, baseZ - 8.2f))
            chunksSincePowerup = 0
            if (kind == PowerupKind.JETPACK) jetpackCooldown = 6
        }
        return spacing
    }
}
