package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class InfoCommand implements CommandExecutor, TabCompleter {

    private final HanaBoombox plugin;

    public InfoCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (label.equalsIgnoreCase("bblock") || label.equalsIgnoreCase("boomboxlock")) {
            if (!sender.hasPermission("hanaboombox.admin") && !sender.isOp()) {
                sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้ (ต้องเป็นแอดมินหรือ OP)");
                return true;
            }

            boolean newState;
            if (args.length > 0) {
                String sub = args[0].toLowerCase();
                if (sub.equals("on") || sub.equals("unlock") || sub.equals("enable")) {
                    newState = true;
                } else if (sub.equals("off") || sub.equals("lock") || sub.equals("disable")) {
                    newState = false;
                } else {
                    newState = !plugin.getBoomboxConfig().isBoomboxEnabled();
                }
            } else {
                newState = !plugin.getBoomboxConfig().isBoomboxEnabled();
            }

            plugin.getBoomboxConfig().setBoomboxEnabled(newState);
            if (!newState) {
                plugin.getAudioManager().stopNonAdminSessions();
                sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§c§l[Boombox] ปิดการใช้งานระบบเล่นเพลงสำหรับผู้เล่นทั่วไปแล้ว (เฉพาะ OP เท่านั้นที่เปิดเพลงได้)");
            } else {
                sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                    "§a§l[Boombox] เปิดการใช้งานระบบเล่นเพลงสำหรับผู้เล่นทุกคนเรียบร้อยแล้ว");
            }
            return true;
        }

        if (args.length > 0) {
            String sub = args[0].toLowerCase();
            if (sub.equals("oauth") || sub.equals("auth")) {
                if (!sender.hasPermission("hanaboombox.admin") && !sender.isOp()) {
                    sender.sendMessage("§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้ (ต้องเป็นแอดมินหรือ OP)");
                    return true;
                }
                plugin.getAudioManager().startYoutubeOauth(sender);
                return true;
            } else if (sub.equals("reload")) {
                if (!sender.hasPermission("hanaboombox.admin") && !sender.isOp()) {
                    sender.sendMessage("§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
                    return true;
                }
                plugin.getBoomboxConfig().load();
                sender.sendMessage("§a[Boombox] โหลดการตั้งค่า config.yml ใหม่เรียบร้อยแล้ว!");
                return true;
            } else if (sub.equals("toggle") || sub.equals("lock") || sub.equals("unlock") || sub.equals("on") || sub.equals("off")) {
                if (!sender.hasPermission("hanaboombox.admin") && !sender.isOp()) {
                    sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้ (ต้องเป็นแอดมินหรือ OP)");
                    return true;
                }
                boolean newState;
                if (sub.equals("on") || sub.equals("unlock")) {
                    newState = true;
                } else if (sub.equals("off") || sub.equals("lock")) {
                    newState = false;
                } else {
                    newState = !plugin.getBoomboxConfig().isBoomboxEnabled();
                }

                plugin.getBoomboxConfig().setBoomboxEnabled(newState);
                if (!newState) {
                    plugin.getAudioManager().stopNonAdminSessions();
                    sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                        "§c§l[Boombox] ปิดการใช้งานระบบเล่นเพลงสำหรับผู้เล่นทั่วไปแล้ว (เฉพาะ OP เท่านั้นที่เปิดเพลงได้)");
                } else {
                    sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                        "§a§l[Boombox] เปิดการใช้งานระบบเล่นเพลงสำหรับผู้เล่นทุกคนเรียบร้อยแล้ว");
                }
                return true;
            }
        }

        // รวมคำสั่งไว้ใต้ /boombox <sub> ได้ (ยังใช้คำสั่งเดิมได้เหมือนเดิม)
        if (args.length > 0) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String target = switch (sub) {
                case "play" -> "play";
                case "stop", "stopsong" -> "stopsong";
                case "pause" -> "pause";
                case "queue" -> "queue";
                case "skip", "next" -> "skip";
                case "shuffle" -> "shuffle";
                case "loop" -> "loop";
                case "volume" -> "volume";
                case "radius", "distance" -> "distancesong";
                default -> null;
            };

            if (target != null) {
                PluginCommand cmd = plugin.getCommand(target);
                if (cmd != null && cmd.getExecutor() != null) {
                    // เช็คสิทธิ์ของคำสั่งปลายทางก่อน (เดิม /boombox <sub> ข้ามการเช็คสิทธิ์ได้)
                    if (!cmd.testPermissionSilent(sender)) {
                        sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
                        return true;
                    }
                    return cmd.getExecutor().onCommand(sender, cmd, label,
                            Arrays.copyOfRange(args, 1, args.length));
                }
                sender.sendMessage("§cคำสั่งนี้ยังไม่พร้อมใช้งาน");
                return true;
            }

            if (!sub.equals("help") && !sub.equals("info")) {
                sender.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null)
                        + "§cไม่รู้จักคำสั่ง: §f" + args[0] + " §7(พิมพ์ §f/boombox§7 เพื่อดูคำสั่งทั้งหมด)");
                return true;
            }
        }

        List<String> lines = plugin.getConfig().getStringList("messages.info.lines");
        if (lines != null && !lines.isEmpty()) {
            for (String line : lines) {
                sender.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
            }
        } else {
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.header"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.version"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.author"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.features"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.sources"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.commands-help"));
            sender.sendMessage(plugin.getBoomboxConfig().getRawMessage("messages.info.footer"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (alias.equalsIgnoreCase("bblock") || alias.equalsIgnoreCase("boomboxlock")) {
            if (args.length == 1) {
                List<String> opts = Arrays.asList("on", "off", "toggle");
                return opts.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
            }
            return Collections.emptyList();
        }

        if (args.length == 1) {
            List<String> completions = new ArrayList<>();
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String opt : Arrays.asList("play", "stop", "pause", "queue", "skip",
                    "shuffle", "loop", "volume", "radius", "info")) {
                if (opt.startsWith(prefix)) {
                    completions.add(opt);
                }
            }
            if (sender.hasPermission("hanaboombox.admin") || sender.isOp()) {
                for (String opt : Arrays.asList("oauth", "reload", "on", "off", "toggle", "lock")) {
                    if (opt.startsWith(prefix) && !completions.contains(opt)) {
                        completions.add(opt);
                    }
                }
            }
            return completions;
        }
        return Collections.emptyList();
    }
}
