package app.brokoli5191.selkie.settings

/** What a download gets besides its picture and sound, or what is cut out of it. */
object Extras : SettingGroup() {
    val Metadata = switch("embed_metadata", true)
    val Thumbnail = switch("embed_thumbnail", false)
    /** Makes covers of songs square. */
    val CropArtwork = switch("crop_artwork", false)
    /** As a picture of its own. */
    val SaveThumbnail = switch("save_thumbnail", false)
    val SponsorBlock = switch("sponsorblock", false)
    /** What SponsorBlock cuts out, separated by commas. */
    val SponsorCategories = text("sponsorblock_categories", "default")
}
