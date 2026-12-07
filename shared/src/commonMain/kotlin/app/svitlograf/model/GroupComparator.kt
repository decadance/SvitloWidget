package app.svitlograf.model

/** Natural order of outage groups: 1.1, 1.2, 2.1 … 10.1 */
object GroupComparator : Comparator<String> {
    override fun compare(first: String, second: String): Int {
        val firstParts = numberParts(first)
        val secondParts = numberParts(second)

        for (index in 0 until maxOf(firstParts.size, secondParts.size)) {
            val order = firstParts
                .getOrElse(index) { 0 }
                .compareTo(secondParts.getOrElse(index) { 0 })
            if (order != 0) return order
        }

        return first.compareTo(second)
    }

    /** "2.1" → [2, 1]; a part that is not a plain ASCII number counts as 0. */
    private fun numberParts(group: String): List<Int> =
        group
            .split('.')
            .map { part -> part.takeIf { it.all { char -> char in '0'..'9' } }?.toIntOrNull() ?: 0 }
}
