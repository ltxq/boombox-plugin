package com.hana.boombox.listeners;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

import java.util.Locale;
import java.util.Set;

public class PlayerConnectionListener implements Listener {

    private static final Set<String> STOP = Set.of("/stop", "/minecraft:stop", "/bukkit:stop", "/paper:stop");

    private final HanaBoombox plugin;

    public PlayerConnectionListener(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getAudioManager().removeSession(event.getPlayer().getUniqueId());
        plugin.getPlayCommand().forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getEntity().getUniqueId());
        if (session != null) session.stop(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
        if (session == null || event.getTo() == null) return;
        if (event.getFrom().getWorld() != null && !event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            session.removeNametag();
        }
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
        if (session == null) return;
        session.removeNametag();
        if (session.isPlaying()) {
            session.updateNametag(session.getAudioPlayer().getPlayingTrack().getInfo().title);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
        if (session != null) session.updateDisplayPosition(to);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(event.getPlayer().getUniqueId());
        if (session != null) session.updateDisplayPosition(event.getPlayer().getLocation());
    }

    /** กัน OP พิมพ์ /stop เพื่อหยุดเพลงแล้วเผลอปิดเซิร์ฟเวอร์ */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!plugin.getBoomboxConfig().isPreventAccidentalServerStop()) return;
        String msg = event.getMessage().trim();
        String lower = msg.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        Player player = event.getPlayer();
        Lang lang = plugin.getLang();

        if (STOP.contains(lower)) {
            event.setCancelled(true);
            PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
            if (session != null && !session.isStopped()) {
                session.stop(false);
                lang.send(player, "admin.stop-guard.stopped-music");
                return;
            }
            lang.send(player, "admin.stop-guard.warning", Lang.p("command", msg));
            player.sendMessage(lang.get(player, "admin.stop-guard.hint-stop"));
            player.sendMessage(lang.get(player, "admin.stop-guard.hint-shutdown"));
            return;
        }

        int space = lower.indexOf(' ');
        if (space > 0 && STOP.contains(lower.substring(0, space)) && lower.substring(space + 1).equals("confirm")) {
            event.setCancelled(true);
            if (player.hasPermission("minecraft.command.stop")) {
                plugin.getLogger().warning("Server shutdown confirmed by " + player.getName());
                plugin.getTasks().global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "stop"));
            } else {
                lang.send(player, "general.no-permission");
            }
        }
    }
}
