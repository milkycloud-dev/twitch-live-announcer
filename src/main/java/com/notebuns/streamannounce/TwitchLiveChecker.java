/*
 * © 2026 milkydev.xyz · Inflexus.world · All Rights Reserved in original contributions.
 * No unauthorised copying, decompilation, reverse engineering, derivatives or AI/LLM
 * scraping and adaptation. Prior grants, upstream rights and legal exceptions apply.
 * https://inflexus.world/abuse
 */
package com.notebuns.streamannounce;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asks Twitch who is live.
 *
 * helix:  the official Helix API with an app access token (client credentials flow);
 *         one request for all streamers.
 * decapi: the public decapi.me uptime endpoint, no keys, one request per streamer.
 * auto:   helix when client-id and client-secret are set, decapi otherwise.
 */
final class TwitchLiveChecker {

    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern EXPIRES_IN = Pattern.compile("\"expires_in\"\\s*:\\s*(\\d+)");
    private static final Pattern USER_LOGIN = Pattern.compile("\"user_login\"\\s*:\\s*\"([^\"]+)\"");

    private final Logger log;
    private final String mode;
    private final String clientId;
    private final String clientSecret;
    private final int timeoutMs;
    private String appAccessToken;
    private long tokenExpiresAtMs;

    TwitchLiveChecker(Logger log, String mode, String clientId, String clientSecret, int timeoutMs) {
        this.log = log;
        this.mode = mode == null ? "auto" : mode.toLowerCase(Locale.ROOT);
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.timeoutMs = Math.max(2000, timeoutMs);
    }

    boolean canUseHelix() {
        return !clientId.isEmpty() && !clientSecret.isEmpty();
    }

    String effectiveMode() {
        if ("auto".equals(mode)) {
            return canUseHelix() ? "helix" : "decapi";
        }
        return mode;
    }

    Map<String, Boolean> checkLive(Collection<StreamerEntry> streamers) throws Exception {
        Map<String, Boolean> result = new HashMap<>();
        for (StreamerEntry streamer : streamers) {
            result.put(streamer.id, false);
        }
        if (streamers.isEmpty()) {
            return result;
        }
        if ("helix".equals(effectiveMode())) {
            if (!canUseHelix()) {
                throw new IllegalStateException("Helix mode requires twitch.client-id and twitch.client-secret");
            }
            return checkHelix(streamers);
        }
        return checkDecapi(streamers);
    }

    /** decapi answers with a plain text uptime, or a sentence saying the channel is offline. */
    private Map<String, Boolean> checkDecapi(Collection<StreamerEntry> streamers) throws Exception {
        Map<String, Boolean> result = new HashMap<>();
        for (StreamerEntry streamer : streamers) {
            String body = httpGet("https://decapi.me/twitch/uptime/" + urlEncode(streamer.twitchLogin));
            String lower = body.toLowerCase(Locale.ROOT);
            boolean live = !lower.contains("is offline") && !lower.contains("not found") && !lower.contains("error") && !body.isBlank();
            result.put(streamer.id, live);
        }
        return result;
    }

    private Map<String, Boolean> checkHelix(Collection<StreamerEntry> streamers) throws Exception {
        ensureToken();
        StringBuilder query = new StringBuilder();
        for (StreamerEntry streamer : streamers) {
            if (!query.isEmpty()) {
                query.append('&');
            }
            query.append("user_login=").append(urlEncode(streamer.twitchLogin));
        }
        String body = httpGetAuth("https://api.twitch.tv/helix/streams?" + query);
        Map<String, Boolean> result = new HashMap<>();
        for (StreamerEntry streamer : streamers) {
            result.put(streamer.id, false);
        }
        Matcher logins = USER_LOGIN.matcher(body);
        while (logins.find()) {
            String login = logins.group(1);
            for (StreamerEntry streamer : streamers) {
                if (streamer.twitchLogin.equalsIgnoreCase(login)) {
                    result.put(streamer.id, true);
                }
            }
        }
        return result;
    }

    /** App access token, refreshed a minute before it expires. */
    private synchronized void ensureToken() throws Exception {
        long now = System.currentTimeMillis();
        if (appAccessToken != null && now < tokenExpiresAtMs - 60_000L) {
            return;
        }
        String url = "https://id.twitch.tv/oauth2/token?client_id=" + urlEncode(clientId)
                + "&client_secret=" + urlEncode(clientSecret)
                + "&grant_type=client_credentials";
        String body = httpPost(url);
        Matcher token = ACCESS_TOKEN.matcher(body);
        if (!token.find()) {
            throw new IllegalStateException("Twitch token response missing access_token: " + body);
        }
        appAccessToken = token.group(1);
        Matcher expires = EXPIRES_IN.matcher(body);
        int seconds = expires.find() ? Integer.parseInt(expires.group(1)) : 3600;
        tokenExpiresAtMs = now + (long) seconds * 1000L;
        log.info("Twitch Helix app token refreshed.");
    }

    private String httpGet(String url) throws Exception {
        return read(open(url, "GET"));
    }

    private String httpGetAuth(String url) throws Exception {
        HttpURLConnection connection = open(url, "GET");
        connection.setRequestProperty("Client-ID", clientId);
        connection.setRequestProperty("Authorization", "Bearer " + appAccessToken);
        return read(connection);
    }

    private String httpPost(String url) throws Exception {
        HttpURLConnection connection = open(url, "POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        connection.setRequestProperty("Content-Length", "0");
        try (OutputStream out = connection.getOutputStream()) {
            out.write(new byte[0]);
        }
        return read(connection);
    }

    private HttpURLConnection open(String url, String method) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(timeoutMs);
        connection.setReadTimeout(timeoutMs);
        connection.setRequestProperty("User-Agent", "StreamAnnounce/1.0 (Minecraft)");
        connection.setRequestProperty("Accept", "application/json, text/plain;q=0.9,*/*;q=0.8");
        return connection;
    }

    private static String read(HttpURLConnection connection) throws Exception {
        int code = connection.getResponseCode();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
                code >= 400 && connection.getErrorStream() != null ? connection.getErrorStream() : connection.getInputStream(),
                StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (!out.isEmpty()) {
                out.append('\n');
            }
            out.append(line);
        }
        reader.close();
        if (code >= 400) {
            throw new IllegalStateException("HTTP " + code + ": " + out);
        }
        return out.toString().trim();
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
