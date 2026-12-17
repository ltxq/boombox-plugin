package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.i18n.Lang;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayCommand extends AbstractCommand {

    public static final String BYPASS_COOLDOWN = "hanaboombox.bypass.cooldown";

    private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();

    public PlayCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.play", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            send(player, "general.usage", Lang.p("usage", "/" + label + " <song | link>"));
            return;
        }
        if (canStartMusic(plugin, player) && checkCooldown(player)) {
            plugin.getAudioManager().loadAndPlay(player, String.join(" ", args));
        }
    }

    /** ตรวจเงื่อนไขร่วมของการเริ่มเพลง (ระบบเปิดอยู่, พื้นที่อนุญาต, มี Voice Chat) */
    public static boolean canStartMusic(HanaBoombox plugin, Player player) {
        Lang lang = plugin.getLang();
        if (!plugin.getBoomboxConfig().isBoomboxEnabled() && !player.hasPermission("hanaboombox.admin")) {
            lang.send(player, "general.locked");
            return false;
        }
        if (!plugin.getZones().canPlayAt(player, player.getLocation())) {
            lang.send(player, plugin.getZones().isWorldBlocked(player.getLocation())
                    ? "general.world-disabled" : "general.region-disabled");
            return false;
        }
        if (!plugin.getVoiceChatIntegration().isAvailable()) {
            lang.send(player, "general.voicechat-missing");
            return false;
        }
        return true;
    }

    private boolean checkCooldown(Player player) {
        int seconds = plugin.getBoomboxConfig().getPlayCooldownSeconds();
        if (seconds <= 0 || player.hasPermission(BYPASS_COOLDOWN)) return true;
        long now = System.currentTimeMillis();
        Long last = lastUse.get(player.getUniqueId());
        if (last != null && now - last < seconds * 1000L) {
            long left = (seconds * 1000L - (now - last) + 999) / 1000;
            send(player, "general.cooldown", Lang.p("seconds", left));
            return false;
        }
        lastUse.put(player.getUniqueId(), now);
        return true;
    }

    public void forget(UUID uuid) {
        lastUse.remove(uuid);
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1 && args[0].isEmpty()) {
            return List.of("https://");
        }
        return List.of();
    }
}
