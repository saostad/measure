package com.measure.arruler.math

import com.measure.arruler.model.LengthUnit
import java.util.Locale
import kotlin.math.abs

object UnitFormatter {

    fun formatLength(meters: Float, unit: LengthUnit): String {
        val value = abs(meters.toDouble()) * unit.fromMetersFactor
        return when (unit) {
            LengthUnit.METERS -> String.format(Locale.US, "%.2f m", value)
            LengthUnit.CENTIMETERS -> String.format(Locale.US, "%.1f cm", value)
            LengthUnit.MILLIMETERS -> String.format(Locale.US, "%.0f mm", value)
            LengthUnit.FEET -> String.format(Locale.US, "%.2f ft", value)
            LengthUnit.INCHES -> String.format(Locale.US, "%.1f in", value)
        }
    }

    fun formatDistanceShort(meters: Float, unit: LengthUnit): String {
        val value = abs(meters.toDouble()) * unit.fromMetersFactor
        return when (unit) {
            LengthUnit.METERS -> if (value >= 10.0) {
                String.format(Locale.US, "%.1f m", value)
            } else {
                String.format(Locale.US, "%.2f m", value)
            }
            LengthUnit.CENTIMETERS -> String.format(Locale.US, "%.0f cm", value)
            LengthUnit.MILLIMETERS -> String.format(Locale.US, "%.0f mm", value)
            LengthUnit.FEET -> String.format(Locale.US, "%.1f ft", value)
            LengthUnit.INCHES -> String.format(Locale.US, "%.1f in", value)
        }
    }

    fun formatArea(sqMeters: Float, unit: LengthUnit): String {
        val factor = unit.fromMetersFactor * unit.fromMetersFactor
        val value = abs(sqMeters.toDouble()) * factor
        return when (unit) {
            LengthUnit.METERS -> if (value < 1.0) {
                String.format(Locale.US, "%.2f %s", value, unit.areaSymbol)
            } else {
                String.format(Locale.US, "%.1f %s", value, unit.areaSymbol)
            }
            LengthUnit.CENTIMETERS, LengthUnit.MILLIMETERS ->
                String.format(Locale.US, "%.0f %s", value, unit.areaSymbol)
            LengthUnit.FEET, LengthUnit.INCHES ->
                String.format(Locale.US, "%.2f %s", value, unit.areaSymbol)
        }
    }

    fun formatVolume(cubicMeters: Float, unit: LengthUnit): String {
        val factor = unit.fromMetersFactor * unit.fromMetersFactor * unit.fromMetersFactor
        val value = abs(cubicMeters.toDouble()) * factor
        return when (unit) {
            LengthUnit.METERS -> when {
                value < 0.01 -> String.format(Locale.US, "%.4f %s", value, unit.volumeSymbol)
                value < 1.0 -> String.format(Locale.US, "%.3f %s", value, unit.volumeSymbol)
                else -> String.format(Locale.US, "%.2f %s", value, unit.volumeSymbol)
            }
            LengthUnit.CENTIMETERS, LengthUnit.MILLIMETERS ->
                String.format(Locale.US, "%.0f %s", value, unit.volumeSymbol)
            LengthUnit.FEET -> String.format(Locale.US, "%.2f %s", value, unit.volumeSymbol)
            LengthUnit.INCHES -> String.format(Locale.US, "%.1f %s", value, unit.volumeSymbol)
        }
    }

    fun formatAngle(degrees: Float): String {
        val rounded = kotlin.math.round(degrees)
        return if (abs(degrees - rounded) < 0.15f) {
            String.format(Locale.US, "%.0f°", rounded)
        } else {
            String.format(Locale.US, "%.1f°", degrees)
        }
    }
}
