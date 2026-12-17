package com.hana.boombox;

import com.hana.boombox.audio.AudioManager;
import com.hana.boombox.commands.*;
import com.hana.boombox.config.BoomboxConfig;
import com.hana.boombox.data.PlayerSettingsStore;
import com.hana.boombox.data.PlaylistStore;
import com.hana.boombox.gui.BoomboxMenu;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.integration.ZoneGuard;
import com.hana.boombox.listeners.PlayerConnectionListener;
import com.hana.boombox.lyrics.LyricsService;
import com.hana.boombox.util.Tasks;
import com.hana.boombox.voice.VoiceChatIntegration;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.TimeUnit;

public class HanaBoombox extends JavaPlugin {

    private static HanaBoombox instance;

    private Tasks tasks;
    private BoomboxConfig boomboxConfig;
    private PlayerSettingsStore settings;
    private PlaylistStore playlists;
    private Lang lang;
    private ZoneGuard zones;
    private LyricsService lyrics;
    private VoiceChatIntegration voiceChatIntegration;
    private AudioManager audioManager;
    private BoomboxMenu menu;
    private PlayCommand playCommand;
    private boolean placeholderApiHooked;
    private ScheduledTask autosaveTask;

    @Override
    public void onLoad() {
        instance = this;
        // WorldGuard รับลงทะเบียน flag ได้เฉพาะช่วง onLoad
        this.zones = new ZoneGuard(this);
        this.zones.registerFlags();
    }

    @Override
    public void onEnable() {
        migrateDataFolder();
        this.tasks = new Tasks(this);

        this.boomboxConfig = new BoomboxConfig(this);
        this.boomboxConfig.load();

        this.settings = new PlayerSettingsStore(getDataFolder(), getLogger());
        this.settings.load();
        this.playlists = new PlaylistStore(getDataFolder(), getLogger());

        this.lang = new Lang(this, settings);
        this.lang.load(boomboxConfig.getDefaultLanguage(), boomboxConfig.isDetectClientLanguage());

        this.lyrics = new LyricsService(getPluginMeta().getVersion(), getLogger());
        this.lyrics.setEnabled(boomboxConfig.isLyricsEnabled());

        this.voiceChatIntegration = new VoiceChatIntegration(this);
        this.voiceChatIntegration.register();

        this.audioManager = new AudioManager(this);
        this.menu = new BoomboxMenu(this);

        registerCommands();
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(menu, this);

        hookPlaceholderApi();
        removeLeftoverNametags();

        // บันทึกค่าตั้งผู้เล่นที่เปลี่ยนแปลงทุก 30 วินาที (นอกเธรดหลัก)
        this.autosaveTask = tasks.asyncTimer(settings::saveIfDirty, 30, 30, TimeUnit.SECONDS);

        getLogger().info("Boombox " + getPluginMeta().getVersion() + " enabled"
                + " | language=" + lang.getDefaultLanguage()
                + " | voicechat=" + voiceChatIntegration.isAvailable()
                + " | folia=" + Tasks.isFolia()
                + " | placeholderapi=" + placeholderApiHooked
                + " | worldguard=" + zones.isWorldGuardHooked());
    }

    /** ปลั๊กอินเคยชื่อ HanaBoombox: ย้าย config, ค่าผู้เล่น และเพลย์ลิสต์เดิมมาโฟลเดอร์ใหม่ */
    private void migrateDataFolder() {
        java.io.File target = getDataFolder();
        java.io.File legacy = new java.io.File(target.getAbsoluteFile().getParentFile(), "HanaBoombox");
        if (!legacy.isDirectory()) return;
        String[] existing = target.list();
        if (existing != null && existing.length > 0) return;
        try {
            if (target.exists()) java.nio.file.Files.delete(target.toPath());
            java.nio.file.Files.move(legacy.toPath(), target.toPath());
            getLogger().info("Moved data folder plugins/HanaBoombox to plugins/" + target.getName());
        } catch (java.io.IOException e) {
            getLogger().severe("Could not move plugins/HanaBoombox to plugins/" + target.getName()
                    + ". Rename the folder manually: " + e);
        }
    }

    private void registerCommands() {
        this.playCommand = new PlayCommand(this);
        register("play", playCommand);
        register("stopsong", new StopSongCommand(this));
        register("pause", new PauseCommand(this));
        register("skip", new SkipCommand(this));
        register("queue", new QueueCommand(this));
        register("shuffle", new ShuffleCommand(this));
        register("loop", new LoopCommand(this));
        register("volume", new VolumeCommand(this));
        register("distancesong", new DistanceCommand(this));
        register("nowplaying", new NowPlayingCommand(this));
        register("seek", new SeekCommand(this));
        register("bsearch", new SearchCommand(this));
        register("bbmute", new MuteCommand(this));
        register("lyrics", new LyricsCommand(this));
        register("playlist", new PlaylistCommand(this));
        register("boomboxinfo", new BoomboxCommand(this));
        register("bblock", new LockCommand(this));
    }

    private void register(String name, AbstractCommand executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Command '" + name + "' is missing from plugin.yml");
            return;
        }
        cmd.setExecutor(executor);
        cmd.setTabCompleter(executor);
    }

    private void hookPlaceholderApi() {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) return;
        try {
            placeholderApiHooked = new com.hana.boombox.integration.BoomboxPlaceholders(this).register();
        } catch (Throwable t) {
            getLogger().warning("PlaceholderAPI hook failed: " + t.getMessage());
        }
    }

    private void removeLeftoverNametags() {
        // ป้ายที่ค้างจากการปิดเซิร์ฟเวอร์ผิดปกติ (setPersistent(false) กันได้เกือบทั้งหมดอยู่แล้ว)
        if (Tasks.isFolia()) return; // Folia ไม่อนุญาตให้วนดู entity ข้าม region จากเธรดนี้
        for (org.bukkit.World world : getServer().getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (display.getScoreboardTags().contains("hanaboombox_nametag")) display.remove();
            }
        }
    }

    /** /boombox reload: โหลด config และไฟล์ภาษาใหม่ */
    public void reloadAll() {
        boomboxConfig.load();
        lang.load(boomboxConfig.getDefaultLanguage(), boomboxConfig.isDetectClientLanguage());
        lyrics.setEnabled(boomboxConfig.isLyricsEnabled());
    }

    @Override
    public void onDisable() {
        if (autosaveTask != null) autosaveTask.cancel();
        if (audioManager != null) audioManager.shutdown();
        if (settings != null) settings.saveIfDirty();
        removeLeftoverNametags();
        if (tasks != null) tasks.cancelAll();
        getLogger().info("Boombox disabled.");
    }

    public static HanaBoombox getInstance() { return instance; }
    public Tasks getTasks() { return tasks; }
    public BoomboxConfig getBoomboxConfig() { return boomboxConfig; }
    public PlayerSettingsStore getSettings() { return settings; }
    public PlaylistStore getPlaylists() { return playlists; }
    public Lang getLang() { return lang; }
    public ZoneGuard getZones() { return zones; }
    public LyricsService getLyrics() { return lyrics; }
    public VoiceChatIntegration getVoiceChatIntegration() { return voiceChatIntegration; }
    public AudioManager getAudioManager() { return audioManager; }
    public BoomboxMenu getMenu() { return menu; }
    public PlayCommand getPlayCommand() { return playCommand; }
    public boolean isPlaceholderApiHooked() { return placeholderApiHooked; }
}
