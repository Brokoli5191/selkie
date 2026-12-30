package app.brokoli5191.selkie.ui.sheet

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.PlaylistEntry
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class SheetScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()
    private val link = "https://www.example.com/watch?v=8nqXHkfQ2zU"
    private val picture =
        Format(
            formatId = "137",
            ext = "mp4",
            vcodec = "avc1",
            acodec = "none",
            width = 1920.0,
            height = 1080.0,
            fileSize = 184e6,
        )
    private val video =
        VideoInfo(
            id = "1",
            title = "How sea caves are made",
            uploader = "Coast and Tide",
            thumbnail = "https://example.com/wide",
            duration = 754.0,
            formats = listOf(picture),
            requestedFormats = listOf(picture),
        )
    private val song =
        VideoInfo(
            id = "2",
            title = "Lanterns",
            uploader = "Marta Holub",
            thumbnail = "https://example.com/cover",
            duration = 214.0,
            formats = listOf(Format("a", ext = "mp3", vcodec = "none", acodec = "mp3")),
        )

    /** @param above what lies on top of the sheet */
    private fun sheet(
        name: String,
        state: SheetState,
        press: String? = null,
        isOpen: Boolean = false,
        isStorageClosed: Boolean = false,
        obstacle: TaskState.Reason? = null,
        shortage: Shortage? = null,
        above: @Composable () -> Unit = {},
    ) {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                Sheet(onClosed = {}) {
                    SheetSteps(
                        state = state,
                        settings = settings,
                        templates =
                            listOf(CommandTemplate(1, "Songs as FLAC", "-x --audio-format flac")),
                        willFit = true,
                        isStorageClosed = isStorageClosed,
                        actions = nobody<SheetActions>(),
                        obstacle = obstacle,
                        shortage = shortage,
                    )
                }
                above()
            }
        }
        if (isOpen) compose.onNodeWithContentDescription("More options").press()
        if (press != null) compose.onNodeWithText(press).press()
        photograph("sheet/$name")
    }

    private fun options(answer: Answer, kind: DownloadKind = DownloadKind.Video) =
        SheetState(Step.Options, listOf(link), kind, answer)

    @Test
    fun links() {
        settings[Memory.SavedLinks] = listOf("https://example.com/later", "https://example.org/a")
        sheet("links", SheetState(Step.Links))
    }

    @Test fun loading() = sheet("loading", options(Answer.Loading))

    @Test fun video() = sheet("video", options(Answer.Media(video, DownloadPreferences())))

    @Test
    fun more() = sheet("more", options(Answer.Media(video, DownloadPreferences())), isOpen = true)

    @Test
    fun song() =
        sheet("song", options(Answer.Media(song, DownloadPreferences()), DownloadKind.Audio))

    @Test
    fun storageClosed() =
        sheet(
            "storageClosed",
            options(Answer.Media(video, DownloadPreferences())),
            isStorageClosed = true,
        )

    @Test
    fun waiting() =
        sheet(
            "waiting",
            options(Answer.Media(video, DownloadPreferences())),
            obstacle = TaskState.Reason.MobileData,
        )

    @Test
    fun hotspot() =
        sheet(
            "hotspot",
            options(Answer.Media(video, DownloadPreferences())),
            obstacle = TaskState.Reason.MeteredWifi,
        )

    @Test
    fun wifiLogin() =
        sheet("wifiLogin", failed(ErrorCategory.Network), obstacle = TaskState.Reason.WifiLogin)

    @Test
    fun fullPhone() =
        sheet(
            "fullPhone",
            options(Answer.Media(video, DownloadPreferences())),
            shortage = Shortage(needed = 3_400_000_000, free = 1_200_000_000),
        )

    @Test
    fun several() =
        sheet(
            "several",
            SheetState(
                Step.Options,
                listOf(
                    link,
                    "https://example.org/a/very/long/address/that/does/not/fit",
                    "https://example.net/3",
                ),
            ),
        )

    @Test
    fun playlist() =
        sheet(
            "playlist",
            options(
                Answer.Playlist(
                    PlaylistResult(
                        title = "Dutch for sailors",
                        uploader = "Coast and Tide",
                        entries =
                            List(12) {
                                PlaylistEntry(
                                    title = "$it",
                                    type = "url",
                                    url = "https://example.com/$it",
                                )
                            },
                    ),
                ),
            ),
        )

    @Test
    fun chosenVideos() =
        sheet(
            "chosenVideos",
            options(
                Answer.Playlist(
                    PlaylistResult(
                        title = "Three otters",
                        uploader = "Coast and Tide",
                        entries =
                            List(3) {
                                PlaylistEntry(title = "$it", url = "https://example.com/$it.mp4")
                            },
                    ),
                    chosen = setOf(1, 3),
                ),
            ),
        )

    private fun failed(category: ErrorCategory) = options(Answer.Failed(Samples.error(category)))

    @Test fun failure() = sheet("failure", failed(ErrorCategory.LoginRequired))

    @Test fun unavailable() = sheet("unavailable", failed(ErrorCategory.Unavailable))

    @Test
    fun offline() =
        sheet("offline", failed(ErrorCategory.Network), obstacle = TaskState.Reason.Offline)

    @Test fun drm() = sheet("drm", failed(ErrorCategory.Drm))

    /** Even a second try was no use. */
    @Test
    fun stillDoesNotStart() =
        sheet("stillDoesNotStart", failed(ErrorCategory.PythonStillDoesNotStart))

    /** Selkie does not know it, but the website has given a reason. */
    @Test
    fun unknown() {
        val error =
            TaskError(
                message = "ERROR: [TikTok] 7: Your IP address is blocked from accessing this post",
                step = TaskError.Step.LookUp,
            )
        sheet("unknown", options(Answer.Failed(error)))
    }

    @Test fun message() = sheet("message", failed(ErrorCategory.LoginRequired), press = "Details")

    @Test
    fun updating() {
        val error = Samples.error(ErrorCategory.ExtractorBroken)
        sheet("updating", options(Answer.Updating(error, isWaiting = true)))
    }

    /** @param types of the parts, every picture has a shape of its own */
    private fun post(vararg types: MediaType, isCut: Boolean = false) =
        Post(
            website = "Instagram",
            id = "C1",
            title = "The garden in October",
            author = "Mira Garten",
            url = link,
            parts =
                types.mapIndexed { index, type ->
                    val shape = listOf("tall", "wide", "cover")[index % 3]
                    PostPart(
                        type = type,
                        page = link,
                        number = index + 1,
                        position = types.take(index + 1).count { it == type },
                        siblings = types.count { it == type },
                        previewUrl = "https://example.com/$shape$index",
                        width = if (shape == "wide") 1920 else 1080,
                        height = if (shape == "tall") 1350 else 1080,
                        duration = if (type == MediaType.Image) null else 42,
                    )
                },
            isCut = isCut,
        )

    private fun images(count: Int) = post(*Array(count) { MediaType.Image })

    private fun allOf(post: Post) = options(Answer.Images.of(post, DownloadKind.Video))

    @Test fun images() = sheet("images", allOf(images(8)))

    @Test
    fun imagesChosen() {
        val post = images(12)
        val chosen = post.parts.filter { it.number in setOf(1, 2, 5) }.toSet()
        sheet("imagesChosen", options(Answer.Images(post, chosen)))
    }

    @Test fun noImages() = sheet("noImages", options(Answer.Images(images(5), emptySet())))

    @Test
    fun mixed() =
        sheet(
            "mixed",
            allOf(post(MediaType.Image, MediaType.Video, MediaType.Image, MediaType.Audio)),
        )

    @Test fun imagesMore() = sheet("imagesMore", allOf(images(3)), isOpen = true)

    @Test fun imagesClosed() = sheet("imagesClosed", allOf(images(8)), isStorageClosed = true)

    @Test
    fun imagesWaiting() =
        sheet("imagesWaiting", allOf(images(8)), obstacle = TaskState.Reason.MobileData)

    @Test fun oneImage() = sheet("oneImage", allOf(images(1)))

    @Test
    fun manyImages() {
        sheet("manyImages", allOf(post(*Array(300) { MediaType.Image }, isCut = true)))
        compose
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Selkie only shows", substring = true))
        photograph("sheet/manyImagesEnd")
    }

    @Test
    fun withImages() =
        sheet(
            "withImages",
            options(Answer.Media(video, DownloadPreferences()))
                .copy(withImages = post(MediaType.Video, MediaType.Image, MediaType.Image)),
        )

    @Test
    fun videoAndImages() {
        val answer = Answer.Media(video, DownloadPreferences())
        sheet("videoAndImages", options(Answer.Images.of(images(4), answer)))
    }

    private val withoutComponent =
        TaskError(
            category = ErrorCategory.ComponentMissing,
            message = "gallery-dl is not installed",
            step = TaskError.Step.LookUp,
            tool = Tool.GalleryDl,
        )

    @Test
    fun onlyMusic() =
        sheet(
            "onlyMusic",
            options(
                Answer.Media(
                    song,
                    DownloadPreferences(),
                    withoutImages = Answer.Failed(withoutComponent),
                ),
                DownloadKind.Audio,
            ),
        )

    @Test fun component() = sheet("component", options(Answer.Failed(withoutComponent)))

    @Test
    fun installing() =
        sheet("installing", options(Answer.Updating(withoutComponent, isWaiting = false)))

    @Test
    fun notInstalled() {
        val error =
            withoutComponent.copy(
                category = ErrorCategory.Network,
                step = TaskError.Step.Install,
            )
        sheet("notInstalled", options(Answer.Failed(error)))
    }

    /** With what the last download of all this has left. */
    private fun SheetState.withCopy(vararg types: MediaType): SheetState {
        val copy = SavedCopy(types.map { HistoryFile("file", it) })
        return copy(copies = wanted.associateWith { listOf(copy) })
    }

    @Test
    fun saved() =
        sheet(
            "saved",
            options(Answer.Media(video, DownloadPreferences())).withCopy(MediaType.Video),
        )

    @Test
    fun savedSong() =
        sheet(
            "savedSong",
            options(Answer.Media(song, DownloadPreferences()), DownloadKind.Audio)
                .withCopy(MediaType.Audio),
        )

    @Test fun savedLink() = sheet("savedLink", options(Answer.Loading).withCopy(MediaType.Video))

    @Test
    fun savedLinks() {
        val links = listOf("https://example.net/3", link, "https://example.org/a/very/long/address")
        val state = SheetState(Step.Options, links)
        val copy = SavedCopy(listOf(HistoryFile("file", MediaType.Video)))
        sheet(
            "savedLinks",
            state.copy(
                copies = mapOf(Wanted(link) to listOf(copy)),
                underWay = mapOf(links.first() to setOf(MediaType.Video)),
            ),
        )
    }

    @Test
    fun underWay() {
        val state = options(Answer.Media(video, DownloadPreferences()))
        sheet("underWay", state.copy(underWay = mapOf(link to setOf(MediaType.Video))))
    }

    @Test
    fun savedImages() =
        sheet("savedImages", allOf(images(8)).withCopy(*Array(8) { MediaType.Image }))

    @Test fun savedImage() = sheet("savedImage", allOf(images(1)).withCopy(MediaType.Image))

    /** Android does not let Selkie open what an earlier installation has saved. */
    @Test
    fun savedClosed() {
        val messages = SnackbarHostState()
        val state = options(Answer.Media(video, DownloadPreferences())).withCopy(MediaType.Video)
        sheet("savedClosed", state) {
            SheetMessage(messages)
            val text = stringResource(R.string.file_of_earlier_installation)
            val action = stringResource(R.string.allow_access)
            LaunchedEffect(messages) { messages.showSnackbar(text, action) }
        }
    }

    @Test
    fun command() {
        settings[Behavior.Commands] = true
        sheet("command", options(Answer.None, DownloadKind.Command))
    }

    @Test
    fun videoFormat() =
        sheet("videoFormat", options(Answer.Media(video, DownloadPreferences())), press = "Format")

    @Test
    fun audioFormat() =
        sheet(
            "audioFormat",
            options(Answer.Media(song, DownloadPreferences()), DownloadKind.Audio),
            press = "Format",
        )
}
