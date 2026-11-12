package com.fujivibe.render.tools

import com.fujivibe.render.Cube3DLut
import com.fujivibe.render.Rgb
import java.io.File

/**
 * Bakes `derived-luts/Rembrandt sRGB.cube` from [RembrandtCorrection] alone, the same way
 * [BakeCharcoalLut] does: no source `.cube`, the identity grid (sRGB-encoded coordinates, since the
 * app feeds the LUT gamma-encoded JPEG pixels) is run straight through the correction. Run via
 * `./gradlew :render:bakeRembrandtLut` after editing any of [RembrandtCorrection]'s constants.
 */
object BakeRembrandtLut {

    private val OUTPUT_LUT = File("derived-luts/Rembrandt sRGB.cube")

    const val GRID_SIZE = 32

    fun bake(size: Int = GRID_SIZE): Cube3DLut {
        val maxIndex = (size - 1).toFloat()
        val table = FloatArray(size * size * size * 3)
        var i = 0
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val corrected = RembrandtCorrection.correct(Rgb(r / maxIndex, g / maxIndex, b / maxIndex))
                    table[i++] = corrected.r
                    table[i++] = corrected.g
                    table[i++] = corrected.b
                }
            }
        }
        return Cube3DLut(size, table)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val baked = bake()
        OUTPUT_LUT.parentFile.mkdirs()
        OUTPUT_LUT.writeText(CubeLutWriter.write(baked))
        println("Wrote ${OUTPUT_LUT.path} (${baked.size}^3 grid)")
    }
}
