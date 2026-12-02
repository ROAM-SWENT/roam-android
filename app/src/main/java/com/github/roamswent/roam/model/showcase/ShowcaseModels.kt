// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.showcase

/** A saved monument that can be selected for the owner's profile showcase. */
data class ShowcaseMonument(
    val id: String,
    val name: String,
    val location: String = "",
    val photoBytes: ByteArray = ByteArray(0),
) {
  override fun equals(other: Any?): Boolean =
      other is ShowcaseMonument &&
          id == other.id &&
          name == other.name &&
          location == other.location &&
          photoBytes.contentEquals(other.photoBytes)

  override fun hashCode(): Int =
      31 * (31 * (31 * id.hashCode() + name.hashCode()) + location.hashCode()) +
          photoBytes.contentHashCode()
}
