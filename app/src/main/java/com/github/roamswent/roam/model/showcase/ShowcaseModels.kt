// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.showcase

/** A saved monument that can be selected for the owner's profile showcase. */
data class ShowcaseMonument(
    val id: String,
    val name: String,
    val location: String = "",
    /** Thumbnail URL or storage reference resolved by the showcase backend. */
    val photoReference: String? = null,
    /** Original collection image, used when the guide stores its photo as Firestore bytes. */
    val photoBytes: ByteArray? = null,
    val wikidataId: String? = null,
    /** Scan time as Unix epoch milliseconds; null when the scan date is unavailable. */
    val discoveryDate: Long? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ShowcaseMonument) return false
    return id == other.id &&
        name == other.name &&
        location == other.location &&
        photoReference == other.photoReference &&
        photoBytes.contentEqualsNullable(other.photoBytes) &&
        wikidataId == other.wikidataId &&
        discoveryDate == other.discoveryDate
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + name.hashCode()
    result = 31 * result + location.hashCode()
    result = 31 * result + (photoReference?.hashCode() ?: 0)
    result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
    result = 31 * result + (wikidataId?.hashCode() ?: 0)
    result = 31 * result + (discoveryDate?.hashCode() ?: 0)
    return result
  }

  private fun ByteArray?.contentEqualsNullable(other: ByteArray?): Boolean =
      when {
        this === other -> true
        this == null || other == null -> false
        else -> contentEquals(other)
      }
}
