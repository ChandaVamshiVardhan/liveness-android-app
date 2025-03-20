package io.ooru.face.liveness.sdk.pipeline.alg

sealed class Color(val colorCode:Int) {
    object Red : Color(0xFFFF0000.toInt())
    object Green : Color(0xFF00FF00.toInt())
    object Blue : Color(0xFF0000FF.toInt())
    companion object {
        fun values(): List<Color> {
            return listOf(Red, Green, Blue)
        }
    }

    fun getRed(): Int {
        return (colorCode shr 16) and 0xFF
    }
    fun getGreen(): Int {
        return (colorCode shr 8) and 0xFF
    }
    fun getBlue(): Int {
        return colorCode and 0xFF
    }

    operator fun component1(): Int {
        return getRed()
    }

    operator fun component2(): Int {
        return getGreen()
    }

    operator fun component3(): Int {
        return getBlue()
    }

    override fun toString(): String {
        val (r,g,b) = this
        return "Color(${r},${g},${b})"
    }
}