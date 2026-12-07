package app.svitlograf.model

class Feed(val regions: List<Region>) {
    fun region(id: String?): Region? = if (id == null) null else regionsById[id]

    private val regionsById = regions.associateBy { it.id }
}
