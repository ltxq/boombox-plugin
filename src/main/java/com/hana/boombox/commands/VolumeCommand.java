package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class VolumeCommand extends AbstractCommand {

    public VolumeCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.volume", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = plugin.getAudioManager().getOrCreateSession(player);
        if (args.length == 0) {
            send(player, "volume.current", Lang.p("volume", Math.round(session.getTargetVolume() * 100)));
            return;
        }
        int value;
        try {
            value = Integer.parseInt(args[0].replace("%", ""));
        } catch (NumberFormatException e) {
            value = -1;
        }
        if (value < 1 || value > 100) {
            send(player, "volume.invalid");
            return;
        }
        session.setTargetVolume(value / 100f);
        send(player, "volume.set", Lang.p("volume", value));
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        return args.length == 1 ? filter(List.of("10", "25", "50", "75", "100"), args[0]) : List.of();
    }
}
