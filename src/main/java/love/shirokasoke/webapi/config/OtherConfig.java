package love.shirokasoke.webapi.config;

import com.gtnewhorizon.gtnhlib.config.Config;

import love.shirokasoke.webapi.MyMod;

@Config(modid = MyMod.MODID, category = "server.other", filename = "WebAPI", configSubDirectory = "shirokasoke")
public class OtherConfig {

    @Config.Name("TeamDepletionSync")
    @Config.Comment({ "Interval in minutes to sync all teams' depleted vein marks to the global cache",
        "Set to -1 to disable" })
    @Config.RangeInt(min = -1, max = 1440)
    public static int TeamDepletionSync = -1;
}
