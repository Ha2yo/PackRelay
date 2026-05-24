package org.ha2yo.packRelay;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class PackRelay extends JavaPlugin {
    private ResourcePackSender resourcePackSender;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        resourcePackSender = new ResourcePackSender(this);
        // 플레이어 접속과 리소스팩 적용 상태 이벤트를 PackRelay가 직접 처리한다.
        getServer().getPluginManager().registerEvents(new PackRelayListener(resourcePackSender), this);

        PluginCommand command = getCommand("packrelay");
        if (command != null) {
            command.setExecutor(this);
        }
    }

    @Override
    public void onDisable() {
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("packrelay.admin")) {
                sender.sendMessage(ChatColor.RED + "권한이 없습니다.");
                return true;
            }
            reloadConfig();
            sender.sendMessage(ChatColor.GREEN + "PackRelay 설정을 다시 불러왔습니다.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("resend")) {
            if (!sender.hasPermission("packrelay.admin")) {
                sender.sendMessage(ChatColor.RED + "권한이 없습니다.");
                return true;
            }
            reloadConfig();
            int sent = 0;
            for (Player player : getServer().getOnlinePlayers()) {
                resourcePackSender.sendTo(player);
                sent++;
            }
            sender.sendMessage(ChatColor.GREEN + "PackRelay 설정을 다시 불러오고 " + sent + "명에게 리소스팩을 다시 전송했습니다.");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("manual")) {
            if (!sender.hasPermission("packrelay.admin")) {
                sender.sendMessage(ChatColor.RED + "권한이 없습니다.");
                return true;
            }
            Player target = getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "플레이어를 찾을 수 없습니다: " + args[1]);
                return true;
            }
            resourcePackSender.manual(target);
            sender.sendMessage(ChatColor.GREEN + target.getName() + "에게 수동 다운로드 안내를 보냈습니다.");
            return true;
        }
        sender.sendMessage(ChatColor.AQUA + "/" + label + " reload - config.yml을 다시 불러옵니다.");
        sender.sendMessage(ChatColor.AQUA + "/" + label + " resend - config.yml을 다시 불러오고 모든 플레이어에게 재전송합니다.");
        sender.sendMessage(ChatColor.AQUA + "/" + label + " manual <player> - 자동 전송을 중지하고 수동 다운로드 링크를 안내합니다.");
        return true;
    }
}
