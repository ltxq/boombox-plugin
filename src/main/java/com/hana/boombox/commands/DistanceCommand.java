package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DistanceCommand implements CommandExecutor, TabCompleter {

    private final HanaBoombox plugin;

    public DistanceCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.distancesong") && !player.hasPermission("hanaboombox.distance")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        float minRadius = (float) plugin.getBoomboxConfig().getMinRadius();
        float maxRadius = (float) plugin.getBoomboxConfig().getMaxRadius();

        // If no argument, show current personal hearing distance
        if (args.length == 0) {
            float current = plugin.getAudioManager().getPlayerRadius(player.getUniqueId());
            String currentDisplay = (current <= 0.0f) ? "§d🔒 ส่วนตัว (Private - ได้ยินคนเดียว)" : "§e" + formatRadius(current) + " บล็อก";

            player.sendMessage("§8§m==================================================");
            player.sendMessage(" §d§l✦ การตั้งค่าระยะเสียง Boombox ส่วนตัวของคุณ ✦");
            player.sendMessage(" §7(มีผลเฉพาะเพลงที่คุณเปิด ไม่กระทบผู้เล่นอื่นทั้งเซิร์ฟเวอร์)");
            player.sendMessage(" §7- ระยะปัจจุบันของคุณ: " + currentDisplay);
            player.sendMessage(" §7- ระยะที่เซิร์ฟเวอร์กำหนด (Min-Max): §e" + formatRadius(minRadius) + " §7ถึง §e" + formatRadius(maxRadius) + " บล็อก");
            player.sendMessage("");
            player.sendMessage(" §eวิธีเปลี่ยนระยะส่วนตัว:");
            if (minRadius <= 0.0f) {
                player.sendMessage("   §f/" + label + " 0 §7หรือ §f/" + label + " private §7- §dโหมดฟังคนเดียวส่วนตัว (คนอื่นไม่ได้ยิน)");
            }
            player.sendMessage("   §f/" + label + " <" + (int) Math.max(1.0f, minRadius) + "-" + (int) maxRadius + "> §7- §aปรับรัศมีเสียงรอบตัว (เช่น §f/" + label + " 5§7)");
            player.sendMessage("§8§m==================================================");
            return true;
        }

        // Check if music is currently playing or queued (Must NOT adjust while music is playing to prevent collision/explosion)
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session != null && (session.isPlaying() || (session.getAudioPlayer().getPlayingTrack() != null && !session.isStopped()) || !session.getTrackQueue().getQueue().isEmpty())) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§cคุณไม่สามารถปรับระยะเสียงขณะที่กำลังเล่นเพลงอยู่ได้! (เพื่อป้องกันเสียงชน/กระตุก/ระเบิดบั๊ก)");
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§eกรุณาหยุดเพลงก่อนด้วยคำสั่ง §f/ss §eหรือ §f/stopsong §eแล้วจึงปรับระยะส่วนตัว");
            return true;
        }

        String input = args[0].toLowerCase();
        float newRadius;

        if (input.equals("0") || input.equals("private") || input.equals("personal") || input.equals("self") || input.equals("ส่วนตัว")) {
            if (minRadius > 0.0f) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§cเซิร์ฟเวอร์ไม่อนุญาตโหมดส่วนตัว (ระยะขั้นต่ำกำหนดไว้ที่ §f" + formatRadius(minRadius) + " §cบล็อก)");
                return true;
            }
            newRadius = 0.0f;
        } else {
            try {
                newRadius = Float.parseFloat(input);
            } catch (NumberFormatException e) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§cกรุณาระบุตัวเลขระยะเสียง (" + (int) minRadius + "-" + (int) maxRadius + ") หรือ §f/" + label + " private");
                return true;
            }

            if (newRadius < minRadius || newRadius > maxRadius) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§cระยะเสียงต้องอยู่ระหว่าง §f" + formatRadius(minRadius) + " §cถึง §f" + formatRadius(maxRadius) + " §cบล็อก");
                return true;
            }
        }

        plugin.getAudioManager().setPlayerRadius(player.getUniqueId(), newRadius);

        if (newRadius <= 0.0f) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§aปรับระยะส่วนตัวเป็น: §d🔒 โหมดฟังคนเดียว (Private) §aเรียบร้อยแล้ว");
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§7(จะมีเพียงคุณคนเดียวที่ได้ยินเสียงเพลงของคุณ ผู้เล่นคนอื่นในเซิร์ฟจะไม่ได้ยิน)");
        } else {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§aปรับระยะเสียงส่วนตัวของคุณเป็น: §f" + formatRadius(newRadius) + " §aบล็อก เรียบร้อยแล้ว");
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                "§7(การตั้งค่านี้มีผลเฉพาะเพลงที่คุณเปิด ไม่กระทบผู้เล่นอื่นในเซิร์ฟเวอร์)");
        }
        return true;
    }

    private String formatRadius(float radius) {
        if (radius == (long) radius) {
            return String.format("%d", (long) radius);
        } else {
            return String.format("%.1f", radius);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            float min = (float) plugin.getBoomboxConfig().getMinRadius();
            float max = (float) plugin.getBoomboxConfig().getMaxRadius();
            List<String> suggestions = new ArrayList<>();
            if (min <= 0.0f) {
                suggestions.add("0");
                suggestions.add("private");
            }
            for (int r : Arrays.asList(3, 5, 10, 20, 50, 100, 200, 500)) {
                if (r >= min && r <= max) {
                    suggestions.add(String.valueOf(r));
                }
            }
            if (!suggestions.contains(String.valueOf((int) max))) {
                suggestions.add(String.valueOf((int) max));
            }
            return suggestions.stream()
                .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
                .toList();
        }
        return List.of();
    }
}
