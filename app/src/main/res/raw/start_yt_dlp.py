"""Starts yt-dlp, and makes sure that it goes on with a video where it has stopped.

    python3 start_yt_dlp.py <file of yt-dlp> <arguments for yt-dlp>

Many websites hand out a video in hundreds of fragments. yt-dlp loads several of them at once, adds
one after the other to the unfinished file, and notes how many are in there. That number is wrong if
another connection gets done at the same moment, because all of them count with one variable. When
the download stops then, the next attempt leaves out some seconds of the video or has them twice,
and nobody hears about it.

So this notes the size of the file as well. The next attempt cuts the file to that size, and without
one it begins anew.
"""

import hashlib
import inspect
import json
import os
import sys
from contextlib import suppress

# What belongs to the count, as it is in downloader/fragment.py of yt-dlp 2026.12.12. If somebody
# has changed it, yt-dlp counts by itself. It notes no size, so stopped videos begin anew.
KNOWN = {
    '_append_fragment': 'e4020c0642145633',
    '_download_fragment': 'ef3b2dd6bec63cb6',
    '_prepare_frag_download': '530db9740527c187',
    '_read_ytdl_file': 'deaffc294d8f30af',
    'download_and_append_fragments': '26944c02279db7d5',
}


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


if __name__ == '__main__':
    del sys.argv[0]
    sys.path[0] = sys.argv[0]
    import yt_dlp

    # A video that does not go on is better than a yt-dlp that does not start.
    with suppress(ImportError, AttributeError):
        from yt_dlp.downloader.fragment import FragmentFD
        from yt_dlp.downloader.hls import HlsFD

        known = is_known(FragmentFD)
        trust_only_sizes(FragmentFD)
        if known:
            note_sizes(FragmentFD)
            read_whole_lists(HlsFD)
    yt_dlp.main()
