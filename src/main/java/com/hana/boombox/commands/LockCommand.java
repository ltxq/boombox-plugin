package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

/** /bblock [on|off]: on = เปิดเพลงให้ทุกคน, off = ปิดเพลงสำหรับผู้เล่นทั่วไป, ไม่ระบุ = สลับ */
public class LockCommand extends AbstractCommand {

    public LockCommand(HanaBoombox plugin) {
        super(plugin, BoomboxCommand.ADMIN, false);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        boolean currentlyLocked = !plugin.getBoomboxConfig().isBoomboxEnabled();
        boolean lock = !currentlyLocked;
        if (args.length > 0) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "on", "unlock", "enable" -> lock = false;
                case "off", "lock", "disable" -> lock = true;
                default -> { }
            }
        }
        BoomboxCommand.setLocked(plugin, sender, lock);
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        return args.length == 1 ? filter(List.of("on", "off"), args[0]) : List.of();
    }
}
