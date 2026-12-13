package org.openlocus.app.data.model

data class FavoriteLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val description: String = "",
)