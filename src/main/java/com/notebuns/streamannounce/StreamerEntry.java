package com.notebuns.streamannounce;

/** One streamer from config.yml. */
final class StreamerEntry {
    final String id;
    final String displayName;
    final String twitchLogin;
    final String url;
    final boolean enabled;

    StreamerEntry(String id, String displayName, String twitchLogin, String url, boolean enabled) {
        this.id = id;
        this.displayName = displayName;
        this.twitchLogin = twitchLogin;
        this.url = url;
        this.enabled = enabled;
    }
}
