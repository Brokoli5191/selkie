# Decisions

One line per decision, with its reason. What was decided later stands next to the lines about the same thing.

## Coming from Seal

- Upstream's workflows, fastlane store texts, translated READMEs, `.idea` folder and code of conduct (its contact is Seal's author) are gone. Selkie writes its own where it needs them.
- The `fdroid` flavor is gone, because Selkie is only published on GitHub. `githubPreview` stays as `preview`, so a preview can be installed next to the release.
- Room keeps schema version 5 as its starting point and drops versions 1 to 4, because no Selkie installation can have them. Every change from here on gets a migration.
- The app version lives in `gradle.properties` as `selkie.version`. The release workflow overrides it, and `buildSrc` derives the version code from it.
- The updater reads the version from the release's tag and takes only a file whose name ends in the exact ABI, otherwise the universal one. Unknown version suffixes are ignored instead of guessed.
- The updater compares the APK with the SHA-256 that GitHub reports for it and deletes it when they differ. The file lies in the cache of the app, because up to Android 10 other apps can write to the storage that all of them share.
- Whoever runs a release candidate gets the pre-release channel by default, otherwise a tester would never hear about the next candidate.
- The link to help translate is gone together with Weblate. Selkie has no translation platform yet.

## yt-dlp and the queue

- `targetSdk` is 37. The behavior changes that matter here (edge-to-edge, foreground service types, the permission for the local network, resizable windows) are covered or do not apply.
- The Gradle heap is 3 GB, so that a build and its tests fit on a computer with 16 GB.
- The old `Downloader` object and `DownloaderV2` are both gone. One new `Downloader` holds the queue, and videos, playlists, shared links and custom commands all go through it.
- Selkie starts yt-dlp itself instead of through `YoutubeDL.execute()`. The library reads the output character by character without telling the two streams apart, and it kills only its own child, so ffmpeg and aria2c would go on after a cancel. The command line and the environment are the same as in the library.
- A yt-dlp release is bundled at build time with a fixed version and SHA-256 and replaces the one inside the library. The version from the library is from November 2025, and it cannot solve YouTube's current JavaScript challenges.
- `--ignore-config` is always passed, because yt-dlp also looks for a configuration in the download folder, where other apps can write.
- Every task has a folder of its own for unfinished files. Files move to the folders of the user when all of them are complete, so a gallery never shows half a video, and a stopped download finds its parts again. Commands write straight into their folder, because only yt-dlp knows what one of them does.
- yt-dlp never deletes a file that was in the folder before (`start_yt_dlp.py`). With `-x` it would take the sound out of a saved video and then delete the video, as if it had only downloaded that for the sound. It cannot tell a saved video from one that a stopped command has left behind, so that one stays as well.
- Finished files that would overwrite others get a number, together with their subtitles.
- yt-dlp gets a private copy of `cookies.txt` for each process, because it writes to that file when it ends. The original lies in `noBackupFilesDir`.
- A playlist entry is downloaded through its own link if it has one, otherwise through the playlist and its position.
- The feed of a podcast has the titles, and its links lead to bare files. Selkie takes the title from the playlist if yt-dlp would do so as well (`url_transparent`).
- A shared link that turns out to be a playlist downloads nothing and says so, instead of fetching a whole channel by accident.
- There are three notification channels, for running, finished and failed downloads. Only a failure makes a sound, and only as long as no other failure is there, because a playlist can fail thirty times in a row. The sound comes from a heading above all failures. If the next ones were only silent, older versions of Android would not put them together.
- Tasks that ran when the app was closed come back as "interrupted" with a button to go on. They do not start by themselves, because the app may have been closed on purpose.
- Whether the phone decodes AV1 is asked when it matters and no longer stored as a setting.
- `accompanist-permissions` stayed until the redesign. Since then, Android's own calls do the same in a few lines.

## Downloads that arrive complete

- The processor is kept awake while a task runs or waits for its turn, but not while the queue only waits for a network. The foreground service stays in both cases, otherwise Android could close the app before the network is back.
- While somebody looks at Selkie, the service starts without the promise to be in the foreground within seconds. Android 8 gives it five of them and ends the app if a slow phone needs longer. In the background, Android only allows the start with the promise.
- An update of yt-dlp holds back new tasks for ten minutes at most. A recording can run for hours, and the rest of the queue does not have to wait for it. The files are then swapped at the next moment in which no yt-dlp process runs.
- The automatic update of yt-dlp only begins while nothing is running. Whoever presses "Update now" can do it at any time.
- Selkie looks for updates whenever somebody comes back to it, and for those of yt-dlp and gallery-dl also after the last download. Its window can stay in the background for days, and whoever only shares links never opens it. An automatic update that has failed is tried again a day later.
- yt-dlp comes from its nightly channel unless somebody chooses the other one, as in Seal. yt-dlp recommends that to everybody who uses it regularly, because what repairs a website is there first. A stable release can be a month old.
- A nightly build never replaces a newer release, because there are days without one. Going back from nightly to stable installs the release, even if it is older.
- `--cache-dir` leads to the cache of the app. On a computer it made no difference that could be measured, so nothing in the app promises more speed.
- What Python makes of yt-dlp is kept in Android's folder for compiled code (`start_yt_dlp.py`), and not in the cache: clearing that is what helps when a website does not work, and it shall not make yt-dlp slower. yt-dlp is an archive, and Python keeps nothing for what is in one. So it compiled everything that yt-dlp needs at every start, and each module twice, the first time only to find out in which file it is. On a computer, yt-dlp now starts in a third of the time. Each file has a checksum, because Python crashes on compiled code that is damaged. A new yt-dlp is compiled as soon as it is there, so that no download has to wait for it, and Android empties the folder with every update of the app.
- `lang` in front of the sorter is not enough for videos: on YouTube, a small file with picture and original sound would win over the large picture, which has no language. So Selkie also asks for `bv+ba[language_preference>0]` first and falls back to yt-dlp's own `bv*+ba/b`.
- Without a limit for the resolution, Selkie still sorts by it (`res`) before the codec. Otherwise a phone that decodes AV1 would take a small AV1 version of a video that has a large one only in another codec. Seal had this flaw.
- A format that is suggested and kept is not passed on as a fixed ID, so the settings for conversion still apply. Formats picked by hand are taken as they are.
- If a website does not answer although the phone is online, that is an error. If the phone has lost its connection, or loses it within a second, the task waits and goes on by itself.
- After a restart, tasks that waited for a network, for space or for a website go on. Tasks that ran or were queued come back as interrupted.
- Many websites hand out a video in hundreds of fragments. yt-dlp leaves out those that it does not get, so a video that ends where the connection has broken would count as done. Selkie makes yt-dlp give up instead (`--abort-on-unavailable-fragments`), and the next attempt goes on from there.
- With several connections, yt-dlp often notes a wrong number of fragments that it has. After 18 of 60 interruptions on a computer, the finished video would have lacked some seconds or had them twice. So Selkie starts yt-dlp with a script that corrects the number (`res/raw/start_yt_dlp.py`). If a later yt-dlp counts in another way, a video that was stopped begins anew.
- If the website itself does not have a fragment, Selkie stops yt-dlp after three such answers, and a second attempt with new links goes on without it. yt-dlp alone would ask twenty times and wait for more than a minute. More than one fragment, or two percent of a long video, may not be missing, because otherwise links that have become too old would cut off the rest. Picture and sound are counted apart, because they often lack the same moment.
- ffmpeg downloads the clips and has no such option. Selkie reads what it says and stops it when it leaves something out (`GapWatcher`). A clip then begins anew, because ffmpeg cannot go on.
- ffmpeg gets nothing out of the middle of an HLS list whose fragments are MP4 files, so clips of videos on X and of songs on SoundCloud failed. `start_yt_dlp.py` lets yt-dlp download the fragments for such a clip, and ffmpeg only cuts the file.
- A clip has its own length in the list and in the history. Until its file is there, its size is its share of the whole video, as on the page "Choose a format".
- ffmpeg takes a connection that breaks for the end of a fragment and goes on with the next one. Only the encryption of the connection notes that something was wrong. The few websites that still send videos without one can leave a gap in a clip that way, and Selkie does not notice it.
- If nothing arrives, ffmpeg waits for a minute (`-rw_timeout`). It would wait for ever without a limit, and it does not ask again: what comes later is missing, and the clip begins anew. A live stream goes on in the meantime, so there the limit is 15 seconds.
- yt-dlp waits up to five seconds between its ten attempts. Without that they would all be over in a moment while the phone changes the network. Commands wait as well, but they decide on their own what may be missing.
- Live streams may have gaps, because what is missing does not come back.
- For the same reason, a live stream has "Stop recording" instead of "Cancel", and that saves what there is. yt-dlp would leave an unfinished file behind. Selkie ends the programs as always and lets ffmpeg make a video of that file (`Recordings`). Such a video has no tags, no subtitles and no thumbnail next to it. If ffmpeg cannot do that, for example because the phone is full, the file is saved as it is.
- If the connection breaks, a recording goes on in another file until the stream is over (`LiveRunner`), and all files are one entry. The programs do not do that on their own: ffmpeg says that all went well after it has missed the list of fragments once, or it asks forever for fragments that are not there yet. The files stay apart, because a stream can come back with another size or codec. Until then they are only put aside, because the stream goes on while ffmpeg converts them.
- A recording shows how long and how large it is instead of a percentage. The length is what ffmpeg says while it writes, and all parts of a stream count. Selkie does not look into files for it, so it begins anew after the app was closed, and streams that yt-dlp loads by itself have only a size.
- Once there is something of a live stream, Selkie waits ten minutes for one that is gone, whatever the error says, and shows that it is waiting. A router needs some minutes to start, and a website that has trouble also answers with 403 or 503. The recording is only saved right away if the website says that the stream is over. If the phone is full, the recording waits with all it has and goes on once there is room.
- Twitch shows advertisements at the beginning of a recording, and with many channels the stream after them does not fit into the same MP4. In 6 of 10 recordings, ffmpeg wrote that two pictures are shown hours later, and in 2 of 10 the sound had another sampling rate and played too fast. Selkie corrects the time of such pictures, and it encodes the sound anew if it changes on the way (`File.changesSound`). yt-dlp does neither of that when a stream is over, so Selkie then makes the video by itself, and it has no tags.
- If somebody wants only the sound, ffmpeg waits up to ten seconds for the picture that the advertisement on Twitch has and the stream does not. These seconds are lost when somebody stops the recording, so Selkie lets it wait for one second (`-max_interleave_delta`).
- ffmpeg writes a live stream over DASH into an MP4 that cannot be played without its end. Selkie makes it write an index for every fragment. YouTube and Twitch use HLS, which yt-dlp saves as MPEG-TS, and that needs no index. Only AV1 on Twitch becomes an MP4.
- yt-dlp adds the time to the title of a live stream whenever it reads what it knows about it. Selkie remembers the answer of a lookup without that time, otherwise the recording would have two of them in its name.
- yt-dlp writes subtitles before it begins with the video, and the chat of a live stream ends with the stream. So Selkie does not ask for subtitles while something is live, and it takes the chat of an old stream only if somebody has chosen it.
- If a website refuses the subtitles, the whole download fails, as in yt-dlp. Whoever wants subtitles should not have to find out later that they are missing.
- Unfinished files lie in `Download/Selkie/.tmp`, those of the preview in `.tmp-preview` and those of a debug build in `.tmp-debug`. The dot hides them from galleries and file managers. At its start, each app deletes what belongs to none of its own downloads, so they cannot share a folder.
- The notification also has "Cancel all" if more than one download is active, and at most 20 results stay visible, because Android ignores an app's notifications after the fiftieth.
- An exported `cookies.txt` stays as it is if WebView's database cannot be read, so nobody is logged out by that.
- The arguments for yt-dlp are tested with the bundled yt-dlp against a local server. These tests are skipped on computers without Python, mutagen or ffmpeg, but not on GitHub.

## CI and releases

- The workflows use the `basic` cache of `gradle/actions`. The default one is closed source and has its own terms of use.
- CI runs for pushes to `main` and for pull requests. A branch with a pull request would otherwise be checked twice.
- CI keeps one debug APK for `arm64-v8a`. All five together would have more than 500 MB for every push.
- On GitHub, the libraries come from Google's copy of Maven Central. Maven Central itself turns computers there away that have asked for too much (HTTP 429), and a release then ends before its tests have begun. What the copy does not have still comes from Maven Central. Only the workflows know the copy, so everybody else gets everything from where the build files say.
- Phones update yt-dlp and gallery-dl by themselves, so a run once a week tests the newest versions. CI keeps fixed ones, so that no change fails because of what somebody else has published.
- The release job that builds may only read the repository. A second job that runs no project code gets the write permission and publishes the files.
- The signing key reaches Gradle through environment variables, never through a file in the workspace or an argument that shows up in the log.
- A release that already has a tag is refused before anything is built. So is one whose secrets do not fit together: `scripts/check-key.sh` signs a small file with them. The APKs are only signed at the end, half an hour later.
- A preview for testing does not need the owner's key. The release workflow makes one, uses it once and throws it away. The app has a name and an application ID of its own, because nobody could install the real Selkie over one with another key. Tags of previews begin with `preview-`, so the updater does not offer them.
- `scripts/check-release.sh` checks package, version, processor and signature of every APK before anything is published. It does not know the right key, but it refuses the one for debug builds.
- Zeros in front of a number, `1.08.0` for example, are no version. Two names would have the same version code.
- A release links to its commits instead of listing them. The first one has more than six hundred, and nobody would find the files below them.

## Design system

- Every corner is round. The first design had one cut-off corner on the main action, like the dog-ear on a file icon, but on a phone it only looked like a mistake.
- All corners are tokens in `SelkieShapes`. The shapes are a class of our own, because the ones in Compose do not know what fits into them, and a spring that swings too far breaks them.
- Text has no extra space between the letters. Material Design adds some, One UI does not.
- Without dynamic color the app is water blue. Seven other colors can be chosen, among them the amber of the app icon.
- Contrast "Same as Android" reads Android's own setting on Android 14 and later. The colors of the phone contain it already, so nothing is added to them.
- More contrast never brings a color closer to what lies below it. With a gray palette, some are darker or brighter already than the tones that Material names for it.
- The colors of the phone go into the app the way Material reads them, and nothing is calculated from them. Since Android 14 these are the roles (`system_primary_light`) and not the palettes (`system_accent1_500`). If somebody chooses gray on One UI 9, the roles are gray and the palettes are blue or turquoise. Selkie 1.0.0 trusted the palettes.
- Samsung phones with Android 14 get no exception. In Samsung's forum, people say that apps stay blue there since One UI 6, but nobody has seen that in Selkie.
- With a gray palette or more contrast, Android's containers may be dark by day and light at night. That is right for a button, which takes the color for its text from the same pair. Whatever mixes them with other colors asks `hasTurnedContainers` first: a drawing gets the tones of all other palettes, and the check mark of a switch gets the main color.
- Animations "Fewer" fades things instead of moving them, and a sheet is there or gone at once. "Off" also stops animations inside of components that know nothing of the setting.
- Icons are single Material Symbols (Rounded, weight 500, Apache 2.0) instead of `material-icons-extended`, which is not maintained any more.
- `LoadingIndicator`, bottom sheets and tooltips are still experimental in Material 3 1.5.0. Each has one wrapper in `ui/component/experimental`. `MaterialShapes` is not used.
- New strings go into one file for each area, such as `strings_appearance.xml`.
- Screenshot tests draw their sample pictures themselves, so no picture in the repository belongs to somebody else.
- The slogan is "Throw me a link.", because that is what the seal on Home is waiting for. In German it is "Her mit dem Link."
- The READMEs begin with the drawing of Home, one sentence, two buttons and eight badges from shields.io. There are no badges for the programming language, for libraries or for what Selkie does not do. The building instructions are in `CONTRIBUTING.md`, because whoever wants the app does not need them.
- The tiles in the READMEs are drawn by `ReadmeScreenshots`, each one in a color that the app offers. They never show an old state of the app that way.
- The other pictures in the READMEs are made out of the drawings of the app by `scripts/draw-readme.py`. They are SVG files that move by themselves, with a day and a night for the two themes of GitHub.

## Pages

General

- There is no navigation bar at the bottom. Home is the list, history and settings are two buttons at its top, and the one floating button adds a link.
- A picture, a title and one line of facts make up every download, on Home, in the history and in playlists. What can be done with it stands behind the button at the end of the row.
- Two entry points are enough: the icon opens Home, and everything that is shared or opened as a link goes to a transparent page of its own, so the app that shared it stays in view.
- The sheet has its main action always at the same place: Paste, then Continue, then Download. If nobody could find out what is behind the link, the download would fail for the same reason. Then the button does what helps or tries again, and the card above only explains. Nothing helps against copy protection, so there "Download" stays and is off. If only the connection is missing, "Download" stays and works, because the queue waits for one, and the card offers the other try. The clipboard is only read after a tap on "Paste", on an import or on the tile.
- The sheet looks the link up again when somebody comes back from the storage settings, because the main button has led there and there is no other one for it.
- Changing the type or the format in the sheet does not ask the website again.
- The format in the sheet is the one from the settings and counts for all downloads, and the dialog says so in its title. Who wants another one only this time picks it by hand.
- Format selection, clips and several audio tracks have no switch in the settings any more, because they are always there.
- The row "Pick the format by hand" also says that it is the way to a part of the video, because nobody would look for that behind its title.
- Rows, headings, notices and buttons divide a word between two syllables if it does not fit, and only then, because Android would otherwise divide words only to fill the lines. Large letters are not the only reason: beside a picture there is no room for "Verbindungsproblem". In titles of pages and dialogs and on the main button the letters shrink until every word is whole.
- A number and its unit never stand on two lines.
- A screen reader says what a link leads to, what went wrong, what else is in a post and that the same is already there, because the sheet changes by itself and nobody would notice otherwise. It says each of these once, when everything has arrived, and stays silent about what goes away.
- Each page has a navigator of its own, which does nothing any more once the page has led somewhere else.
- A double tap counts as one tap everywhere. By the time of the second one something else can lie below the finger: the next link of a list, a download that nobody has seen yet, or the space around a dialog, where a tap closes it. One rule in front of every window takes care of that: a tap does nothing if it follows within 300 ms on the same spot, or if its window is not older than that. All other taps count at once, and so do scrolling, long presses and whatever follows a tap that has only stopped a moving list. Text that can be selected and the built-in browser get every tap. The rule only knows one finger, so it does nothing while another one rests on the screen.
- What somebody chooses in a sheet happens when the sheet is gone, a quarter of a second later. Another app would open above the sheet otherwise, and it would still be there on the way back.
- The percentage of a single download is the largest number on the screen. If several run at the same time, none of them is more important, and all have a quiet style.

Home and history

- The app says "All downloads", and "List of downloads" in a backup. For a while it also said "history", and nobody could know that this is the same. The word is only left in the code and here.
- Order on Home: running, waiting, waiting for space, stopped (four of each of these three, then "more"), then the finished ones by day. The card about a new version comes after what is running, because that is what somebody opens Selkie for.
- Home offers filters from eight downloads on, because fewer can be seen at a glance. They stay as long as one of them is chosen. Otherwise nobody could turn it off again after removing something.
- "Resume all" stands beside "Stopped" as soon as two downloads need nothing but that: canceled and interrupted ones, and those that failed and only have to try again, also because the proxy was gone or nobody knows the reason. It starts what is in view, so a filter counts.
- The time that is left is only shown if it is less than a day. "209 hours left" says nothing but that the connection is bad at the moment.
- As soon as a download is done, its size is that of its files, even if it does not go into the history. What yt-dlp says before that is often only an estimate, and then there is an "about" in front of it. A command says nothing.
- Removing an entry from the history also takes the task with the same files out of the queue.
- Selkie says that something was removed when the database has done it, because on a full phone it cannot. The question before that only counts files that are still there.
- Removing can be undone if the files were kept, but tasks do not come back into the queue.
- The search in the history ignores accents, and finds what stands in the title, uploader, website, link and name of the file. Whatever it hides is no longer selected, so nobody removes something out of sight.
- The search in a playlist is different: whatever it hides stays selected, because one can look for one thing after the other. The row above the results says how much is hidden.
- Up to 100 files can be shared at once, because Android passes only about one megabyte between two apps.
- A website that yt-dlp only calls "Generic" goes by its address.
- The facts about a download are a quiet list below everything that can be tapped. On cards they looked like the buttons above them.

Format and playlist selection

- If nobody changes the suggestion, the settings decide when the download starts. If they were changed after the lookup, the suggestion goes away and the row says what the settings say now.
- A video picked by hand brings the suggested sound with it. Without any sound it is silent, and the page says that.
- As long as the suggestion is chosen, only the suggestion has a tick, although its formats are in the lists as well. So the first tap on one of them takes them over and does not take anything away.
- A group shows its six best formats and offers the rest behind "Show all". What is chosen is always in view, and a single one is not worth a button.
- Languages of subtitles are remembered for other videos only if somebody turns that on, and only when the download starts.
- In playlists of up to 50 videos all of them are selected at first, in longer ones none, so nobody starts hundreds of downloads with one tap.

Commands and logs

- Commands are only offered in the sheet if there is a template. While they are switched off, templates are hidden but not deleted.
- Downloads by a command are not in the history, as in Seal, and the text next to the switch says so. A command can do anything, for example only list formats, and an entry needs a website, a title and files.
- An export contains templates word for word and goes through the clipboard as in Seal. A password that somebody wrote into a template is in it too, so Android is told not to show a preview.
- There is one example template, "Sound as WAV", because the app cannot do that by itself. It is offered and not created without asking.
- `~/` in a command leads to the folder for commands. Most examples for yt-dlp save there, and here it would be a folder that no other app can open. `HOME` itself stays private, because yt-dlp loads plugins from it.
- Copying a log takes at most 200,000 characters and sharing 100,000, because Android does not deliver more. The middle is left out.

Folders

- A folder is tested by creating and deleting a small hidden file, because its path does not tell what Android allows there. Android 11 and later refuses some types of files in Pictures, Movies and Music.
- A folder nobody has chosen is stored as "nothing set", so a later change of the usual place reaches everybody.
- The hidden folder wins over the SD card, and the row for the SD card is only there if the phone has one or if a folder on one is chosen, so that somebody can turn it off without the card.

Formats and subtitles

- An own order of formats has to be one that yt-dlp can read. The page starts it with one that chooses the same as the settings do now. `lang` comes after the resolution there, because it would take a small file with picture and sound together otherwise. Without an own order, a second argument prevents that.
- Translated subtitles need automatic ones and come with a warning, because YouTube may block somebody who asks for too many.
- YouTube is only asked for translated subtitles if somebody wants them. So a download that wants them does not use the answer to a lookup without them and asks once more.
- Until somebody chooses other languages, subtitles come in the language of the phone, in English and in the original one, if there are any in it. What a computer has written only comes with "Automatic subtitles".
- An own template for file names needs a limit of at most 160 bytes for the title. Android allows only 255 bytes for a name, and yt-dlp needs some of them.

Network and updates

- With a speed limit, the parts of a video are loaded one after the other, because yt-dlp applies the limit to each part.
- aria2c is left out while a SOCKS proxy is in use, because it does not know SOCKS.
- aria2c only gets files in one piece, because yt-dlp keeps the videos in fragments to itself. That is why the number of connections counts with aria2c as well.
- If somebody turns aria2c off, its unfinished files begin anew. They have gaps that only aria2c knows, and yt-dlp would go on behind them.
- aria2c gives up as soon as a connection breaks, and its own switches for more attempts let it try thousands of times within seconds. The queue starts it again when the phone has a network.
- Proxies with https:// are refused with an explanation, because the Python in the app lacks what yt-dlp needs for them.
- The proxy counts for downloads only. Pictures, sign-ins and updates do not use it, and the page says so.
- Android 17 lets an app reach other devices in the same network only with a permission, and without it every attempt looks like a broken connection. Selkie finds out before it asks yt-dlp or gallery-dl, and only wants the permission when a link or a proxy leads there. With a proxy, only the address of the proxy is looked up, so the network does not hear which website is meant.
- Entries of the download archive are removed by writing spaces over them. yt-dlp may add a line at the same moment, so the file is never replaced.
- Release notes are drawn without a library and end after 10,000 characters. Pictures and HTML are left out.

Cookies

- The built-in browser only opens encrypted pages with a valid certificate, because people type passwords there. Links to other apps open only after a tap.
- "Done" saves the login and turns cookies on. Whoever closes the browser without it keeps the website on the list, so it can be removed.
- yt-dlp writes the cookies of a video into what it says about it, and Selkie keeps that for half an hour for the download. It is deleted when somebody signs out, and not used while cookies are turned off.
- Removing one website deletes only its cookies, because Android cannot delete the other data of a single website. Removing the last one empties the browser completely.
- The browser sends no diagnostic data to Google, whatever is set in Android. Its pages are still checked with Google Safe Browsing: Android's web view does that by itself, and people type passwords there. The READMEs and the page about Selkie say so.

Welcome, crash report and About

- The welcome page is a single page and nothing on it is mandatory.
- The welcome page asks how videos should be saved. 32 reports about Seal are about videos that WhatsApp, a TV or another app turned away, and nobody looks for that in the settings beforehand. "Best quality" is chosen until somebody says otherwise. The hint about "Share" made room for it, because Home says the same right afterwards.
- The welcome page asks for the storage permission up to Android 10, because saving with a path needs it there.
- A crash report replaces names of files, links and hosts. It is never sent anywhere: somebody can copy it or open a form on GitHub that is already filled in.
- The crash page uses none of the settings, because one of them could be the reason for the crash.
- The credits name the 69 libraries inside of Python, FFmpeg and aria2 as well, behind "Show all".

Technology

- The settings are typed objects in one registry with their default next to them. It is the only place that knows the keys, so a backup can go through all of them.
- Files of a history entry got a table of their own (database version 6), because one post can have many.
- Every group of pages has its own file for strings, and names of strings are unique in the whole app.

## Errors in plain language, and what repairs itself

- An error offers one button, the one that helps. If nobody knows what does, that is another try. Everything else is a row below it. Without anything that helps there is no button. With copy protection, or if something is there already, there is no other try either, also not on the page with the log, because that ends the same way.
- The patterns that recognize an error come from the sources of yt-dlp. If it reports several errors with different causes, the result is "unknown". Only a full storage or an unusable folder counts for the whole download, and a connection problem does, because trying again gets at least a part of it.
- Some categories are not errors of a website: no access to the own network, a post without a video, a playlist, a program that does not start, and things that are on the phone or in the download archive already. Each of them would otherwise be unknown although Selkie knows better.
- "Not available" does not say whether a video is private or deleted, because websites answer both with the same words.
- Three errors have words of their own because "Cannot save the file" or an unknown error led nowhere: more than 4 GB on a card with FAT32, a name in a command that is too long for Android, and websites for which yt-dlp needs PhantomJS or WebSockets.
- Self-healing also works for looking up a link, not only for downloads. Otherwise somebody would see an error in the sheet that the download would have repaired by itself.
- Whether an update was tried is remembered for the whole app and not for each task, so ten failed downloads cause one update. All of them wait for it and then try once more. An automatic update that has failed does not count for that, because Android may only have stopped the app in the background.
- Permission to use mobile data for a single download does not count for updates. They follow the setting.
- An update waits until the running downloads are done, and the failed one says so. It would otherwise replace yt-dlp under a running process.
- If the newest yt-dlp has failed as well, the text says so and does not promise that an update helps.
- Buttons in notifications are only there for what works without opening the app: canceling, trying again, updating and using mobile data. The last one is there while everything waits, and lets everything go on that waits for Wi-Fi at that moment. If the phone is full, a button leads to Android's own page for that. A tap on the notification of an error opens Home.
- After signing in because of an error, the download that needed the login starts again by itself, together with all others that have failed for want of the same one.
- On an SD card all types share the one folder that was chosen there, because Android gives access folder by folder.

## Pictures with gallery-dl

- gallery-dl is asked without yt-dlp only for links that are certainly posts with pictures, such as `tiktok.com/@user/photo/…`. Everywhere else yt-dlp comes first.
- The one exception is Flickr, where photos and videos have the same kind of address. gallery-dl gets both. yt-dlp fails for all of them in December 2026, and its error reads like a problem with the connection.
- If both programs fail, the more telling error is shown. A login that one of them asks for says more than "not supported" from the other. "Details" has what both of them said, at most the last 20,000 characters.
- A link that nobody has looked at, one of several for example, goes to gallery-dl first if that is installed and the posts of the website can have pictures next to a video. yt-dlp would take the video and not mention the pictures.
- gallery-dl does not know every video: on X it leaves out those that a post only quotes, on Pinterest those from another website, on VK all of them. If it mentions none, yt-dlp is asked as well, and then one task has both: the video comes from yt-dlp and the pictures from gallery-dl. Only on Instagram and Weibo is that not necessary.
- If yt-dlp cannot look up such a post, Selkie takes the pictures alone, also after an unclear error. Many posts have no video, and without this a broken yt-dlp would keep the pictures from everybody. Whoever has seen a video in the sheet gets the error instead, or it would be missing without a word.
- On X and Bluesky, yt-dlp may not leave a post that has pictures and that nobody has looked at. If such a post has no video, yt-dlp goes on to whatever the text links to, for example a song on Spotify, a whole channel or a live stream without an end. The Spaces and broadcasts of X count as such pages too, and so does a post of somebody else, which yt-dlp notices by its number. Whoever has seen the linked video in the sheet gets it.
- An error about a page that a post links to says nothing about the post, so gallery-dl is still asked for its pictures. The name of the extractor at the beginning of the message tells the two apart, and on X the number of the post behind it, because a post can link to another one. Once yt-dlp has found a video, gallery-dl does not take over any more: it would throw away what there is of it.
- For a link to a mirror of X, such as `fxtwitter.com`, both programs get the address on X. yt-dlp knows the mirrors only as pages that lead somewhere else, so nothing that holds for a post on X would hold for them, and gallery-dl knows only some of their addresses.
- yt-dlp did not find a video in any of 48 posts on VK in December 2026, although three of them had one. Selkie takes the pictures alone there, as after any other error, and has no special case that would need care later.
- A video with pictures next to it is only "already there" if it comes from the same page. Many posts can show the same video, and each has pictures of its own. The entry in the history leads to the post for the same reason, and not to the video that it shows.
- The video comes before the pictures next to it, because "Open" takes the first file. Posts that gallery-dl downloads alone stay in their own order.
- The only picture of a pin is left out if there is a video as well, because it is the still of it.
- A video is saved even if the pictures next to it cannot be downloaded. The list and the history say how many are missing.
- The archive is only about videos. If nobody has seen that a post has one, its pictures are downloaded although the video is in there, because many posts can show the same video.
- Whoever taps "Download" while Selkie is still looking for pictures next to the video gets them too, the task goes on looking. A format chosen by hand is only about the video, and a choice of some videos only about those.
- The page with the videos of a post offers its images as well, and below the videos. They can be found while somebody is choosing, and above the videos they would move the rows away from the finger.
- If there are more than 50 videos next to the images of a post, none of them is chosen at first. The text of a post can link to a whole channel, and nobody should get that by asking for the images.
- Sound without a picture means only on TikTok that yt-dlp has missed the pictures. Elsewhere it is simply sound.
- The reason for an error of gallery-dl comes from its log. Its exit code adds up everything that went wrong, and one number stands for many reasons, so it only counts if the log says nothing.
- Cloudflare's bot check stays "unknown", because signing in may not help against it. The same goes for a post with a password of its own.
- While a link is looked up, an error about formats or folders is "unknown", because nobody has chosen any yet.
- What is in a post comes from `--resolve-json` instead of `--dump-json`. For a short link, the latter only returns the address of the next page.
- Nobody is asked to install gallery-dl because of an unclear error, only if a post certainly or very likely has pictures.
- Installing starts from the text that says what is downloaded and how large it is, never by itself. Updates of what is installed follow the same settings as those of yt-dlp.
- An update of gallery-dl waits for nobody, because every version has a folder of its own. A running download keeps the old one until it ends.
- Selkie also installs PySocks (BSD), because gallery-dl needs it for a SOCKS proxy.
- gallery-dl is removed without a question, because installing it again takes one tap.
- Everything in a post is chosen at first. Whoever used "Audio" the last time gets only the music.
- A post with more than 300 files shows the first 300 and says so. Without a limit, a link to a whole profile would load for minutes.
- The names of files follow the same settings as videos, with a number behind them if a post has several files. Folders for playlists and yt-dlp's download archive do not count for posts.
- A post is saved even if some of its files could not be downloaded. The list and the details say how many are missing. If the website only asked for fewer requests, the post waits for the rest.
- The parts of a post have a number that belongs to its page. Before downloading, Selkie does not ask again, so a post that was changed in between can give other files.
- Lists show an image itself and not the preview of the website, because the addresses of previews stop working after some hours. Videos and songs have the preview until then, and after that the cover in the file or a frame of the video.
- If a post has a video as well as pictures, the sheet offers the video first, and a row below it adds the pictures. Then everything stands side by side and can be chosen, also a video that only yt-dlp knows.
- gallery-dl leaves videos in fragments to yt-dlp, for example those on Pinterest, and yt-dlp then skips every fragment that the website refuses once. Selkie forbids that. If such a video fails, it begins anew in a new process, at most three times: when yt-dlp goes on inside of gallery-dl, it can count wrong and leave out a fragment, and `start_yt_dlp.py` cannot repair that there, because gallery-dl has another license.
- A picture that arrives in place of a video does not count, the video is missing. If a video on Pinterest fails, gallery-dl takes the picture before it a second time and reports that as a success.
- The tests run a pinned gallery-dl, whose packages are checked by their SHA-256.

## Backup and restore

- A backup is one file in a format of its own (`.selkie`): a short header, JSON in gzip and a checksum. `BackupFile` describes every byte, so other programs can read it.
- With a password, the file is encrypted with AES-256-GCM. The key comes from PBKDF2-HMAC-SHA256 with 600,000 iterations, which is what OWASP recommends. Android 7 only has this function with SHA-1, so Selkie has a loop of its own there, checked with the examples of RFC 7914.
- The checksum is there because AES-GCM alone cannot tell a damaged file from a wrong password.
- Logins are left out until somebody chooses them, and then a password with at least 8 characters is mandatory. It has to be typed twice, because nobody gets the backup back without it.
- The login for a proxy only gets into a backup with a password. The page says so, and restoring asks for the login again.
- Passwords are kept nowhere. If Android ends Selkie while the file picker is open, a backup without one is saved all the same. For one with a password, Selkie says what has happened and asks for it again.
- A backup is not read again after saving, because a cloud may not have it yet.
- Restoring adds unless somebody chooses otherwise: commands, saved links and the history come on top, settings and logins stay as they are. "Replace" takes over everything that is in the backup, and leaves alone what it knows nothing about, such as the download archive if it is an export of Seal. On a new phone there is no question.
- If restoring fails, Selkie puts back everything that was there before. There is no protection against Android ending Selkie in exactly this moment.
- Folders that do not work on this phone are named before anything is restored. If nobody chooses others, the usual folders take their place. A folder that is only missing is no problem, because Selkie creates it.
- Logins that are restored without the settings turn on the use of cookies, because otherwise nobody would notice that they are there.
- A login counts as expired only if no valid cookie of the website is left. Selkie then names the website and leads to its login page.
- Android does not let Selkie open files that an earlier installation has saved. A tap on one of them says so and offers to allow access to all files.
- Android's own backup gets a list of what it may take: history, commands, download archive and settings. Cookies and the data of the web view are not on it. A proxy can have a password, and there can be others in the commands. So Android 9 to 11 take along only the archive unless the backup is encrypted, and older versions never take anything else.
- After Android has restored its own backup, Selkie forgets what was only true for the old phone, such as the last search for updates and the permissions that it has asked for.
- A history that Seal has saved to a file can be restored on the same page as Selkie's own backups. Commands and shortcuts come in on the page for commands, because Seal only copies them to the clipboard.
- The download archive takes entries from the clipboard as well. In Seal it was a text that people could copy and edit. Lines that yt-dlp would never write are left out.

## The tile, several links, and what is there already

- The tile opens the activity of the sheet, which reads the clipboard once it has the focus. Android shows everybody else an empty clipboard. The activity keeps the links, so that turning the phone does not read them twice.
- It is not an "active tile", because those stay grey after a restart on Android 7 to 11 until somebody opens Selkie.
- A tap on the tile first closes a sheet that is open for other links.
- After three refusals Android says no to adding the tile without asking anybody. Selkie's answer therefore also says where to find the tile.
- Several links without a space between them are separated at commas, emoji, arrows and invisible signs. A `+` does not separate, because it can be part of an address.
- Links are normalized only when they are compared and never saved that way, so the rules can change at any time. Links with parameters that Selkie does not know stay different: a missing hint does no harm, a wrong one does.
- An ID counts together with its website. IDs from "Generic" and from embedded players do not count, because they are only the names of files.
- A post is there only if all its files of the chosen types are. Live streams, cut parts and the page with all stories of somebody on Instagram never count, because the next one has something else in it. The history remembers for that what was live (database version 7).
- The main action itself becomes "Download again", because a second button would push everything else around.
- "Download again" skips yt-dlp's download archive, also for the other type. The archive cannot tell a video from its music.
- In lists and playlists everything stays chosen, and a second line marks what is there already. "Select only new ones" leaves it out of a playlist.
- "Start right away" opens the sheet if one of the links is there already. Nobody would see the hint otherwise.

## Lists, names and languages

- Pictures have round corners. Crisp ones looked like a mistake between everything else that is round.
- What fills a card follows its corners: the inner radius is the outer one less the space between the two (`SelkieShape.within`). Otherwise the space gets wider in the bend. This is why a large picture and the buttons in a card lie 8 dp from its edges and not 20 dp like the text.
- Buttons and chips that do not fill a card stay pills and line up with the text.
- A direct link to a picture has the name of its file, and the name of the website is its address. "Directlink", as gallery-dl calls it, says nothing to anybody.
- The ID of a post is empty if the website has none. Two posts can have a file with the same name, so that does not tell them apart.
- A list begins below the bar and ends at the keyboard, and what has the focus stays clear of the main action. Otherwise somebody who uses a keyboard, a remote or TalkBack cannot see where they are, and a text field disappears behind the keyboard that it has opened.
- Selkie itself repeats a lookup if the connection breaks, up to three times within a minute, because yt-dlp's `--retries` only counts for the files. An answer such as "too many requests" is not asked for again.
- Names of files take 160 bytes of the title and 40 of the ID. yt-dlp adds up to 50 bytes to the names of unfinished files, for example for the sound of a video from X.
- If only the answer of the website shows that the same video is on the phone already, the task stops and offers "Download anyway". That happens with two short links to one video.
- Commands follow the speed limit and the number of parts too, unless they say something else. Incognito counts for them as of the moment in which they were queued.
- Tasks that wait for an update do not count for the three downloads that run at the same time. A recording could keep the update waiting for hours, and with it the rest of the queue.
- An update that somebody has asked for is remembered while the task waits for a network. One that Selkie began by itself is not, because it may not be allowed any more later on.
- On an SD card or another volume, a file has a hidden name until all of it is there. If the app behind the folder cannot rename files, it gets its own name at once.
- An entry stays in the lists if Android does not let Selkie delete its file. Nothing else leads there, and somebody could believe that the file is gone.
- If neither a link nor its website says what a file is, yt-dlp takes it for a video and fails after the download. Selkie then looks at the first bytes and saves whatever is a picture, sound or a video. Everything else stays an error.
- Seal's translations stay where a text says the same as before. The redesign has written about nine of ten texts anew, so not much is left of the other languages. A few old translations were left out because they say something else, such as "download the archive" instead of "download archive".
- The credits for Read You, dvd, unDraw and material-motion-compose went together with Seal's screens. Nothing of them is left in the app.
- A text says what a title, a button or a switch leave open, and nothing else. If they leave nothing open, there is no text.
- The German texts are written for their place in the app and not translated from the English ones, so they can say something in another way.
- The warning about logins in commands only appears if there is one in them, for example `--password` or a header with cookies.
- A new version of Selkie lies on a card with two buttons side by side, "Skip" on the left and "Download" on the right. A version that somebody has skipped comes back only when they look for updates themselves.
- Progress bars have no dot at the end, and sliders have none at all. Material draws one there to mark the end, but the track does that already, and the dot looked like a mistake. A slider for numbers would even have one for each of them.
- An error has a sentence only if its title and its button leave something open. "Format not available" with "Choose another format" does not.
- If Selkie does not know an error, it quotes the last sentence of yt-dlp or gallery-dl. That is in English, but often it is the reason that the website has given. Messages keep the marks of the programs for it, such as `ERROR:`, because without them nobody can tell a reason from a warning.
- The sheet says beforehand that its downloads wait for Wi-Fi. It closes after a tap on "Download", and then nothing would happen. "Use mobile data" counts for these downloads only and does not change the setting, and so does "Use it anyway" in a metered Wi-Fi.
- A language gets into the app when half of its texts are there, counted from the files when the app is built. Android would even prefer one with a few texts to another one that the user speaks and that is complete. For now this leaves English and German, and the files of the others stay in the repository. If something is missing in a language, the page where it is chosen says how much there is.
- Debug builds have the two languages that Android invents for tests, `en-XA` and `ar-XB`. They show texts that cannot be translated and pages that do not turn around before there is a translation.
- Text begins at the edge where the language of the app begins, also an English title in an Arabic app. Logs and commands always begin at the left.
- The parts of a list are set apart by invisible signs in languages that are read from right to left (`joined()`). Without them, the commas between English names would end up in the wrong place.
- Each link that is shared gets a sheet of its own, also while the last one is still sliding out. The new link used to disappear together with the old sheet. If the window is already closing, it starts a new one for the link. A sheet that is still open behind the other app makes way for the new link.
- Notifications and the tile look up the language of Selkie themselves (`inChosenLanguage`). Without an open window, Android gives the app the language of the phone again.
- If the phone has no connection, the sheet says so and does not blame the website.
- A screen reader says what is new on a page 150 ms after it has arrived. Compose reports movements up to 100 ms late, and two places that spoke at the same time were read twice.

## Things that move

- The icon that Android colors with the wallpaper is a drawing of its own, made of lines. A launcher draws it in one color, dark on light or light on dark, and the filled head of the usual icon turned into a negative in one of the two.
- Pages have a host of our own, the `PagePile`. The one of the navigation library lets an animation run on at a fixed pace as soon as the finger lets go. Here a page keeps the speed of the finger and slows down from there. The library still knows which pages there are, and it keeps their view models and what they remember.
- A page always leaves to the side that it came from, also if the finger starts at the other edge. Material lets it shrink towards the finger, and then nobody can see where it goes.
- Nothing slides past its place and back again, be it a page, a sheet or a row. On something that large, such a swing looks like a mistake. What comes or goes is quick at first and settles gently (`Curves`), a page within a quarter of a second. What moves aside also begins gently (`Motion.rearranging`), and what follows the time moves evenly. Only what stays in its place swings once (`Motion.jumping`): what a finger has touched, an icon that comes instead of another one, the title when a list arrives at its top, the mark for something that has gone well, and the seal when it comes up.
- Only the page at the top hears that somebody wants to go back. A page that is leaving can still be seen, but nobody can use it any more. A sheet or a dialog above the page has a window of its own and has to hear it there. So a page changes what its window gives it, and hands nothing down that a window above it would take over as well.
- The title of a screen is one text that the list pulls into the bar, past the arrow, and it becomes smaller on the way. The large app bars of Material 3 have two titles and cut the large one off at the edge of the bar. They also have a fixed height, which is not enough at 200 % font size.
- A title does not stop halfway. When the finger lets go there, the list goes on to the closer end. A list that is only a little too long for the window gets some free space after its last row for that.
- When somebody changes the look, each color turns into the new one where it is, and the page is composed again for every frame. A picture of the old page that fades away above the new one costs less, but whatever moves in the meantime is seen twice: a button that was getting smaller had a rim in its old color.
- Between light and dark, letters turn over quickly in the middle and do not fade as evenly as everything else. Halfway they would have the same gray as their card. From blue to green, for example, they fade like the rest.
- Rows draw their own container (`BasicRow`). Those of Material fade into new colors by themselves and set out anew for every step of the theme, so they were still bright when all around them was dark. They also know only three heights, and a row stayed too high when its text had changed.
- What Selkie moves by itself takes its curves from `curves` in `Motion.kt` and not from `MaterialTheme.motionScheme`. While the colors change, that one lets nothing fade, so that Material does not set out anew for every step. Whatever else fades at that moment would jump, for example the tile for the dark theme that somebody has just tapped.
- When a row grows, the ones below take each small step together with it (`GoingAlong`). In a list of Compose, they would set out anew for every frame and lag behind.
- The seal swims as fast as the download is (`Glide`). yt-dlp says something new about once a second, and the seal used to jump each time.
- Numbers that go on all the time have to be readable. The percentage changes about once a second (`paced`), speed and time left at the same moment and after three seconds at the soonest (`SteadyNumbers`). The speed has two digits and stays as it is until it is off by a tenth. The time left goes in steps of five seconds and only gets more if there is no way around it. All of this used to change up to fifteen times a second, and because digits roll, nobody could read any of it.
- Selkie measures by itself how fast something arrives (`SpeedMeter`): over five seconds for the speed, and over twenty for the time left, because a short moment without a signal does not double it. yt-dlp begins anew with each part that a website hands out, and YouTube hands out 10 MB at a time: every 0.7 seconds, the speed climbed from 0 to 16 MB/s and the time left fell from two hours to eight seconds. Even the average of what it says is a seventh too low.
- After five seconds in which nothing has arrived, the speed is 0 and the time left goes away. yt-dlp says nothing at all then, and it takes minutes until it gives up. Until now, "12 MB/s, 5 sec left" stayed all that time.
- The digits of a number roll like on a meter, and nobody sees them above or below their line. Otherwise they pass over whatever is there, for example the progress of the download.
- If somebody asks for updates, looking takes at least 0.9 seconds (`LookingTime`), or its text would only flicker. The headline with the last result stays in the meantime. The answer of GitHub counts for a minute, because it takes no more than 60 questions an hour from one address.
- If somebody turns test versions on or off while Selkie looks for a new version, it looks a second time. Otherwise the switch would do nothing until the next check.
- Android learns which theme somebody has chosen (`StartingWindow`), because it shows a window in Selkie's name before Selkie runs. Without that, an app in the dark theme began with a white flash on a phone in the light one. The open window takes the new colors itself and is not started again for it.
- Things move when a finger has touched them or when something has happened. Only pictures and progress go on by themselves, because whatever moves draws the eye away from the text.
- Icons move part by part: the land goes round on the globe while its edge stays, the hands turn on a clock that stands still, and the arrow of "Download" falls into its tray. An icon that spins as a whole says nothing about what it stands for. Selkie takes the parts from the files of the icons, so there is one drawing of each and not two.
- What has been copied shows itself where the finger was: the icon is a check mark for a moment. The message about it comes up at the other end of the screen.
- The seal of the app swims at the end of the wave, but only on the large card of a download. More than one of them at a time would be a swarm that nobody can read.
- A download is only "Almost done" when all of its files are there. Nobody knows how many files a command of one's own will bring, so it is never said there.
- The profile for the compiler of Android (`baseline-prof.txt`) is written by hand and names all of Selkie's own code. That is little compared with the libraries, which bring their own, and a recorded one would be out of date after a few changes.
- What arrives while a sheet slides in is there at once, for example the notice that downloads wait for Wi-Fi. Material sets out anew for each new height, so the sheet stood still at the bottom for as long as something on it unfolded.
- The field to search in grows out of the magnifier and goes back into it. The title comes back only when the list has made room for it, or both would lie on top of each other.

## Pictures of the app, lists and buttons

- Seal's page about the look was the measure: it shows what it changes. Selkie does that where there is something to show, and all other pages stay calm.
- Five places have a picture, and those are the ones that would be empty or that show something. There was one on every page for a while, and it only pushed down what somebody was looking for.
- Whoever waves, claps or flaps in a picture rests in between, and everything sets out slowly. It looked like clockwork as long as all parts swung without an end. A tap on the picture wakes everybody up. The gull on Home glides, because it seemed to hop with every beat of its wings.
- Pictures move 60 times a second, also on screens that show 120: with 30, the wings of a gull jerk, and more only needs power. They leave out frames of the screen for that. A pause of some milliseconds missed a frame now and then, and the picture jerked.
- Pictures are SVG files whose shapes have roles such as `water` or `fur`, and the theme gives each role its color. So it is day in the light theme and night in the dark one, with every wallpaper. A picture in fixed colors would look like a sticker.
- The rows of a group have round corners of their own and 4 dp between them. Material gives neighbors small corners and only the chosen row round ones, and then sharp corners stood right next to it.
- A list that goes on behind the bar or a button ends in a curve there (`RoundEnds.kt`). It was the third place where cards had sharp corners, after the rows of a group and the light under a finger. The curve is only as deep as what is hidden, because the first card can still stand right at the edge.
- A main button carries its icon on a coin and is as wide as the card or the window where it is the only way to go on. Two of them share the width, and the one that most people want has more of it.
- Dialogs end with two buttons across their whole width. The small words of Material are hard to hit, and they say too quietly which of them deletes something.
- The page for backups has "Save backup" and "Restore" below its list, where they stay. Restoring used to be a row at the end of a long list, but somebody with a new phone comes for nothing else.
- The switch for updates says "Check automatically". That it is once a day at most helps nobody to decide.
- What was called "Cookies" is now called "Logins", because this is what somebody looks for who cannot see a video. The cookie is still the icon, for those who know the word.

## Clips, subtitles, sound and difficult websites

- If aria2c fails and the connection is not the reason, yt-dlp downloads the file itself, and the log says so. aria2c is there to be faster and not to decide whether there is a video, and yt-dlp also says why a website refuses something.
- aria2c gets no option for finding the addresses of servers. Its builds for Android ask the system by default, and only `--async-dns=true` would make it look for DNS servers in a file that no phone has. The program from the app was tried with both.
- A clip that somebody has made on YouTube gets no chapters, and the sheet does not offer to split it by them. yt-dlp takes them from the whole video, so their times are wrong. If the last one begins later than the clip is long, ffmpeg even gives up with "Out of memory".
- yt-dlp puts the subtitles of the whole video into a clip and cuts out what SponsorBlock says about the whole video. So the words came too late or never, and a piece without any advertisement was missing. `start_yt_dlp.py` moves subtitles, chapters and the times from SponsorBlock to where they are in the clip. If nobody says anything in it, it has no subtitles.
- Each chapter becomes a file of its own, with its own title and without the marks of the others. Music also gets its number, the cover, and the title of the whole as its album unless it has one, so that players show the songs of a concert together. In an MKV file the parts have no cover, because ffmpeg would make a second video of it.
- Chapters are numbered with two digits, and with three from a hundred on, because many players and file managers sort by name.
- A part of a FLAC file is encoded anew. A copied one says that it is as long as the whole, and FLAC loses nothing by that.
- The file of a clip often begins earlier than the chosen moment, because a video can only begin with certain pictures, and nothing says how much earlier. So Selkie looks how long the file has become: what is too much lies at its beginning. An MP4 file tells players to skip that, and up to half a second more is only its end. Subtitles have `.selkie-whole` in their name until they are cut, so a second attempt knows what is done already.
- YouTube never gets the user agent of the built-in browser, also while "Appear as the built-in browser" is on. It is the one of a phone, and yt-dlp cannot read the playlists and channels that YouTube has for phones. A command can only have one user agent, so there it is left out if all links lead to YouTube. The same goes for Bilibili, where yt-dlp would only get one poor format.
- Before each file with subtitles, yt-dlp waits for a second (`--sleep-subtitles`). Websites refuse too many requests in a row with HTTP 429, and then there is no video either. yt-dlp suggests five seconds, but everybody would wait for them, and most people want one or two languages. How many requests YouTube allows is not known.
- A song or video is never lost because of its cover. If yt-dlp cannot convert the picture, Selkie tries again without that, because the picture can be fine and only have the wrong name, such as a JPEG that is called `.png`. If it cannot be embedded either, there is no cover, and the log says so. A picture that shall be saved as a file is then saved as the website has it.
- What has failed comes from the lines that yt-dlp prints about its steps: one that has begun and not ended is the reason. The error itself is often only "Conversion failed!", whatever ffmpeg was busy with.
- If the parts of one video do not fit together or ffmpeg cannot join them, each of them is saved as a file. yt-dlp has finished all of them by then, so there is no second attempt. Only if the storage is full, the task waits for space, because the next attempt can join them. The parts of a song have a cover each when they are joined, so ffmpeg has to be told that these pictures are covers. In an `.opus` file it cannot write any. A single part that somebody has picked is not joined with anything, because yt-dlp would give it the name of the whole video.
- Dolby sound (E-AC-3) in an `.m4a` file is saved as it is. For ffmpeg, such a file is one for the iPod, which has no place for this sound, so the tags cannot be written. Selkie then tries again and lets ffmpeg make an ordinary MP4 file with the same name. This only happens after a failure, because all other songs shall stay what players expect of an `.m4a` file, and yt-dlp decides about the codec. FLAC, Opus and MP3 in such files work in the same way. AC-3 always has.
- A format that was picked by hand is passed on with its ID and with what it is like: height, codec, and for a sound the language. If the website is asked again when the download starts, the ID can be gone, and then yt-dlp takes one like it, first one that is not larger. The language always has to be the right one, also for the ID, because YouTube numbers the languages of a sound anew each time (`250-9`). If there is none, the format is not available, and that is what the task says. If a website does not name the language, the words in the ID have to be the same and only its numbers may differ. A picture without a height is only found by its ID.
- With "Start right away", only yt-dlp knows that a stream is live. So the script that starts yt-dlp (`start_yt_dlp.py`) makes ffmpeg write the index for every fragment, and no longer the arguments. Those would have to say it for every link that nobody has looked at, and then ffmpeg cannot write the sound of many HLS lists. The first index waits for the first fragment, because ffmpeg refuses Dolby sound otherwise.
- Internet radio goes on for ever, but nobody says that it is live. Selkie takes it for a live stream if neither the website nor the server knows how long or how large it is. Then somebody can stop and save it, and if the connection breaks, it goes on in another file. yt-dlp would begin anew in the same one. A file whose server does not say its size looks the same, so the list calls it a recording until it ends. Then it is saved as always, and the history does not call it live.
- After a break, such a file begins anew and a stream goes on. So if all of a part is the beginning of the next one, only the longer one stays. Otherwise somebody would have half a song next to the whole one, and a file that always breaks off would be downloaded for ever.
- A live stream gets no second attempt without what has failed. yt-dlp is also stopped when it wants to ask the website again, which it does after every error if there is an answer from before. By then the website often has nothing but the last seconds of the stream, and those took the place of the recording. What there is gets saved, without its tags and its cover.
- aria2c gets nothing that goes on for ever (`start_yt_dlp.py`). It does not say a word about something without a size, and if the connection breaks, it begins anew in the same file. So everything until then was lost, for example of streams on TikTok and BiliBili. Of internet radio only the server knows that there is no end. So if neither the length nor the size of something is known, yt-dlp asks the server first, which is one more request for most direct links. Without a size, aria2c has only one connection and is not faster than yt-dlp.
- Links reach yt-dlp and gallery-dl in ASCII, as browsers send them. yt-dlp puts some of them into headers, and Python refuses anything else there. What somebody sees and what is compared and saved stays the link that was shared.
- A mix from YouTube that does not name its video is opened next to that video, because YouTube has no page for the mix alone. The last eleven characters of its ID are the video. It is a playlist that people choose from, also with "Start right away".
- A channel on YouTube has a list for each of its tabs. Selkie puts them into one, so that people choose from videos and not from "Videos", "Live" and "Shorts". Lists stay as they are if their videos have no pages, because yt-dlp only finds those by their place.
- If there are several videos on a page that yt-dlp does not know, nobody can say what they have to do with each other: they can be advertisements or the news of the day. So people choose from them, and "Start right away" stops yt-dlp before the first one and says so. The videos of a post on a website that yt-dlp knows still come together.
- The cookies of the web view are looked for in every folder that Android can have given it, because phones of Huawei have a WebView and a folder of their own. If there is no database that Selkie can read, it asks the browser itself. That one only says what it would send to which address, so Selkie asks for the addresses that somebody has just visited, and finds out from others for whom each cookie is.
- Logins can also come from a cookies.txt. Google does not let everybody sign in inside of a web view, and yt-dlp itself recommends the file for YouTube. The web view gets the cookies, so there is still one place for all of them, and each of their websites is on the list, because nobody could see and remove them otherwise.
- Selkie no longer invents an album for a single song. A single song keeps the album that it has, and songs that become an album through their playlist name "Various Artists" as its artist, because players go by both.
- If a command names no files, yt-dlp does, and `start_yt_dlp.py` gives its names the limits of other downloads. With an `--output` from Selkie, yt-dlp would ignore `--id` and a name from a file that the template loads. An own template for names needs a limit for the ID as for the title.
- The speed limit says that it does not apply to parts of videos and live streams. ffmpeg loads them and has no limit for that.
- "Download anyway" also turns off an archive that the template of a command names. Without that, the button would do nothing for it.
- Commands run in the folder for their files, so that a file that they name without a folder ends up where somebody finds it.
- What `--exec` starts does not get `LD_LIBRARY_PATH`. That leads to libraries of the app with the same names as Android's own, and many programs of Android, for example `am`, do not start with them.
- A command with a playlist of which some entries failed stays failed, because only that keeps its retry, its log and what helps against the error after a restart. Its title says how much is there.
- That title counts the videos that are missing and not the errors. One video can have two errors, for its picture and for its sound, and one that is saved can have one from `--exec`.
- A command that stops yt-dlp early, for example with `--max-downloads`, has not failed. yt-dlp ends with 101 then, and only an error makes a failure of that.
- If the history cannot be written, Selkie tries it once more after a second, and then the log of the download says so. The download still counts as done, because its files are there.
- The folder for unfinished files goes away with the last task that needs it, and so does the folder around it if nothing else is in there. Otherwise everybody who saves somewhere else would have an empty folder of Selkie among the downloads.
- Websites turn an outdated yt-dlp away in ways that can have other reasons as well. On YouTube, these are 403 for the video, no format that fits after some were left out, 400 "Precondition check failed", "Please sign in" after such an answer, "The page needs to be reloaded", "not available on this app" and a file with nothing in it. Facebook says "No video found", and BiliBili answers with 412. These errors keep their words and their button, but they too get an update and a second try. One update a day costs little if it was something else.
- Some websites only let browsers in. yt-dlp can pass for one, but it needs curl_cffi for that, which the Python in the app does not have. If it says so and then gets a 403 for the page or a page without a video, that is an error of its own without a button. After a page without a video there is an update and a second try nevertheless, because the website may only have changed, and nobody can tell the two apart. On TikTok, gallery-dl tries it then, because it reads that website in its own way. It does not get a whole profile that nobody has looked at, because it would download all of it.
- primp could do what curl_cffi does, and it runs with the Python in the app. It stays out, also as a download like gallery-dl: it is a native library of about 8 MB from a small project, there is none for phones with 32 bits, and nobody has tried whether those websites would let it in.
- If a website or the router does not answer although the phone is online, that is no longer an error at once. The task tries again by itself after 1, 5 and 15 minutes, or as soon as the phone changes the network. In the meantime others take its place, and the phone stays awake, because in its sleep no time goes by for Selkie.
- The queue is read in the background, because the first window had to wait for a long list of unfinished downloads. Whoever needs to know what is in there waits for it: the cleaning at the start, the service, the results in the notifications and Home. A button in a notification that is pressed before that does its work right after it.
- If a file of Python is missing or damaged, every download fails, and youtubedl-android does not notice it, because it only looks whether its folders are there. So Selkie starts Python once after each unpacking. If it does not start, or if Android says later that it cannot load it, everything is unpacked again and the program gets a second try. Selkie does this by itself at most once until the app is closed, because a phone that cannot run Python would otherwise unpack 130 MB for every download. Whoever taps "Retry" gets another real try each time. If that does not help either, the error says to install Selkie over itself, because its own files may be damaged as well. What damages them on some phones is not known.
- A tap on "Retry" only counts for Python if the error was about Python, and it is forgotten as soon as Python has started. So nobody waits for an unpacking that nothing called for. If Selkie cannot unpack its files because the phone is full, the error is about the space. Any other reason counts as "does not start", because the file of the app may be damaged.
- youtubedl-android unpacks only once in each process. To make it do so again, Selkie resets the private field in which it remembers that, because there is no other way. `PythonRuntimeTest` fails if a newer version no longer has it. Selkie also deletes what the library has noted about its folders. Otherwise a folder would stay half empty for good if Android ends the app while everything is unpacked again.
- Some SD cards take no emojis in names, and then a download that was done failed while it was copied. No card says so beforehand, so Selkie tries it with an empty file that has a seal in its name. Only if the card refuses that, names lose their emojis there.
- Subtitles that ffmpeg cannot read stay next to the video, such as the comments of BiliBili and the TTML of TV stations, and all others still get into it. yt-dlp would give up at the first of them. If something else goes wrong with subtitles, for example because a website has sent a page instead of them, the next attempt leaves out that step: a video is worth more than its subtitles in another format. A website that refuses them is still an error, as decided above.
- yt-dlp makes SRT of TTML and then forgets the new file, so it never reached the folder. `start_yt_dlp.py` puts it on the list.
- A name of your own can have every sign, for example a colon between title and channel. Android allows none of `"*:<>?|` in a name, so they become the wide signs that yt-dlp also uses in titles. `--windows-filenames` would do that as well, but it writes `#` for them and also changes a folder that ends in a dot, such as "Apple Inc.".

## Names and formats

- "Plays everywhere" no longer prefers a file in one piece. Seal did, and on YouTube the only such file is often the one with 360p. H.264 and MP4 still come first, then the resolution.
- yt-dlp cuts a title to 160 bytes and only then replaces the characters that Android does not allow in a name, each by one with three bytes. So `start_yt_dlp.py` cuts what became longer a second time.
- In a template for names, a limit without `B` counts characters, and one of them can have four bytes. So such a limit is good up to 40 for the title and up to 10 for the ID.
- A pasted command loses the link at its end like the `yt-dlp` at its beginning, otherwise that video would come along with every download. A link that follows an option stays, unless Selkie knows that this option takes no value. `RealYtDlpTest` asks yt-dlp whether that is still true.
- A backup without a password has the links without the names and passwords in them. When it is added to a phone that still has the history, both sides are compared without them, or everything would be there twice.
- On a full phone, the file with the logins stays as it was. Only if it still holds one that somebody has signed out of, it goes away as a whole, because no login is better than one that should be gone.
- Restoring goes on when somebody leaves the page, because half a backup is worse than none. A message says how it went.
- Links without encryption are opened with it, and some pages load themselves again without it. So the second time counts as refused, unless somebody has tapped the link.
- Home shows the latest 40 downloads, also if more were finished since the start of the app. The rest is on the page for all of them. Private downloads and those of a command are on no other page, so they stay until the app is closed.
- A private download that has ended is not there at the next start, also if it has failed or somebody has stopped it. Two things come back: what Android has ended in the middle, and a live stream that is not saved yet, because nobody gets it a second time.
- Whether there is a new version of Selkie is also asked over mobile data, because the answer is small. The download of it is up to the one who taps on it.
- The vivid style of the color library counted the hue of the seed twice for its second and third color. `:color` differs from the original there.
- Whatever somebody touches lights up, and Material cuts that light to a rectangle if nobody gives it a shape. No picture shows it, so the picture tests also move a mouse over everything that can be tapped and compare the corners.

## Downloads that know when to wait

Space

- The sheet compares a download with the free space that Android's own page shows, because `getAllocatableBytes` leaves out up to 500 MB that apps may use. The size is often only an estimate, so Selkie warns and forbids nothing. For playlists it knows no sizes and says nothing.
- Unfinished files need room on the phone even if they go to an SD card in the end, and a video needs twice its size for a moment while its parts are joined.
- No download waits for space because of an estimate. Only after the phone was really full, downloads wait together, with one button and one notification for all of them, and a small one that fits may pass.
- Whoever waits for a website takes no space away from the others.
- "Delete unfinished files" also takes what stopped downloads have so far. They stay in the list and begin anew. A live stream that is not saved yet stays, also with "Remove all", because nobody can get it a second time.
- A queue that cannot be read is put aside as `tasks.json.damaged` and read again at every start. Until that works, the start deletes no unfinished files, because all of them would look left over. They can still be deleted by hand.
- If the phone is too full for the database, a message says so and the page stays as it is. Before, the app closed, and a command that somebody had typed was lost.

Websites that ask for fewer requests

- Everything that needs such a website waits together, for 1, 5, 15, 30 and 60 minutes. After each break one download goes first, and the others follow as soon as something arrives. One by one, a whole playlist would run into the limit and make it last longer.
- The break stands once above the downloads that wait, because a hundred rows would only repeat it.
- If the website refuses after the last break as well, only the download that went first has failed. The others are interrupted, because nothing is wrong with them, and "Resume all" brings them back.
- Live streams and commands with links to several websites wait on their own: a stream would be over by then, and nobody knows which website has turned the command away.

Networks and proxies

- A Wi-Fi that Android takes for metered has words and a consent of its own, because whoever allows the Wi-Fi of a train has not meant their own mobile data. If only the VPN is metered, Selkie says so, because since Android 10 a VPN counts as metered as long as its app says nothing else.
- The login page of a Wi-Fi counts as no connection. Android's check of the internet does not, because its servers cannot be reached from everywhere.
- ffmpeg does not know SOCKS proxies and goes past one without a word. So `start_yt_dlp.py` opens an HTTP proxy for it on 127.0.0.1 that passes everything on, with a new password for each process, because every app on the phone can reach it. What cannot be led through a proxy ends with an error. Only the yt-dlp that gallery-dl starts does not have this.
- yt-dlp and gallery-dl do not say that it is the proxy that does not answer. So after a problem with the network or an unknown one, Selkie connects to the proxy itself and sends nothing. The pauses stay, because the phone may only be in another network. A proxy that refuses ends the download at once.
- The sheet looks again by itself once the connection is back, once each time and never while somebody is busy.

When Android ends the app

- If Android ends the app during a download, a silent notification says so some minutes later and offers to resume. Nothing starts by itself, because the app may have been closed on purpose.
- After its end the app cannot say anything, so it keeps a job 5 minutes ahead of itself and moves it every 2.5 minutes, or an hour ahead while downloads only wait. The deadline of 20 minutes is there because Android otherwise holds back the jobs of apps that nobody uses for up to half an hour.
- The job has a process of its own (`:watch`). In that of the app, waiting downloads would go on by themselves.
- Whoever has ended the app is not told. Swiping it away cancels the job, because some phones end the app at that moment. If it lives on, the job soon comes back.
- A job that is still there at the next start means that nobody has been told yet. The tile can start the app first, and after that the queue no longer says what was cut off.
- The sheet for shared links does not count as opening the app, because it does not show what was interrupted.
- "Probably to save power" is a guess. It only stands there while Selkie may not run in the background without limits, together with the button that changes this.

What goes wrong

- A link that ends on a login page belongs to a website that wants a login, not to one that is not supported. Only whole parts of the path count, because a title can have the same words.
- A bare Python exception of yt-dlp means that a newer version is worth a try, because mostly a website has changed.
- If joining or converting fails, the next attempt downloads the unfinished files anew, because yt-dlp takes what is there and a broken file stays broken. They stay if the reason is known, if ffmpeg is missing or was ended, and for recordings.
- Every new try asks for the permission to save files first if it is missing. The settings only come when Android does not ask any more.
- The download archive does not count for parts of a video, because it only knows whole ones.
- For a clip, TTML subtitles become SRT. Those that nobody can cut are left out, and the log says so.
- What is there already or stands in the download archive is no failure. Its notification makes no sound and is not among those that have failed.
- A command that is started again runs as it is saved now, because whoever has read the log corrects it there. A new name changes nothing, because the ID counts, and the database never gives one a second time. If the command was deleted, it runs as it was.

What people see

- Red is only for what is lost for good. Before a recording is deleted, the dialog says how long and how large it is. The length is only known while the app runs.
- A picture whose file is gone loses its color until the file is back.
- Percentages are rounded down, and 100 % means that nothing is missing.
- A download in Incognito has no title in notifications, because others can see them on the lock screen and Android keeps them for a day.
- While templates are selected, everything else turns pale and stays in its place, so that nothing moves away from under the finger.
- The button on Home and the title of its sheet share one short name, because a wide button covers more of the list.
- If Selkie does not speak the language of the phone, texts, numbers, dates and direction are English with the region of the phone. The clock keeps the habit of the phone.
- What `rememberSaveable` keeps is found through the hash codes of all keys around it. So `key()` gets a text, a number or an enum, and never an object without a hash code of its own.
- A text counts as Seal's export of links only if every line of it is a link.
- The sheet also says if the same link is still on its way with the same type. It looks once, when somebody comes with the link, or else it would announce what begins there. Parts of a video, live streams and commands do not count.
- What stands on a picture is light on dark in both themes, because a picture does not change with the theme.
- An option that is added while the cursor is in a comment gets the next line, because yt-dlp would not see it there. A text from the clipboard stays where the cursor is, because it can be a note.
