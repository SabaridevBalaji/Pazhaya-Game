package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

object LevelGenerator {
    fun spawnPattern(
        baseZ: Float,
        obstacles: MutableList<ObstacleEntity>,
        flasks: MutableList<FlaskEntity>,
        powerups: MutableList<PowerupEntity>
    ) {
        val safeLane = Random.nextInt(3)
        val others = listOf(0, 1, 2).filter { it != safeLane }
        val r = Random.nextFloat()

        when {
            r < 0.30f -> {
                // Multi-step 3D Stairs -> Elevated Countertop Deck with high-road Bottles!
                obstacles.add(ObstacleEntity(ObstacleKind.RAMP, safeLane, baseZ + 2.6f, 0f, 2.08f, 2.7f, walkable = true))
                obstacles.add(ObstacleEntity(ObstacleKind.DECK, safeLane, baseZ - 6.4f, 0f, 2.1f, 6.3f, walkable = true))
                obstacles.add(
                    ObstacleEntity(
                        if (Random.nextBoolean()) ObstacleKind.SOFA else ObstacleKind.TABLE,
                        others[0], baseZ - 3.5f, 0f, 2.35f, 1.2f
                    )
                )
                for (i in 0 until 6) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 2.35f, baseZ - 1.4f - i * 1.9f))
                }
                val kind = PowerupKind.values()[Random.nextInt(PowerupKind.values().size)]
                powerups.add(PowerupEntity(kind, RunnerConfig.LANE_X[safeLane], 2.35f, baseZ - 12.2f))
            }
            r < 0.56f -> {
                // Jump Table -> Immediate Slide Banner chain!
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, safeLane, baseZ + 2.2f, 0f, 1.05f, 0.62f))
                obstacles.add(ObstacleEntity(ObstacleKind.BANNER, safeLane, baseZ - 6.6f, 1.12f, 2.6f, 0.62f))
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ - 2.0f, 0f, 2.35f, 1.2f))
                for (i in -1..1) {
                    val fy = max(0.32f, 2.25f - abs(i) * 0.4f)
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], fy, baseZ + 2.2f + i * 1.9f))
                }
            }
            r < 0.78f -> {
                // Diagonal weave forcing crisp lane switches
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ + 1.5f, 0f, 2.35f, 1.2f))
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, safeLane, baseZ - 5.2f, 0f, 1.05f, 0.62f))
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[1], baseZ - 5.2f, 0f, 2.35f, 1.2f))
                for (i in 0 until 4) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.25f, baseZ + 3.2f - i * 1.7f))
                }
            }
            else -> {
                obstacles.add(ObstacleEntity(ObstacleKind.BALL, others[0], baseZ - 11f, 0f, 1.48f, 0.62f, speedZ = 7.2f))
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, others[1], baseZ, 0f, 1.05f, 0.62f))
                for (i in -1..2) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.26f, baseZ + i * 2.1f))
                }
            }
        }

        if (r >= 0.30f && Random.nextFloat() < 0.28f) {
            val kind = PowerupKind.values()[Random.nextInt(PowerupKind.values().size)]
            powerups.add(PowerupEntity(kind, RunnerConfig.LANE_X[safeLane], 0.35f, baseZ - 8.2f))
        }
    }
}
