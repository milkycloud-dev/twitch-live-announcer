/*
 * © 2026 milkydev.xyz · Inflexus.world · All Rights Reserved in original contributions.
 * No unauthorised copying, decompilation, reverse engineering, derivatives or AI/LLM
 * scraping and adaptation. Prior grants, upstream rights and legal exceptions apply.
 * https://inflexus.world/abuse
 */
package com.notebuns.streamannounce;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Builds the chat line from the templates in config.yml.
 *
 * Placeholders: %name% (one streamer), %names% (all live streamers, each clickable,
 * joined with names-join) and %click% (the coloured button that opens the stream).
 * Plain text may use &amp; colour codes.
 */
final class MessageBuilder {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final String prefix;
    private final String singleTemplate;
    private final String multipleTemplate;
    private final String namesJoin;
    private final String clickSingle;
    private final String clickMultiple;
    private final NamedTextColor clickColor;
    private final boolean clickBold;
    private final boolean clickUnderline;
    private final String hoverUrl;
    private final String hoverMulti;

    MessageBuilder(String prefix, String singleTemplate, String multipleTemplate, String namesJoin,
                   String clickSingle, String clickMultiple, NamedTextColor clickColor,
                   boolean clickBold, boolean clickUnderline, String hoverUrl, String hoverMulti) {
        this.prefix = prefix == null ? "" : prefix;
        this.singleTemplate = singleTemplate;
        this.multipleTemplate = multipleTemplate;
        this.namesJoin = namesJoin == null ? " и " : namesJoin;
        this.clickSingle = clickSingle;
        this.clickMultiple = clickMultiple;
        this.clickColor = clickColor;
        this.clickBold = clickBold;
        this.clickUnderline = clickUnderline;
        this.hoverUrl = hoverUrl;
        this.hoverMulti = hoverMulti;
    }

    /** Adventure colour names first, then a few common spellings. */
    static NamedTextColor parseColor(String value, NamedTextColor fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        NamedTextColor named = NamedTextColor.NAMES.value(value.trim().toLowerCase(Locale.ROOT).replace('_', ' '));
        if (named != null) {
            return named;
        }
        String key = value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return switch (key) {
            case "light_purple", "lightpurple", "pink" -> NamedTextColor.LIGHT_PURPLE;
            case "dark_purple", "darkpurple", "purple" -> NamedTextColor.DARK_PURPLE;
            case "aqua", "cyan" -> NamedTextColor.AQUA;
            case "gold" -> NamedTextColor.GOLD;
            case "yellow" -> NamedTextColor.YELLOW;
            case "green" -> NamedTextColor.GREEN;
            case "red" -> NamedTextColor.RED;
            case "blue" -> NamedTextColor.BLUE;
            case "gray", "grey" -> NamedTextColor.GRAY;
            case "white" -> NamedTextColor.WHITE;
            default -> fallback;
        };
    }

    Component build(List<StreamerEntry> live) {
        if (live == null || live.isEmpty()) {
            return Component.empty();
        }
        Component body = live.size() == 1 ? buildSingle(live.get(0)) : buildMultiple(live);
        return prefix.isEmpty() ? body : LEGACY.deserialize(prefix).append(body);
    }

    private Component buildSingle(StreamerEntry streamer) {
        Component click = styledClick(clickSingle, streamer.url, hoverFor(streamer.url));
        return applyTemplate(singleTemplate, streamer.displayName, null, click, streamer);
    }

    /** The shared button opens the first stream; its tooltip lists all of them. */
    private Component buildMultiple(List<StreamerEntry> live) {
        Component names = buildNames(live);
        String urls = buildUrlsHover(live);
        Component click = styledClick(clickMultiple, live.get(0).url, hoverMulti.replace("%urls%", urls));
        return applyTemplate(multipleTemplate, null, names, click, live.get(0));
    }

    private Component buildNames(List<StreamerEntry> live) {
        TextComponent.Builder builder = Component.text();
        for (int i = 0; i < live.size(); i++) {
            if (i > 0) {
                builder.append(LEGACY.deserialize(namesJoin));
            }
            StreamerEntry streamer = live.get(i);
            builder.append(styledClick(streamer.displayName, streamer.url, hoverFor(streamer.url)));
        }
        return builder.build();
    }

    private String buildUrlsHover(List<StreamerEntry> live) {
        StringBuilder out = new StringBuilder();
        for (StreamerEntry streamer : live) {
            out.append('\n').append(streamer.displayName).append(": ").append(streamer.url);
        }
        return out.toString();
    }

    private String hoverFor(String url) {
        return hoverUrl.replace("%url%", url);
    }

    private Component styledClick(String text, String url, String hover) {
        TextComponent.Builder builder = Component.text().content(text).color(clickColor);
        if (clickBold) {
            builder.decorate(TextDecoration.BOLD);
        }
        if (clickUnderline) {
            builder.decorate(TextDecoration.UNDERLINED);
        }
        return builder.clickEvent(ClickEvent.openUrl(url)).hoverEvent(HoverEvent.showText(Component.text(hover))).build();
    }

    private Component applyTemplate(String template, String name, Component names, Component click, StreamerEntry first) {
        String text = template == null ? "%click%" : template;
        TextComponent.Builder builder = Component.text();
        int pos = 0;
        while (pos < text.length()) {
            int atName = text.indexOf("%name%", pos);
            int atNames = text.indexOf("%names%", pos);
            int atClick = text.indexOf("%click%", pos);
            int next = minPositive(atName, atNames, atClick);
            if (next < 0) {
                builder.append(plain(text.substring(pos)));
                break;
            }
            if (next > pos) {
                builder.append(plain(text.substring(pos, next)));
            }
            if (next == atName) {
                builder.append(plain(name != null ? name : first.displayName));
                pos = next + "%name%".length();
            } else if (next == atNames) {
                builder.append(names != null ? names : plain(""));
                pos = next + "%names%".length();
            } else {
                builder.append(click);
                pos = next + "%click%".length();
            }
        }
        return builder.build();
    }

    private static Component plain(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        if (text.indexOf('&') < 0 && text.indexOf('§') < 0) {
            return Component.text(text);
        }
        return LEGACY.deserialize(text.replace('§', '&'));
    }

    private static int minPositive(int a, int b, int c) {
        int min = -1;
        if (a >= 0) {
            min = a;
        }
        if (b >= 0 && (min < 0 || b < min)) {
            min = b;
        }
        if (c >= 0 && (min < 0 || c < min)) {
            min = c;
        }
        return min;
    }

    void broadcast(Component message) {
        if (message == null || Component.empty().equals(message)) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            Audience.audience(new Audience[]{player}).sendMessage(message);
        }
    }

    static List<StreamerEntry> filterLive(List<StreamerEntry> streamers, Map<String, Boolean> live) {
        List<StreamerEntry> out = new ArrayList<>();
        for (StreamerEntry streamer : streamers) {
            if (Boolean.TRUE.equals(live.get(streamer.id))) {
                out.add(streamer);
            }
        }
        return out;
    }
}
