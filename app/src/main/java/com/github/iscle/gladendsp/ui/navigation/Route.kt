package com.github.iscle.gladendsp.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable data object Home : Route
    @Serializable data object Devices : Route
    @Serializable data object Presets : Route
    @Serializable data object Settings : Route

    @Serializable data class DeviceDetail(val btAddress: String) : Route
    @Serializable data object Eq : Route
    @Serializable data object Filters : Route
    @Serializable data object Mixer : Route
    @Serializable data object Delay : Route
    @Serializable data object Levels : Route
    @Serializable data object Phase : Route
    @Serializable data object Chart : Route
    @Serializable data object TimeAlign : Route
    @Serializable data object Firmware : Route
    @Serializable data object Terminal : Route
    @Serializable data object CrossoverWizard : Route
    @Serializable data object PickModel : Route
}
