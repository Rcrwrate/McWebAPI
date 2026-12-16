package love.shirokasoke.webapi.server;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

import love.shirokasoke.webapi.MyMod;
import love.shirokasoke.webapi.thread.TeamDepletionSync;
import love.shirokasoke.webapi.utils.Logs;

public class TeamDepletionCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "teamdepletion";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/teamdepletion <sync|reset>";
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "sync", "reset");
        }
        return null;
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 4;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.addChatMessage(new ChatComponentText("[WebAPI] Team Depletion Sync 用法: " + getCommandUsage(sender)));
            return;
        }
        String sub = args[0].toLowerCase();
        if ("sync".equals(sub)) {
            try {
                int changed = TeamDepletionSync.sync();
                MyMod.LOG
                    .info("[TeamDepletionCommand] {} 手动执行同步，更新了 {} 条矿脉的全局枯竭状态", sender.getCommandSenderName(), changed);
                sender.addChatMessage(new ChatComponentText("[WebAPI] 同步完成，更新了 " + changed + " 条矿脉的全局枯竭状态"));
            } catch (Throwable e) {
                MyMod.LOG.error("[TeamDepletionCommand] 手动同步失败");
                Logs.e(e);
                sender.addChatMessage(new ChatComponentText("[WebAPI] 同步失败，请查看后台日志"));
            }
        } else if ("reset".equals(sub)) {
            try {
                int changed = TeamDepletionSync.reset();
                MyMod.LOG.info("[TeamDepletionCommand] {} 手动重置全局枯竭标记，共重置 {} 条", sender.getCommandSenderName(), changed);
                sender.addChatMessage(new ChatComponentText("[WebAPI] 重置完成，共将 " + changed + " 条矿脉的全局枯竭标记重置为 false"));
            } catch (Throwable e) {
                MyMod.LOG.error("[TeamDepletionCommand] 手动重置失败");
                Logs.e(e);
                sender.addChatMessage(new ChatComponentText("[WebAPI] 重置失败，请查看后台日志"));
            }
        } else {
            sender.addChatMessage(new ChatComponentText("[WebAPI] 未知子命令 '" + sub + "'。用法: " + getCommandUsage(sender)));
        }
    }

}
