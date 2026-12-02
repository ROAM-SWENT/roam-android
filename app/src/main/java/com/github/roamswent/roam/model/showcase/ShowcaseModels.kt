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
)
