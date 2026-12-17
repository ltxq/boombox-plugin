package com.hana.boombox;

import com.hana.boombox.audio.AudioManager;
import com.hana.boombox.commands.*;
import com.hana.boombox.config.BoomboxConfig;
import com.hana.boombox.listeners.PlayerConnectionListener;
import com.hana.boombox.voice.VoiceChatIntegration;
import org.bukkit.plugin.java.JavaPlugin;

public class HanaBoombox extends JavaPlugin {

    private static HanaBoombox instance;
    private BoomboxConfig boomboxConfig;
    private VoiceChatIntegration voiceChatIntegration;
    private AudioManager audioManager;

    @Override
    public void onEnable() {
        instance = this;

        // 1. Load Configuration
        this.boomboxConfig = new BoomboxConfig(this);
        this.boomboxConfig.load();

        // 2. Initialize Simple Voice Chat Integration
        this.voiceChatIntegration = new VoiceChatIntegration(this);
        this.voiceChatIntegration.register();

        // 3. Initialize Audio Engine (Lavaplayer)
        this.audioManager = new AudioManager(this);

        // 4. Register Commands
        registerCommands();

        // 5. Register Event Listeners
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);

        // 6. Clean up any leftover nametag entities from previous crash or reload
        for (org.bukkit.World world : getServer().getWorlds()) {
            for (org.bukkit.entity.TextDisplay display : world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class)) {
                if (display.getScoreboardTags().contains("hanaboombox_nametag")) {
                    display.remove();
                }
            }
        }

        getLogger().info("================================================");
        getLogger().info(" HanaBoombox 1.21.11 successfully enabled!");
        getLogger().info(" Max hearing radius: " + boomboxConfig.getMaxRadius() + " blocks");
        getLogger().info(" Simple Voice Chat hooked: " + voiceChatIntegration.isAvailable());
        getLogger().info("================================================");
    }

    private void registerCommands() {
        PlayCommand playCommand = new PlayCommand(this);
        if (getCommand("play") != null) {
            getCommand("play").setExecutor(playCommand);
            getCommand("play").setTabCompleter(playCommand);
        }

        if (getCommand("stopsong") != null) {
            getCommand("stopsong").setExecutor(new StopSongCommand(this));
        }

        DistanceCommand distanceCommand = new DistanceCommand(this);
        if (getCommand("distancesong") != null) {
            getCommand("distancesong").setExecutor(distanceCommand);
            getCommand("distancesong").setTabCompleter(distanceCommand);
        } else if (getCommand("distance") != null) {
            getCommand("distance").setExecutor(distanceCommand);
            getCommand("distance").setTabCompleter(distanceCommand);
        }

        if (getCommand("pause") != null) {
            getCommand("pause").setExecutor(new PauseCommand(this));
        }

        InfoCommand infoCommand = new InfoCommand(this);
        if (getCommand("boomboxinfo") != null) {
            getCommand("boomboxinfo").setExecutor(infoCommand);
            getCommand("boomboxinfo").setTabCompleter(infoCommand);
        } else if (getCommand("info") != null) {
            getCommand("info").setExecutor(infoCommand);
            getCommand("info").setTabCompleter(infoCommand);
        }

        if (getCommand("bblock") != null) {
            getCommand("bblock").setExecutor(infoCommand);
            getCommand("bblock").setTabCompleter(infoCommand);
        }

        if (getCommand("queue") != null) {
            getCommand("queue").setExecutor(new QueueCommand(this));
        }

        if (getCommand("shuffle") != null) {
            getCommand("shuffle").setExecutor(new ShuffleCommand(this));
        }

        if (getCommand("skip") != null) {
            getCommand("skip").setExecutor(new SkipCommand(this));
        }

        LoopCommand loopCommand = new LoopCommand(this);
        if (getCommand("loop") != null) {
            getCommand("loop").setExecutor(loopCommand);
            getCommand("loop").setTabCompleter(loopCommand);
        }

        VolumeCommand volumeCommand = new VolumeCommand(this);
        if (getCommand("volume") != null) {
            getCommand("volume").setExecutor(volumeCommand);
            getCommand("volume").setTabCompleter(volumeCommand);
        }
    }

    @Override
    public void onDisable() {
        if (audioManager != null) {
            audioManager.shutdown();
        }
        for (org.bukkit.World world : getServer().getWorlds()) {
            for (org.bukkit.entity.TextDisplay display : world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class)) {
                if (display.getScoreboardTags().contains("hanaboombox_nametag")) {
                    display.remove();
                }
            }
        }
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("HanaBoombox has been safely disabled.");
    }

    public static HanaBoombox getInstance() {
        return instance;
    }

    public BoomboxConfig getBoomboxConfig() {
        return boomboxConfig;
    }

    public VoiceChatIntegration getVoiceChatIntegration() {
        return voiceChatIntegration;
    }

    public AudioManager getAudioManager() {
        return audioManager;
    }
}
