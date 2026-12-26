/*
 * © 2026 milkydev.xyz · Inflexus.world · All Rights Reserved in original contributions.
 * No unauthorised copying, decompilation, reverse engineering, derivatives or AI/LLM
 * scraping and adaptation. Prior grants, upstream rights and legal exceptions apply.
 * https://inflexus.world/abuse
 */
package com.notebuns.streamannounce;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Announces live Twitch streamers in the game chat with clickable links.
 *
 * Two timers: an async one polls Twitch every check-interval-seconds and remembers who
 * is live, a main-thread one repeats the announcement every announce-interval-seconds
 * while somebody is still live. A streamer who has just gone live is announced right
 * after the check that noticed it.
 *
 * Source reconstructed from the 1.0.0 release jar.
 */
@InflexusProprietary
public final class StreamAnnounce extends JavaPlugin {
    // Inflexus provenance for this entry point only. Keep upstream attribution intact.
    private static final String INFLEXUS_ORIGIN = "inflexus_ec506e52e33f7e7d511929da";

    private final AtomicBoolean checking = new AtomicBoolean(false);
    /** Live state from the last check, by streamer id. */
    private final Map<String, Boolean> lastLive = new HashMap<>();
    private List<StreamerEntry> streamers = Collections.emptyList();
    private TwitchLiveChecker checker;
    private MessageBuilder messages;
    private BukkitTask checkTask;
    private BukkitTask announceTask;
    private int checkIntervalSec = 90;
    private int announceIntervalSec = 300;
    private boolean onlyWhenPlayersOnline = true;
    private boolean announceOnWentLive = true;
    private long lastAnnounceAtMs;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadAll();
        StreamAnnounceCommand command = new StreamAnnounceCommand(this);
        if (getCommand("streamannounce") != null) {
            getCommand("streamannounce").setExecutor(command);
            getCommand("streamannounce").setTabCompleter(command);
        }
        getLogger().info("StreamAnnounce enabled. Streamers: " + streamers.size()
                + ", check every " + checkIntervalSec + "s, announce every " + announceIntervalSec
                + "s, mode=" + (checker != null ? checker.effectiveMode() : "?"));
    }

    @Override
    public void onDisable() {
        cancelTasks();
    }

    void reloadAll() {
        reloadConfig();
        FileConfiguration config = getConfig();
        checkIntervalSec = Math.max(30, config.getInt("check-interval-seconds", 90));
        announceIntervalSec = Math.max(30, config.getInt("announce-interval-seconds", 300));
        onlyWhenPlayersOnline = config.getBoolean("announce-only-when-players-online", true);
        announceOnWentLive = config.getBoolean("announce-on-went-live", true);

        ConfigurationSection m = config.getConfigurationSection("messages");
        NamedTextColor clickColor = MessageBuilder.parseColor(m != null ? m.getString("click-color") : null, NamedTextColor.LIGHT_PURPLE);
        messages = new MessageBuilder(
                m != null ? m.getString("prefix", "&5✦ &r") : "&5✦ &r",
                m != null ? m.getString("single", "%name% стримит тут %click%") : "%name% стримит тут %click%",
                m != null ? m.getString("multiple", "%names% стримят! %click%") : "%names% стримят! %click%",
                m != null ? m.getString("names-join", " и ") : " и ",
                m != null ? m.getString("click-single", "ТЫК!") : "ТЫК!",
                m != null ? m.getString("click-multiple", "Нажми чтобы перейти на твич!") : "Нажми чтобы перейти на твич!",
                clickColor,
                m == null || m.getBoolean("click-bold", true),
                m == null || m.getBoolean("click-underline", true),
                m != null ? m.getString("hover-url", "%url%") : "%url%",
                m != null ? m.getString("hover-multi", "Стримы:%urls%") : "Стримы:%urls%");

        List<StreamerEntry> loaded = new ArrayList<>();
        for (Map<?, ?> raw : config.getMapList("streamers")) {
            Object idValue = raw.get("id");
            Object loginValue = raw.get("twitch-login");
            if (idValue == null && loginValue == null) {
                continue;
            }
            String id = String.valueOf(idValue != null ? idValue : loginValue).trim();
            String login = String.valueOf(loginValue != null ? loginValue : id).trim().toLowerCase();
            String display = raw.get("display-name") != null ? String.valueOf(raw.get("display-name")) : id;
            String url = raw.get("url") != null ? String.valueOf(raw.get("url")) : "https://www.twitch.tv/" + login;
            boolean enabled = raw.get("enabled") == null || Boolean.parseBoolean(String.valueOf(raw.get("enabled")));
            if (enabled && !id.isEmpty() && !login.isEmpty()) {
                loaded.add(new StreamerEntry(id, display, login, url, true));
            }
        }
        streamers = Collections.unmodifiableList(loaded);

        ConfigurationSection twitch = config.getConfigurationSection("twitch");
        checker = new TwitchLiveChecker(
                getLogger(),
                twitch != null ? twitch.getString("mode", "auto") : "auto",
                twitch != null ? twitch.getString("client-id", "") : "",
                twitch != null ? twitch.getString("client-secret", "") : "",
                twitch != null ? twitch.getInt("timeout-ms", 8000) : 8000);

        lastLive.keySet().retainAll(streamers.stream().map(s -> s.id).toList());
        restartTasks();
    }

    private void cancelTasks() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        if (announceTask != null) {
            announceTask.cancel();
            announceTask = null;
        }
    }

    private void restartTasks() {
        cancelTasks();
        long checkTicks = (long) checkIntervalSec * 20L;
        long announceTicks = (long) announceIntervalSec * 20L;
        checkTask = Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::runCheckSafe, 100L, checkTicks);
        announceTask = Bukkit.getScheduler().runTaskTimer(this, this::runAnnounceTick, announceTicks, announceTicks);
    }

    private void runCheckSafe() {
        try {
            runCheck(false, null);
        } catch (Throwable failure) {
            getLogger().warning("Twitch check failed: " + failure.getMessage());
        }
    }

    void forceCheck(CommandSender sender) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                runCheck(true, sender);
            } catch (Throwable failure) {
                Bukkit.getScheduler().runTask(this, () -> sender.sendMessage("§cОшибка проверки: §f" + failure.getMessage()));
            }
        });
    }

    /**
     * Runs on an async thread. Network calls happen here; everything that touches
     * players or chat is handed back to the main thread.
     */
    private void runCheck(boolean force, CommandSender reportTo) throws Exception {
        if (!checking.compareAndSet(false, true)) {
            if (reportTo != null) {
                Bukkit.getScheduler().runTask(this, () -> reportTo.sendMessage("§eПроверка уже идёт..."));
            }
            return;
        }
        try {
            if (streamers.isEmpty()) {
                if (reportTo != null) {
                    Bukkit.getScheduler().runTask(this, () -> reportTo.sendMessage("§eСписок стримеров пуст."));
                }
                return;
            }
            Map<String, Boolean> live = checker.checkLive(streamers);
            List<StreamerEntry> liveNow = MessageBuilder.filterLive(streamers, live);
            boolean someoneWentLive = false;
            for (StreamerEntry streamer : streamers) {
                boolean isLive = Boolean.TRUE.equals(live.get(streamer.id));
                Boolean wasLive = lastLive.get(streamer.id);
                if (isLive && (wasLive == null || !wasLive)) {
                    someoneWentLive = true;
                }
                lastLive.put(streamer.id, isLive);
            }
            boolean announce = force || announceOnWentLive && someoneWentLive && !liveNow.isEmpty();
            Bukkit.getScheduler().runTask(this, () -> {
                if (reportTo != null) {
                    if (liveNow.isEmpty()) {
                        reportTo.sendMessage("§7Сейчас никто из списка не стримит.");
                    } else {
                        String names = liveNow.stream().map(s -> s.displayName).reduce((a, b) -> a + ", " + b).orElse("");
                        reportTo.sendMessage("§aВ эфире: §f" + names);
                    }
                }
                if (announce && !liveNow.isEmpty()) {
                    announceNow(liveNow);
                }
            });
        } finally {
            checking.set(false);
        }
    }

    /** Periodic repeat while somebody is live; skipped if an announcement went out recently. */
    private void runAnnounceTick() {
        if (onlyWhenPlayersOnline && Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        List<StreamerEntry> live = currentLiveSnapshot();
        if (live.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAnnounceAtMs >= (long) announceIntervalSec * 1000L / 2L) {
            announceNow(live);
        }
    }

    private List<StreamerEntry> currentLiveSnapshot() {
        List<StreamerEntry> live = new ArrayList<>();
        for (StreamerEntry streamer : streamers) {
            if (Boolean.TRUE.equals(lastLive.get(streamer.id))) {
                live.add(streamer);
            }
        }
        return live;
    }

    private void announceNow(List<StreamerEntry> live) {
        if (onlyWhenPlayersOnline && Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        Component message = messages.build(live);
        messages.broadcast(message);
        lastAnnounceAtMs = System.currentTimeMillis();
        getLogger().info("Announced live: " + live.stream().map(s -> s.displayName).toList());
    }

    void sendStatus(CommandSender sender) {
        sender.sendMessage("§d§lStreamAnnounce §7status");
        sender.sendMessage("§7Mode: §f" + checker.effectiveMode() + " §8| §7check: §f" + checkIntervalSec
                + "s §8| §7announce: §f" + announceIntervalSec + "s");
        for (StreamerEntry streamer : streamers) {
            boolean live = Boolean.TRUE.equals(lastLive.get(streamer.id));
            sender.sendMessage((live ? "§a● " : "§8○ ") + "§f" + streamer.displayName
                    + " §7(" + streamer.twitchLogin + ") §8| §f" + streamer.url);
        }
        if (streamers.isEmpty()) {
            sender.sendMessage("§eСтримеры не настроены в config.yml");
        }
    }

    List<StreamerEntry> getStreamers() {
        return streamers;
    }
}
