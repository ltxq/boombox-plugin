package com.hana.boombox.listeners;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public class PlayerConnectionListener implements Listener {

    private final HanaBoombox plugin;

    public PlayerConnectionListener(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getAudioManager().removeSession(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getEntity().getUniqueId());
        if (session != null) {
            // Stop boombox upon death to prevent phantom sound
            session.stop(false);
        }
    }

    @EventHandler
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session != null) {
            // Clean up nametag when teleporting across different worlds
            if (event.getFrom().getWorld() != null && event.getTo() != null && !event.getFrom().getWorld().equals(event.getTo().getWorld())) {
                session.removeNametag();
            }
            if (plugin.getVoiceChatIntegration().isAvailable()) {
                session.tick(plugin.getVoiceChatIntegration().getServerApi());
            }
        }
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session != null) {
            session.removeNametag();
            if (session.isPlaying() && session.getAudioPlayer().getPlayingTrack() != null) {
                // Re-spawn nametag display in the new world
                session.updateNametag(session.getAudioPlayer().getPlayingTrack().getInfo().title);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to != null && (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ())) {
            PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
            if (session != null) {
                session.updateDisplayPosition(to);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
        if (session != null) {
            session.updateDisplayPosition(event.getPlayer().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!plugin.getBoomboxConfig().isPreventAccidentalServerStop()) {
            return;
        }

        String msg = event.getMessage().trim();
        String lower = msg.toLowerCase();

        if (lower.equals("/stop") || lower.equals("/minecraft:stop") || lower.equals("/bukkit:stop") || lower.equals("/paper:stop")) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());

            if (session != null && !session.isStopped()) {
                session.stop(false);
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§aตรวจพบว่าคุณต้องการหยุดเพลง จึงทำการหยุดเพลงและปิดลำโพงให้เรียบร้อยแล้ว!");
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§e§l[คำเตือนความปลอดภัย] §cคำสั่ง §f/stop §cคือคำสั่งปิดเซิร์ฟเวอร์! ครั้งต่อไปกรุณาพิมพ์ §a/ss §cเพื่อหยุดเพลงแทน");
                return;
            }

            player.sendMessage("§8[§c§lความปลอดภัยเซิร์ฟเวอร์§8] §eคำสั่ง §c" + msg + " §eจะทำการ §4§lปิดเซิร์ฟเวอร์ Minecraft ทั้งหมด!");
            player.sendMessage("§7- หากต้องการ §aหยุดเพลง Boombox§7: ให้พิมพ์ §f/ss §7หรือ §f/stopsong");
            player.sendMessage("§7- หากต้องการ §cปิดเซิร์ฟเวอร์จริงๆ§7: ให้พิมพ์ §c/stop confirm §7หรือใช้คอนโซล");
        } else if (lower.equals("/stop confirm") || lower.equals("/minecraft:stop confirm") || lower.equals("/bukkit:stop confirm") || lower.equals("/paper:stop confirm")) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (player.hasPermission("minecraft.command.stop") || player.isOp()) {
                plugin.getLogger().warning("Server shutdown confirmed by player: " + player.getName());
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "stop");
            } else {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ในการสั่งปิดเซิร์ฟเวอร์");
            }
        }
    }
}
