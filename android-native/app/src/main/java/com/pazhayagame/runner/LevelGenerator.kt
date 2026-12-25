package com.pazhayagame.runner

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

object LevelGenerator {
    fun spawnPattern(
        baseZ: Float,
        obstacles: MutableList<ObstacleEntity>,
        flasks: MutableList<FlaskEntity>
    ) {
        val safeLane = Random.nextInt(3)
        val others = listOf(0, 1, 2).filter { it != safeLane }
        val r = Random.nextFloat()

        when {
            r < 0.34f -> {
                val kind = if (Random.nextBoolean()) ObstacleKind.TABLE else ObstacleKind.BANNER
                obstacles.add(
                    ObstacleEntity(
                        kind = kind,
                        lane = safeLane,
                        z = baseZ,
                        minY = if (kind == ObstacleKind.BANNER) 1.12f else 0f,
                        height = if (kind == ObstacleKind.BANNER) 2.5f else 1.02f,
                        halfZ = 0.62f
                    )
                )
                if (Random.nextFloat() < 0.72f) {
                    obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ, 0f, 2.35f, 1.2f))
                }
                for (i in -2..2) {
                    val fy = if (kind == ObstacleKind.TABLE) max(0.26f, 2.02f - abs(i) * 0.42f) else 0.25f
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], fy, baseZ + i * 2.15f))
                }
            }
            r < 0.7f -> {
                obstacles.add(ObstacleEntity(ObstacleKind.SOFA, others[0], baseZ, 0f, 2.35f, 1.2f))
                if (Random.nextFloat() < 0.75f) {
                    val second = if (Random.nextBoolean()) ObstacleKind.TABLE else ObstacleKind.SOFA
                    obstacles.add(
                        ObstacleEntity(
                            second, others[1], baseZ, 0f,
                            if (second == ObstacleKind.SOFA) 2.35f else 1.02f,
                            if (second == ObstacleKind.SOFA) 1.2f else 0.62f
                        )
                    )
                }
                for (i in -2..2) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.26f, baseZ + i * 2.0f))
                }
            }
            else -> {
                obstacles.add(ObstacleEntity(ObstacleKind.BALL, others[0], baseZ - 11f, 0f, 1.48f, 0.62f, speedZ = 7.2f))
                obstacles.add(ObstacleEntity(ObstacleKind.TABLE, others[1], baseZ, 0f, 1.02f, 0.62f))
                for (i in -1..2) {
                    flasks.add(FlaskEntity(RunnerConfig.LANE_X[safeLane], 0.26f, baseZ + i * 2.1f))
                }
            }
        }
    }
}
