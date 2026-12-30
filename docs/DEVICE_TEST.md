# Checklist for a real phone

The automated tests run on a computer. This list covers what they can't show and is meant for the time before
a release. It takes about an hour. The most important items come first, so you can stop anywhere.

You need the APK of the latest release or preview, Wi-Fi, mobile data, and an Instagram account that you could
do without. Instagram sometimes blocks accounts that are used with programs like these.

If a download fails and it shouldn't, tap it and then "Copy report". The report has the versions, the link and
the output of the program, but no passwords and no cookies. If the link already fails in the sheet, copy the
details and the link. Put that into an [issue](https://github.com/Brokoli5191/selkie/issues).

## 0. The first start

- [ ] Install the APK and open Selkie. Nothing on the first page is cut off.
- [ ] Choose "Plays everywhere". Later, the same is chosen under Settings > Format.
- [ ] Allow "Notifications" and "Download in the background", and tap "Get started". The start page is
      empty and says how to share a link.
- [ ] Share a link right away. The sheet may say "Setting up Selkie" for a few seconds, and then it
      goes on.

## 1. gallery-dl starts

Everything about pictures depends on this.

- [ ] Open Settings > Updates and tap "Install" under "Images need gallery-dl". After less than a
      minute it says "gallery-dl is installed", with a version below.

If you see "gallery-dl does not run on this phone" instead, tap "Details" and copy the text. Then
check that items 2 and 3 work all the same.

## 2. A video and a song from YouTube

- [ ] Share a video from the YouTube app, best one with dubbed versions (they are under "Audio track"
      in the player). The sheet shows its picture and title. Download it.
- [ ] The video is in the gallery, has sound, and speaks its original language.
- [ ] Share the same link again and choose "Audio". Selkie does not claim that you already have it,
      and afterwards the song is in the music app.
- [ ] Share it a third time as a video. Now it says "You already have this", and "Open" plays it.

## 3. A video from TikTok

- [ ] Share a video from the TikTok app and download it. It is in the gallery.

## 4. A photo post from TikTok

- [ ] Share a post with several photos and music, for example
      `https://www.tiktok.com/@hullcity/photo/7553302113757990166` with two photos. The sheet shows all
      photos and the music, with a counter.
- [ ] Leave out one photo and download the rest. The photo is in the gallery, in the album "Selkie".
      The music is in the music app.
- [ ] The list of all downloads has one entry for the whole post.

## 5. A post with several images from Instagram

- [ ] Share such a post from the Instagram app. If Selkie says "Login required", tap "Sign in", log in
      on the page that opens and tap "Done". The sheet goes on by itself and shows the images.
- [ ] Download them. All of them are in the gallery.

## 6. Ten minutes with the screen off

- [ ] Start something large, for example a video of two hours in the best quality. Unplug the phone,
      turn the screen off and leave it alone for ten minutes.
- [ ] The download has gone on in the meantime or is done. It does not say "Interrupted".
- [ ] Start a large download again and leave Selkie. In Android's settings, open Apps > Special
      access > All files access and turn it on and off again for Selkie. Android closes an app that
      loses this, and the notification with the progress is gone. Within 20 minutes, a silent one says
      "Interrupted". Android doesn't tell Selkie about the access, so the reason below is only a guess.
      Tap "Resume". The notification goes away, and the download goes on from where it was.

## 7. From Wi-Fi to mobile data

- [ ] Start a large download over Wi-Fi, best a recording from Twitch, and turn Wi-Fi off. The
      download says "Waiting for Wi-Fi" and offers "Use mobile data".
- [ ] Tap that. It goes on from where it was.
- [ ] Share another link. The sheet says "Downloads wait for Wi-Fi." Download it, and tap "Use mobile
      data" in the notification. It begins.
- [ ] Turn on airplane mode. It says "Waiting for internet". Share one more link. "Download" still
      takes it, and it waits as well. Turn airplane mode off again, and both go on without you.
- [ ] The finished video is as long as on its website, and nothing is missing where you have
      interrupted it.

## 8. A backup with logins

- [ ] Open Settings > Backup, tick "Logins" and enter a password. Save the backup to Google Drive
      or to a folder that stays when Selkie goes.
- [ ] Uninstall Selkie and install it again. Choose "Restore a backup" on its first page and pick the
      file.
- [ ] Enter a wrong password first. It says "Wrong password", and you can try again.
- [ ] Restore everything with the right one. Your settings and the list of all downloads are back.
- [ ] Tap an old download. Either its file opens, or Selkie explains why Android does not allow that.
- [ ] Install gallery-dl again and share the Instagram post from item 5. Selkie does not ask you to
      sign in.

## 9. The tile

- [ ] Open Settings > Downloads and tap "Add a quick settings tile". Android asks, and the tile is
      there.
- [ ] Copy a link, open the quick settings from any app and tap the tile. The sheet has the link.
- [ ] Copy a word that is no link and tap the tile again. A short message says "Copy a link first",
      and nothing stays open.
- [ ] Copy a link, lock the phone and tap the tile there. The phone asks to be unlocked, and then the
      sheet has the link.

## 10. Errors

Share these links with Selkie. The sheet should show the title and the main button from the table, and
the words of the program behind "Details".

| | Link | Title | Button |
| --- | --- | --- | --- |
| [ ] | A YouTube video that is only for adults, without being signed in | Login required | Sign in |
| [ ] | `https://www.youtube.com/watch?v=aaaaaaaaaaa` | Not available | Retry |
| [ ] | `https://example.com` | Link not supported | Retry |
| [ ] | `https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC` | Copy protection | Download, but it is off |
| [ ] | Any link, with airplane mode turned on | You are offline | Download, with "Retry" in the message |
| [ ] | The link from item 4, after Settings > Updates > Remove gallery-dl | Images need gallery-dl | Install |

The other errors are hard to provoke and are covered by tests: a website that has changed, a video that is
blocked in your country, a format that is gone, a full phone and a folder that is gone.

## 11. From one release to the next

This needs a phone with an older release. Previews can't be updated.

- [ ] Selkie offers the new version under Settings > Updates with "Skip" and "Download", at the latest
      after a tap on "Check for updates".
- [ ] Tap "Skip". The card is gone, and "Check for updates" brings it back.
- [ ] Tap "Download", let Selkie install apps if it asks for that, and tap "Install".
- [ ] The new version starts, and your settings, the list of all downloads, the logins and gallery-dl are
      still there.

## If you have more time

- [ ] Scroll slowly through the settings. The title moves past the arrow into the bar and becomes smaller
      on the way, and it is never cut off. Let go halfway: it goes on by itself.
- [ ] Open Settings > Appearance and change the theme and the colors a few times, also quickly one after
      the other. The old look fades into the new one, nothing jumps or flashes, and you can read everything
      on the way.
- [ ] Turn on "Colors from your wallpaper" there and choose another color palette in Android's settings.
      Selkie has its colors as well. With a gray one, nothing in Selkie is blue, in both themes.
- [ ] Choose the theme that your phone does not have, close Selkie in the list of recent apps and open it
      again. It starts in the chosen theme, without a flash. The same with "Pure Black".
- [ ] Tap a few buttons and switches and watch their icons. Only the part moves that would move on the
      real thing, and it is never in your way when you are in a hurry.
- [ ] Watch the pictures on the first page, on Home while it is empty, and under Settings > Appearance
      and About for a while, and tap them. Everybody rests now and then, nothing jerks, and nothing goes on
      while you are on another page.
- [ ] Watch a download with a large picture. The seal swims smoothly along the wave, and at the end the
      picture gets its check mark.
- [ ] Go back from a few pages with a slow swipe from the edge. The page follows your finger to the right,
      and the one before comes out from under it. Let go halfway, throw it, and change your mind: it never
      jumps. The same from the right edge.
- [ ] Choose "Audio" in the sheet and turn the phone sideways. "Audio" is still chosen. Do the same far down
      in the settings and in the list of all downloads: both stay where they were.
- [ ] Connect to the hotspot of another phone and start a download. If it waits, it says that this Wi-Fi
      counts as mobile data. After "Use it anyway" it goes on, and your own mobile data stay untouched.
- [ ] Share a video that is larger than the free space. The sheet says how much is missing.
- [ ] Choose "Start right away" under Settings > Downloads and share a link. Only a short message
      appears, and the download starts. Share `https://example.com` twice. Both fail, and only the first
      one makes a sound.
- [ ] Share a video with subtitles, tap the arrow next to "Download" and then "Pick the format by hand".
      Choose a language, turn on "Download only a part" and take one out of the middle. The words fit what
      is said.
- [ ] Download a live stream, best a news channel. Turn on airplane mode for half a minute, let it go
      on for a while and tap "Stop recording". There are two videos, and both play to their end.
- [ ] Share the page of a channel on YouTube, for example `https://www.youtube.com/@NASA`. You choose from
      its videos, and each of them has a title and a length.
- [ ] Open a website where you are signed in with Firefox on this phone, save its cookies with the
      extension "cookies.txt", and tap Settings > Logins > "Load from a file". The website is on the list,
      and a video that only members can see downloads.
- [ ] Write a command with `--exec "mv {} /sdcard/Download/moved.mp4"` and use it for a video. The video
      is in the folder "Download" under that name.
- [ ] Set the font size to the largest in Android's settings and look at the start page, the sheet
      and the settings. No text is cut off.
- [ ] Turn on TalkBack and add a link with your eyes closed.
- [ ] On Android 17: share a link to a video on a computer or NAS in your own Wi-Fi. Selkie says "No
      access to your network", and after "Allow" it goes on.
- [ ] Turn on themed icons and look at Selkie's icon with a light and with a dark theme. In both, a
      seal drawn with lines looks out of the water.
- [ ] Look at the status bar during a download. The head of the seal is easy to make out.

## What needs another phone

Many phones have no slot for an SD card, so saving to one needs a phone that has it. The same goes for
Android 10 and earlier, where Selkie asks for the storage permission, and for processors with 32 bits.
