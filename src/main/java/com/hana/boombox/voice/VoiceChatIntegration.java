package com.hana.boombox.voice;

import com.hana.boombox.HanaBoombox;
import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.VolumeCategory;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import org.bukkit.Bukkit;

public class VoiceChatIntegration implements VoicechatPlugin {

    public static final String PLUGIN_ID = "hanaboombox";
    private final HanaBoombox plugin;
    private VoicechatServerApi serverApi;

    public VoiceChatIntegration(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BukkitVoicechatService service = Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (service != null) {
            service.registerPlugin(this);
            plugin.getLogger().info("Successfully hooked into Simple Voice Chat API.");
        } else {
            plugin.getLogger().warning("Simple Voice Chat service not found! Audio features will wait until SVC is ready.");
        }
    }

    @Override
    public String getPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        if (api instanceof VoicechatServerApi server) {
            this.serverApi = server;
            plugin.getLogger().info("Simple Voice Chat Server API initialized for Boombox.");
        }
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> {
            this.serverApi = event.getVoicechat();
            try {
                VolumeCategory category = serverApi.volumeCategoryBuilder()
                        .setId(VoiceChatCategory.ID)
                        .setName("Boombox")
                        .setDescription("Music played by players")
                        .build();
                serverApi.registerVolumeCategory(category);
            } catch (Exception e) {
                plugin.getLogger().warning("Could not register voice chat volume category: " + e.getMessage());
            }
        });
        registration.registerEvent(MicrophonePacketEvent.class, event -> {
            if (plugin.getBoomboxConfig().isAudioDucking() && event.getSenderConnection() != null) {
                if (event.getSenderConnection().getPlayer() != null) {
                    plugin.getAudioManager().handlePlayerSpeaking(event.getSenderConnection().getPlayer().getUuid());
                }
            }
        });
    }

    public boolean isAvailable() {
        return serverApi != null;
    }

    public VoicechatServerApi getServerApi() {
        return serverApi;
    }
}
