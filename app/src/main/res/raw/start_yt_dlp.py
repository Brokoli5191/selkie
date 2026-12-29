"""Starts yt-dlp, and repairs what it does with videos in fragments.

    python3 start_yt_dlp.py <file of yt-dlp> <arguments for yt-dlp>

Many websites hand out a video in hundreds of fragments. yt-dlp loads several of them at once, adds
one after the other to the unfinished file, and notes how many are in there. That number is wrong if
another connection gets done at the same moment, because all of them count with one variable. When
the download stops then, the next attempt leaves out some seconds of the video or has them twice,
and nobody hears about it.

So this notes the size of the file as well. The next attempt cuts the file to that size, and without
one it begins anew.

yt-dlp leaves clips to ffmpeg. If the fragments are MP4 files, ffmpeg gets nothing out of the middle
of such a video. So yt-dlp downloads the fragments that a clip needs, and ffmpeg cuts what is there.

A clip gets the subtitles of the whole video, and yt-dlp cuts advertisements out of it where they
would be in that. So this moves both to where they are in the clip.

It also leaves live streams over DASH to ffmpeg, and that writes the index of an MP4 at its end. If
somebody stops the stream before that, nobody can play the file. So this gives it many small ones.

If aria2c is turned on, it gets live streams and internet radio as well. When the connection breaks,
it begins anew in the same file and does not say so. So this leaves to yt-dlp what goes on for ever.

If somebody splits a video into its chapters, yt-dlp copies the title of the whole video and the marks
of all chapters into each part. Of an Ogg file with a cover, such as Opus, there are no parts at all.
So this gives each part its own title, and music also its number, its album and its cover.

ffmpeg copies the length of a whole FLAC file into its parts. So this encodes them anew.

If a command wants the sound of a video that is saved already, yt-dlp takes it out of that file. Then
it deletes the video, as if it had downloaded that only for the sound. So this keeps the video.

ffmpeg gives up if it gets subtitles that only one website or a TV station understands, and then
there is no video either. So those stay next to the video, and the others are put into it. If yt-dlp
makes an SRT file of such subtitles, it forgets to move it out of the folder for unfinished files. So
this reminds it.

If a command names no files, yt-dlp does, and that can be too long for Android. So its names get the
limits that Selkie's own have. With a name from Selkie, yt-dlp would ignore --id, for example.

Android has no names with a : or a ?, for example. yt-dlp puts wider ones into a title, which look
almost the same, but it leaves alone what a command writes around that. So this does the same there.

yt-dlp cuts a title to its limit and only then replaces what cannot be in a name. A ? is three times
as long after that, and a title with many of them is too long for Android again. So this cuts it
once more.

The Python in the app was built for Termux and looks for the shell there. So this gives --exec the
shell of Android, and the programs that it starts get Android's own libraries.

ffmpeg does not know SOCKS proxies. For clips and live streams, it would go around one and not say a
word. So this opens an HTTP proxy for it that passes everything on to the other one.

yt-dlp comes as an archive, and Python compiles what is in there at every start, each module even
twice. That is most of the time until yt-dlp begins. So this keeps what Python has made of it, in the
folder that the variable COMPILED_YT_DLP names.
"""

import hashlib
import inspect
import json
import marshal
import os
import re
import shutil
import subprocess
import sys
import zlib
from contextlib import suppress
from importlib.util import MAGIC_NUMBER
from zipimport import zipimporter

# What belongs to the count, as it is in downloader/fragment.py of yt-dlp 2026.12.12. If somebody
# has changed it, yt-dlp counts by itself. It notes no size, so stopped videos begin anew.
KNOWN = {
    '_append_fragment': 'e4020c0642145633',
    '_download_fragment': 'ef3b2dd6bec63cb6',
    '_prepare_frag_download': '530db9740527c187',
    '_read_ytdl_file': 'deaffc294d8f30af',
    'download_and_append_fragments': '26944c02279db7d5',
}

# For ffmpeg: an MP4 with an index for each fragment instead of one at its end. The beginning waits
# until the first fragment is there, because ffmpeg can only describe Dolby sound after it has seen
# some.
INDEXES = '+frag_keyframe+empty_moov+delay_moov'

# For ffmpeg: a copied part of a FLAC file says that it is as long as the whole. FLAC loses nothing
# when it is encoded anew.
ENCODE_FLAC = ['-c:a', 'flac']

# The app knows these words.
NO_WAY = 'ffmpeg cannot use this proxy'

# Stands in the name of subtitles that are still those of the whole video.
WHOLE = '.selkie-whole'

# What yt-dlp does with a finished file and with the times in the video.
USE_TIMES = ('EmbedSubtitle', 'ModifyChapters', 'Metadata', 'SplitChapters', 'MoveFilesAfterDownload')

# The subtitles that can be cut here, all that ffmpeg can read, and those that yt-dlp turns into SRT
# by itself.
SIMPLE = ('ass', 'lrc', 'srt', 'ssa', 'vtt')
READABLE = (*SIMPLE, 'sami', 'scc', 'smi', 'stl', 'sub')
FOR_TV = ('dfxp', 'tt', 'ttml')

# What cannot be in a name on Android, and what yt-dlp puts into a title instead.
WIDER = {**{ord(sign): ord(sign) + 0xfee0 for sign in '"*:<>?|'}, ord('\\'): '\u29f9'}

# For example 01:02:03.456, 1:02:03.45 or 02:03,456.
TIME = r'(?:(\d+):)?(\d?\d):(\d\d)([.,])(\d\d\d?)'


def is_known(downloader):
    with suppress(AttributeError, OSError, TypeError):
        return all(
            hashlib.sha256(inspect.getsource(getattr(downloader, name)).encode())
            .hexdigest().startswith(checksum)
            for name, checksum in KNOWN.items())
    return False


def cut_to_size(part, count):
    with suppress(OSError, ValueError, LookupError, TypeError):
        with open(count, encoding='utf-8') as file:
            size = json.load(file)['downloader']['size']
        if size <= os.path.getsize(part):
            os.truncate(part, size)
            return True
    return False


def trust_only_sizes(downloader):
    prepare = downloader._prepare_frag_download
    part_of, count_of = downloader.temp_name, downloader.ytdl_filename

    def _prepare_frag_download(self, ctx):
        part, count = part_of(self, ctx['filename']), count_of(self, ctx['filename'])
        may_go_on = self.params.get('continuedl', True)
        # A live stream has no count. It goes on with whatever comes next.
        if ctx.get('live') is not True and not (may_go_on and cut_to_size(part, count)):
            for file in filter(os.path.isfile, (part, count)):
                os.remove(file)
        prepare(self, ctx)

    downloader._prepare_frag_download = _prepare_frag_download


def note_sizes(downloader):
    load = downloader._download_fragment
    load_all = downloader.download_and_append_fragments

    def download_and_append_fragments(self, ctx, fragments, *args, **kwargs):
        ctx['files_have_numbers'] = True
        if 'begin' in ctx:
            ctx['fragment_index'] = begin = ctx.pop('begin')
            fragments = [fragment for fragment in fragments if fragment['frag_index'] > begin]
        return load_all(self, ctx, fragments, *args, **kwargs)

    def _download_fragment(self, ctx, *args, **kwargs):
        # A connection may still know the file of an earlier fragment. That one would be added once
        # more if this one does not arrive.
        ctx.pop('fragment_filename_sanitized', None)
        return load(self, ctx, *args, **kwargs)

    def _append_fragment(self, ctx, frag_content):
        file = ctx['fragment_filename_sanitized']
        stream = ctx['dest_stream']
        # This fails if another connection has given up. Then the fragment does not count.
        stream.write(frag_content)
        stream.flush()
        if self._FragmentFD__do_ytdl_file(ctx):
            index = ctx['fragment_index']
            if ctx.get('files_have_numbers'):
                index = int(file.rpartition('-Frag')[2])
            state = {'current_fragment': {'index': index}, 'size': stream.tell()}
            for key in ('extra_state', 'fragment_count'):
                if ctx.get(key) is not None:
                    state[key] = ctx[key]
            write_at_once(self.ytdl_filename(ctx['filename']), {'downloader': state})
        if not self.params.get('keep_fragments', False):
            self.try_remove(file)
        del ctx['fragment_filename_sanitized']

    downloader.download_and_append_fragments = download_and_append_fragments
    downloader._download_fragment = _download_fragment
    downloader._append_fragment = _append_fragment


def write_at_once(path, content):
    """Leaves either the old or the new content behind if yt-dlp is stopped in the middle."""
    text = json.dumps(content).encode()
    with open(path, 'r+b', buffering=0) as file:
        file.write(text.ljust(os.path.getsize(path)))


def read_whole_lists(downloader):
    """Skips what is there already after yt-dlp has read the list, and not while it does.

    It does not count what it skips, and then the rest gets wrong keys and places.
    """
    start = downloader._prepare_and_start_frag_download

    def _prepare_and_start_frag_download(self, ctx, info_dict):
        start(self, ctx, info_dict)
        ctx['begin'], ctx['fragment_index'] = ctx['fragment_index'], 0

    downloader._prepare_and_start_frag_download = _prepare_and_start_frag_download


def cut_list(text, start, end):
    """Leaves the fragments between two moments in a list, and tells when the first one begins."""
    lines, tags = [], []
    begin, moment, length, place, number = None, 0, 0, 0, 0
    for line in map(str.strip, text.splitlines()):
        tag, _, value = line.partition(':')
        if tag == '#EXT-X-MEDIA-SEQUENCE':
            number = int(value)
            continue
        if tag == '#EXTINF':
            length = float(value.partition(',')[0])
        elif tag == '#EXT-X-BYTERANGE':
            # Many lists only say how long it is, and it lies behind the one before.
            size, _, own_place = value.partition('@')
            place = int(own_place or place)
            line = f'{tag}:{size}@{place}'
            place += int(size)
        elif tag == '#EXT-X-MAP' and begin is None:
            tags = [other for other in tags if not other.startswith(tag)]
        if not line or line.startswith('#'):
            tags.append(line)
            continue
        if moment + length > start and (not end or moment < end):
            if begin is None:
                begin = moment
                # Some keys depend on it. Without them it would make yt-dlp warn of a live stream.
                if '#EXT-X-KEY' in text:
                    tags.append(f'#EXT-X-MEDIA-SEQUENCE:{number}')
            lines += [*tags, line]
            tags = []
        else:
            about_one = ('#EXTINF', '#EXT-X-BYTERANGE')
            tags = [other for other in tags if not other.startswith(about_one)]
        moment += length
        number += 1
    return '\n'.join(lines), begin


def list_for_clip(loader, info, start, end):
    """What yt-dlp has to download if ffmpeg cannot, and when that begins. Otherwise None."""
    # ffmpeg knows better what is wrong with a list, or gets along with it.
    with suppress(Exception):
        if 'm3u8' not in info['protocol'] or info.get('is_live'):
            return None
        text, url = info.get('hls_media_playlist_data'), info['url']
        if not text:
            with loader.ydl.urlopen(loader._prepare_url(info, url)) as response:
                text, url = response.read().decode(errors='ignore'), response.url
        if '#EXT-X-MAP' in text:
            text, begin = cut_list(text, start, end)
            if begin is not None and loader.can_download(text, info):
                return {**info, 'url': url, 'hls_media_playlist_data': text}, begin
    return None


def download_clips(downloader, loader):
    """Lets ffmpeg cut files instead of lists where it would get nothing out of the lists."""
    download = downloader.real_download

    def real_download(self, filename, info_dict):
        start, end = info_dict.get('section_start'), info_dict.get('section_end')
        whole = {'requested_formats': None, 'section_start': None, 'section_end': None}
        streams = info_dict.get('requested_formats') or [info_dict]
        fragments = loader(self.ydl, self.params)
        lists = [
            list_for_clip(fragments, {**info_dict, **stream, **whole}, start, end)
            for stream in streams if start and not self.params.get('force_keyframes_at_cuts')]
        if not any(lists):
            return download(self, filename, info_dict)

        name, ending = os.path.splitext(filename)
        files, inputs = [], []
        for stream, found in zip(streams, lists):
            options = stream.get('downloader_options') or info_dict.get('downloader_options') or {}
            arguments, begin = list(options.get('ffmpeg_args') or []), 0
            if found:
                info, begin = found
                file = f'{name}.f{info["format_id"]}{ending}'
                # Somebody may have stopped ffmpeg.
                if not os.path.isfile(file) and not fragments.real_download(file, info):
                    return False
                files.append(file)
                # These are for the connection.
                arguments = []
                stream = {**stream, 'url': f'file:{file}'}
            arguments += ['-ss', str(start - begin)]
            if end:
                arguments += ['-t', str(end - start)]
            inputs.append(
                {**stream, 'downloader_options': {**options, 'ffmpeg_args': arguments}})

        clip = {**info_dict, **(inputs[0] if len(inputs) == 1 else {}), **whole}
        if info_dict.get('requested_formats'):
            clip['requested_formats'] = inputs
        is_done = download(self, filename, clip)
        for file in files:
            self.try_remove(file)
        return is_done

    downloader.real_download = real_download


def is_clip(info):
    return info.get('section_start') is not None or info.get('section_end') is not None


def begin_of(ffmpeg, file, start, end):
    """The moment of the whole video at which the file of a clip begins.

    It can only begin with certain pictures, so there is often more in it than somebody wants. An MP4
    file tells players to skip that, and then it is only a little longer at its end.
    """
    with suppress(Exception):
        early = ffmpeg._get_real_video_duration(file) - (end - start)
        if early > (0.5 if file.endswith(('.mp4', '.m4a', '.mov')) else 0):
            return start - early
    return start


def cut_chapters(chapters, begin, end):
    return [
        {**chapter, 'start_time': max(chapter['start_time'] - begin, 0),
         'end_time': min(chapter.get('end_time') or end, end) - begin}
        for chapter in chapters or []
        if chapter['start_time'] < end and (chapter.get('end_time') or end) > begin]


def cut_subtitles(text, begin, end):
    """Leaves what is said between two moments. Empty if that is nothing."""

    def seconds(time):
        hours, minutes, seconds, _, rest = time.groups()
        return int(hours or 0) * 3600 + int(minutes) * 60 + float(f'{seconds}.{rest}')

    def moved(time):
        hours, _, _, mark, rest = time.groups()
        parts = 10 ** len(rest)
        moment = min(max(seconds(time), begin), end) - begin
        left, part = divmod(round(moment * parts), parts)
        left, second = divmod(left, 60)
        text = f'{second:02}{mark}{part:0{len(rest)}}'
        if hours is None:
            return f'{left:02}:{text}'
        return f'{left // 60:0{len(hours)}}:{left % 60:02}:{text}'

    # In the formats srt and vtt, empty lines are between them. In ass and lrc, each has one line.
    has_blocks = '-->' in text
    pieces, count = [], 0
    for piece in re.split(r'\n[ \t]*\n+', text) if has_blocks else text.split('\n'):
        head = piece if not has_blocks or '-->' in piece else ''
        # In the format lrc, it only says when something begins.
        is_line = re.match(r'\[\d', head)
        times = [seconds(time) for time in re.finditer(TIME, head)][:1 if is_line else 2]
        if not times:
            pieces.append(piece)
        elif times[0] < end and (times[-1] > begin or times[-1] == times[0] >= begin):
            count += 1
            piece = re.sub(TIME, moved, piece, count=len(times))
            # The moment at which a single word appears.
            piece = re.sub(f'(?<=<){TIME}(?=>)', moved, piece)
            pieces.append(re.sub(r'^\d+(?=\n)', str(count), piece))
    return ('\n\n' if has_blocks else '\n').join(pieces) if count else ''


def read_subtitles(file, ending):
    """Returns subtitles that can be cut and their ending, or nothing if nobody can cut them."""
    if ending in SIMPLE:
        with open(file, encoding='utf-8', errors='surrogateescape') as source:
            return source.read(), ending
    if ending in FOR_TV:
        with suppress(Exception), open(file, 'rb') as source:
            from yt_dlp.utils import dfxp2srt

            return dfxp2srt(source.read()), 'srt'
    return '', None


def move_into_clips(ydl, ffmpeg):
    write, run = ydl._write_subtitles, ydl.run_pp

    def _write_subtitles(self, info, filename):
        if is_clip(info):
            # So the next attempt sees what has been cut already.
            name, ending = os.path.splitext(filename)
            filename = f'{name}{WHOLE}{ending}'
        return write(self, info, filename)

    def cut_files(self, subtitles, files, begin, end):
        """Returns the subtitles of a clip. Another one of the same video still needs all of them."""
        clip = {}
        for language, subtitle in subtitles.items():
            whole = subtitle.get('filepath') or ''
            file = whole.replace(WHOLE, '')
            if file != whole and os.path.isfile(whole):
                target, old = files.pop(whole, None), subtitle['ext']
                text, new = read_subtitles(whole, old)
                text = cut_subtitles(text, begin, end)
                os.remove(whole)
                if not new:
                    # They have the times of the whole video, so they would be wrong.
                    self.to_screen(f'[info] Leaving out {language}: nobody can cut {old} files')
                if not text:
                    continue
                file = file.removesuffix(old) + new
                with open(file, 'w', encoding='utf-8', errors='surrogateescape') as copy:
                    copy.write(text)
                if target is not None:
                    files[file] = target.removesuffix(old) + new
                subtitle = {**subtitle, 'ext': new, 'filepath': file}
            clip[language] = subtitle
        return clip

    def run_pp(self, step, info):
        start, end = info.get('section_start') or 0, info.get('section_end') or info.get('duration')
        # The steps before these can turn the file into one of another kind, which begins earlier.
        if step.pp_key() in USE_TIMES and is_clip(info) and end and not info.get('__is_moved'):
            begin = begin_of(ffmpeg(self), info['filepath'], start, end)
            info.update(duration=end - begin, __is_moved=True)
            for key in ('chapters', 'sponsorblock_chapters'):
                if info.get(key):
                    info[key] = cut_chapters(info[key], begin, end)
            if info.get('requested_subtitles'):
                files = info.get('__files_to_move') or {}
                info['requested_subtitles'] = cut_files(
                    self, info['requested_subtitles'], files, begin, end)
        return run(self, step, info)

    ydl._write_subtitles = _write_subtitles
    ydl.run_pp = run_pp


def leave_out_unreadable(step, readable):
    run = step.run

    def run_with_readable(self, info):
        every = info.get('requested_subtitles') or {}
        some = {
            language: subtitle for language, subtitle in every.items()
            if subtitle['ext'] in readable}
        if len(some) == len(every):
            return run(self, info)
        for language in every.keys() - some.keys():
            ending = every[language]['ext']
            self.to_screen(f'Leaving out {language}: ffmpeg cannot read {ending} files')
        files, _ = run(self, {**info, 'requested_subtitles': some})
        # What has been converted.
        every.update(some)
        return files, info

    step.run = run_with_readable


def move_converted(converter):
    run = converter.run

    def run_and_note(self, info):
        subtitles, targets = info.get('requested_subtitles') or {}, info.get('__files_to_move') or {}
        before = {language: subtitle.get('filepath') for language, subtitle in subtitles.items()}
        result = run(self, info)
        for language, subtitle in subtitles.items():
            old, new = before[language], subtitle.get('filepath')
            if new not in targets and targets.get(old):
                targets[new] = f'{os.path.splitext(targets[old])[0]}.{subtitle["ext"]}'
        return result

    converter.run = run_and_note


def options_of_part(whole, title, number, count):
    """What ffmpeg does for a chapter apart from copying. ffprobe has described the whole file."""
    kind, streams = whole['format']['format_name'], whole['streams']
    covers = [stream['index'] for stream in streams if stream['disposition']['attached_pic']]
    options = ['-map_chapters', '-1']
    if kind == 'ogg' or 'matroska' in kind:
        # In an Ogg file, ffmpeg gives up because of them. In a Matroska file, it makes a second
        # video of them.
        for index in covers:
            options += ['-map', f'-0:{index}']
    elif kind == 'mp3':
        # As yt-dlp writes them into the whole file. Many players know nothing newer.
        options += ['-id3v2_version', '3', '-write_id3v1', '1']
    elif kind == 'flac':
        options += ENCODE_FLAC

    # Ogg files keep their tags with the sound.
    place, tags = ('-metadata:s:a', streams[0]) if kind == 'ogg' else ('-metadata', whole['format'])
    tags = {key.lower(): value for key, value in tags.get('tags', {}).items()}
    # If the whole file has none, nobody wants them.
    if tags.get('title'):
        # yt-dlp makes up a title if a chapter has none.
        is_untitled = re.fullmatch(r'<Untitled Chapter \d+>', title)
        own = {} if is_untitled else {'title': title.replace('\0', '')}
        if all(stream['codec_type'] != 'video' or stream['index'] in covers for stream in streams):
            own.update(track=f'{number}/{count}', album=tags.get('album') or tags['title'])
        for key, value in own.items():
            options += [place, f'{key}={value}']
    return options


def copy_cover(whole, part):
    """For Ogg files. ffmpeg can only copy the covers of other files."""
    from mutagen import File

    covers = File(whole).get('metadata_block_picture')
    if covers:
        song = File(part)
        song['metadata_block_picture'] = covers
        song.save()


def make_songs(ydl, splitter):
    """Lets each chapter become a file of its own, for example a song of a concert."""
    arguments, run_ffmpeg = splitter._ffmpeg_args_for_chapter, splitter.real_run_ffmpeg
    prepare = ydl.prepare_outtmpl

    def _ffmpeg_args_for_chapter(self, number, chapter, info):
        count = len(info['chapters'])
        part = arguments(self, number, chapter, {**info, 'section_count': count})
        # A part with the wrong title is better than none.
        with suppress(Exception):
            if number == 1:
                self.whole = self.get_metadata_object(info['filepath'])
            self.options = options_of_part(self.whole, chapter['title'], number, count)
        return part

    def real_run_ffmpeg(self, sources, targets, **kwargs):
        # yt-dlp also calls this for the whole file, before the first chapter.
        options, self.options = getattr(self, 'options', []), []
        targets = [(file, [*own, *options]) for file, own in targets]
        output = run_ffmpeg(self, sources, targets, **kwargs)
        if options and self.whole['format']['format_name'] == 'ogg':
            with suppress(Exception):
                copy_cover(sources[0][0], targets[0][0])
        return output

    def prepare_outtmpl(self, template, info, *args, **kwargs):
        # Otherwise, chapter 100 would come before chapter 11 in a folder.
        digits = len(str(info.get('section_count') or 0))
        if digits > 2:
            template = template.replace('%(section_number)02d', f'%(section_number)0{digits}d')
        return prepare(self, template, info, *args, **kwargs)

    splitter._ffmpeg_args_for_chapter = _ffmpeg_args_for_chapter
    splitter.real_run_ffmpeg = real_run_ffmpeg
    ydl.prepare_outtmpl = prepare_outtmpl


def write_headers(downloader):
    """Lets whoever stops a live stream play what there is of it, and a clip know its length.

    Often only yt-dlp knows that a stream is live, because nobody has looked at the link before.
    """
    download = downloader.real_download

    def real_download(self, filename, info_dict):
        more = []
        if info_dict.get('is_live'):
            more += ['-movflags', INDEXES]
        if is_clip(info_dict) and info_dict.get('ext') == 'flac':
            more += ENCODE_FLAC
        if more:
            options = info_dict.get('downloader_options') or {}
            arguments = [*(options.get('ffmpeg_args_out') or []), *more]
            info_dict = {
                **info_dict, 'downloader_options': {**options, 'ffmpeg_args_out': arguments}}
        return download(self, filename, info_dict)

    downloader.real_download = real_download


def open_relay(proxy, own_address, warn):
    """Opens an HTTP proxy that leads through a SOCKS proxy, and returns its address.

    Every app on the phone can reach it, so it wants a password that only ffmpeg knows.
    """
    import hmac
    import http.client
    import secrets
    import select
    from base64 import b64encode
    from socketserver import StreamRequestHandler, ThreadingTCPServer
    from threading import Thread
    from urllib.parse import urlsplit

    from yt_dlp.networking._urllib import make_socks_conn_class

    connection_to = make_socks_conn_class(http.client.HTTPConnection, proxy)
    login = f'ffmpeg:{secrets.token_hex(16)}'
    key = b'Basic ' + b64encode(login.encode())

    class Relay(StreamRequestHandler):
        # For sides that say nothing at all. ffmpeg gives up earlier, and then both are gone.
        timeout = 120
        # Whatever comes behind a request belongs to the website.
        rbufsize = 0

        def answer(self, status, *headers):
            lines = [f'HTTP/1.1 {status}', *headers, '', '']
            self.wfile.write('\r\n'.join(lines).encode())

        def handle(self):
            # Either side can be gone at any time, and other apps can say anything.
            with suppress(OSError, ValueError):
                method, address, version = self.rfile.readline(65536).split()
                headers, given = [], b''
                while line := self.rfile.readline(65536).strip():
                    name, _, value = line.partition(b':')
                    if name.lower() == b'proxy-authorization':
                        given = value.strip()
                    elif name.lower() != b'connection':
                        headers.append(line)
                if not hmac.compare_digest(given, key):
                    self.answer(
                        '407 Proxy Authentication Required',
                        'Proxy-Authenticate: Basic realm="Selkie"', 'Content-Length: 0',
                        'Connection: close')
                    return
                place, path = re.fullmatch(rb'(?:http://)?([^/?#]*)(.*)', address).groups()
                host = urlsplit(f'//{place.decode()}')
                website = connection_to(
                    host.hostname, host.port or 80, timeout=20, source_address=own_address)
                try:
                    website.connect()
                except Exception as error:
                    warn(f'The proxy does not lead to {host.hostname}: {error}')
                    self.answer('502 Bad Gateway', 'Content-Length: 0', 'Connection: close')
                    return
                with website.sock as website:
                    website.settimeout(self.timeout)
                    if method == b'CONNECT':
                        self.answer('200 Connection established')
                    else:
                        # The next request may be for another website, so it gets a new connection.
                        path = path if path.startswith(b'/') else b'/' + path
                        lines = [b' '.join([method, path, version]), *headers, b'Connection: close']
                        website.sendall(b'\r\n'.join([*lines, b'', b'']))
                    # It can have more than enough in advance and read nothing for minutes.
                    self.connection.settimeout(None)
                    self.pass_on(website)

        def pass_on(self, website):
            others = {website: self.connection, self.connection: website}
            # As soon as one side is gone, the other one has nobody to talk to.
            while ready := select.select(others, [], [], self.timeout)[0]:
                for side in ready:
                    data = side.recv(65536)
                    if not data:
                        return
                    others[side].sendall(data)

    server = ThreadingTCPServer(('127.0.0.1', 0), Relay)
    # Nobody waits for them when yt-dlp is done.
    server.daemon_threads = True
    Thread(target=server.serve_forever, daemon=True).start()
    return f'http://{login}@127.0.0.1:{server.server_address[1]}'


def lead_through_proxy(downloader):
    """Gives ffmpeg a way through the proxy, or no way at all."""
    call = downloader._call_downloader
    relays = {}

    def proxy_for(self, streams):
        from yt_dlp.utils.networking import clean_proxies

        for stream in streams:
            kind = stream['url'].partition(':')[0]
            if kind not in ('http', 'https', 'file', 'pipe', '-'):
                raise ValueError(f'nothing leads {kind} through one')
        # So it is the same for ffmpeg as for yt-dlp. For example, the proxy finds the websites.
        proxies = {'all': self.params['proxy']}
        clean_proxies(proxies, {})
        proxy = proxies['all']
        kind, _, place = proxy.partition('://')
        if kind.lower() == 'http':
            return f'http://{place}'
        if proxy not in relays:
            own_address = self.params.get('source_address')
            relays[proxy] = open_relay(
                proxy, own_address and (own_address, 0), self.report_warning)
        return relays[proxy]

    def _call_downloader(self, filename, info_dict):
        params = self.params
        if params.get('proxy'):
            try:
                proxy = proxy_for(self, info_dict.get('requested_formats') or [info_dict])
            except Exception as error:
                self.report_error(f'{NO_WAY}: {error}')
                return 1
            # Others have the same ones.
            self.params = {**params, 'proxy': proxy}
        try:
            return call(self, filename, info_dict)
        finally:
            self.params = params

    downloader._call_downloader = _call_downloader


def name_wrong_logins(connection, error):
    """yt-dlp has words for a login that a SOCKS5 proxy refuses, but it does not use them."""
    log_in = connection._socks5_auth

    def _socks5_auth(self):
        try:
            log_in(self)
        except error as reason:
            # 1 stands for whatever else is wrong with the proxy.
            raise error(254) if reason.errno == 1 else reason

    connection._socks5_auth = _socks5_auth


def refuse_bypass(popen):
    """If yt-dlp does something new one day, no program goes around the proxy because of that."""
    init = popen.__init__

    def __init__(self, *args, **options):
        # ffmpeg ignores any other proxy.
        if not ((options.get('env') or {}).get('http_proxy') or 'http://').startswith('http://'):
            raise OSError(NO_WAY)
        init(self, *args, **options)

    popen.__init__ = __init__


def has_end(loader, info):
    if info.get('is_live'):
        return False
    # Subtitles have no ID, and websites refuse too many requests for them.
    if info.get('duration') or info.get('filesize') or not info.get('format_id'):
        return True
    # Only the server knows it. If it does not answer, the downloader shall say why.
    with suppress(Exception):
        with loader.ydl.urlopen(loader._prepare_url(info, info['url'])) as response:
            return 'Content-Length' in response.headers
    return True


def leave_out_streams(downloader, loader):
    download = downloader.real_download

    def real_download(self, filename, info_dict):
        if has_end(self, info_dict):
            return download(self, filename, info_dict)
        return loader(self.ydl, self.params).real_download(filename, info_dict)

    downloader.real_download = real_download


def keep_saved_files(ydl):
    process, delete = ydl.post_process, ydl._delete_downloaded_files
    saved = set()

    def post_process(self, filename, info, *args, **kwargs):
        # What an earlier attempt has left in the folder for unfinished files is no use to anybody.
        is_finished = os.path.dirname(os.path.abspath(filename)) == info.get('__finaldir')
        if is_finished and not info.get('__real_download'):
            saved.add(filename)
        return process(self, filename, info, *args, **kwargs)

    def _delete_downloaded_files(self, *files, **kwargs):
        delete(self, *(file for file in files if file not in saved), **kwargs)

    ydl.post_process = post_process
    ydl._delete_downloaded_files = _delete_downloaded_files


def limit_names(templates):
    templates['default'] = '%(title).160B [%(id).40B].%(ext)s'
    templates['chapter'] = (
        '%(title).100B - %(section_number)03d %(section_title).90B [%(id).40B].%(ext)s')


def keep_limits(ydl):
    prepare = ydl.prepare_outtmpl

    def prepare_outtmpl(self, template, info, sanitize=False, **kwargs):
        template, values = prepare(self, template, info, sanitize, **kwargs)
        if sanitize:
            for key, value in values.items():
                # For example "title\0.160B".
                limit = re.search(r'\0[^\0]*\.(\d+)B$', key)
                if limit and isinstance(value, str):
                    values[key] = value.encode()[:int(limit[1])].decode(errors='ignore')
        return template, values

    ydl.prepare_outtmpl = prepare_outtmpl


def widen_signs(ydl):
    path_of = ydl.get_output_path

    def get_output_path(self, dir_type='', filename=None):
        return path_of(self, dir_type, filename and filename.translate(WIDER))

    ydl.get_output_path = get_output_path


def use_shell(popen, shell):
    """Runs command lines with [shell], if it is there and the caller names no other one."""
    if not os.path.isfile(shell):
        return
    init = popen.__init__

    def __init__(self, args, *others, **options):
        if options.get('shell') and not options.get('executable'):
            env = dict(options.get('env') or os.environ)
            # The app has libraries with the same names as Android's own. If they are found first,
            # many programs of Android do not start, for example am.
            env.pop('LD_LIBRARY_PATH', None)
            options.update(executable=shell, env=env)
        init(self, args, *others, **options)

    popen.__init__ = __init__


def keep_compiled(file, folder):
    """Python only does that itself for modules that are not in an archive."""
    state = os.stat(file)
    kept = os.path.join(folder, f'{MAGIC_NUMBER.hex()}-{state.st_size}-{state.st_mtime_ns}')
    # Without space for it, everything is compiled as before.
    with suppress(OSError):
        os.makedirs(kept)
        # Only the first start of a yt-dlp gets here. Selkie tries out an update while downloads go
        # on with the one before, so that one stays, and what is older goes.
        others = [entry.path for entry in os.scandir(folder) if entry.path != kept]
        for old in sorted(others, key=os.path.getmtime)[:-1]:
            shutil.rmtree(old, ignore_errors=True)

    def with_checksum(content):
        return zlib.crc32(content).to_bytes(4, 'little') + content

    class Importer(zipimporter):
        def get_filename(self, name):
            # Python would compile the module only to find out where it is.
            path = os.path.join(self.archive, self.prefix + name.rpartition('.')[2])
            return os.path.join(path, '__init__.py') if self.is_package(name) else f'{path}.py'

        def get_code(self, name):
            path = os.path.join(kept, name)
            # Python crashes on code that is damaged.
            with suppress(OSError, ValueError, EOFError, TypeError), open(path, 'rb') as source:
                content = source.read()
                if with_checksum(content[4:]) == content:
                    return marshal.loads(content[4:])
            code = super().get_code(name)
            # Other downloads can start at the same moment.
            unfinished = f'{path}.{os.getpid()}'
            try:
                with open(unfinished, 'wb') as target:
                    target.write(with_checksum(marshal.dumps(code)))
                os.replace(unfinished, path)
            except OSError:
                with suppress(OSError):
                    os.remove(unfinished)
            return code

    def importer_for(path):
        if path != file and not path.startswith(file + os.sep):
            raise ImportError(path)
        return Importer(path)

    sys.path_hooks.insert(0, importer_for)


if __name__ == '__main__':
    del sys.argv[0]
    sys.path[0] = sys.argv[0]
    if os.environ.get('COMPILED_YT_DLP'):
        keep_compiled(sys.argv[0], os.environ['COMPILED_YT_DLP'])
    import yt_dlp

    # A video that does not go on is better than a yt-dlp that does not start.
    with suppress(ImportError, AttributeError):
        from yt_dlp.downloader.external import FFmpegFD
        from yt_dlp.downloader.hls import HlsFD

        download_clips(FFmpegFD, HlsFD)
        write_headers(FFmpegFD)
    with suppress(ImportError, AttributeError):
        from yt_dlp.downloader.external import FFmpegFD

        lead_through_proxy(FFmpegFD)
    with suppress(ImportError, AttributeError):
        from yt_dlp.socks import Socks5Error, sockssocket

        name_wrong_logins(sockssocket, Socks5Error)
    with suppress(ImportError, AttributeError):
        from yt_dlp.postprocessor.ffmpeg import FFmpegPostProcessor

        move_into_clips(yt_dlp.YoutubeDL, FFmpegPostProcessor)
    with suppress(ImportError, AttributeError):
        from yt_dlp.postprocessor.ffmpeg import FFmpegEmbedSubtitlePP, FFmpegSubtitlesConvertorPP

        leave_out_unreadable(FFmpegEmbedSubtitlePP, READABLE)
        leave_out_unreadable(FFmpegSubtitlesConvertorPP, READABLE + FOR_TV)
        move_converted(FFmpegSubtitlesConvertorPP)
    with suppress(ImportError, AttributeError):
        from yt_dlp.postprocessor.ffmpeg import FFmpegSplitChaptersPP

        make_songs(yt_dlp.YoutubeDL, FFmpegSplitChaptersPP)
    with suppress(ImportError, AttributeError):
        from yt_dlp.downloader.external import Aria2cFD
        from yt_dlp.downloader.http import HttpFD

        leave_out_streams(Aria2cFD, HttpFD)
    with suppress(ImportError, AttributeError):
        from yt_dlp.downloader.fragment import FragmentFD
        from yt_dlp.downloader.hls import HlsFD

        known = is_known(FragmentFD)
        trust_only_sizes(FragmentFD)
        if known:
            note_sizes(FragmentFD)
            read_whole_lists(HlsFD)
    with suppress(AttributeError):
        keep_saved_files(yt_dlp.YoutubeDL)
    with suppress(AttributeError):
        limit_names(yt_dlp.utils.DEFAULT_OUTTMPL)
    with suppress(AttributeError):
        keep_limits(yt_dlp.YoutubeDL)
    with suppress(AttributeError):
        widen_signs(yt_dlp.YoutubeDL)
    use_shell(subprocess.Popen, '/system/bin/sh')
    refuse_bypass(subprocess.Popen)
    yt_dlp.main()
