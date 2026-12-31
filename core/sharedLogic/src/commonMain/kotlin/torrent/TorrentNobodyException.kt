package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import okio.IOException

/** Nobody sent anything of the file for a while. */
public class TorrentNobodyException : IOException("Nobody is sharing this now")
