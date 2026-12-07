package app.svitlograf.model

actual fun List<Region>.sortedByName(language: String): List<Region> =
    sortedBy { it.name(language) }
