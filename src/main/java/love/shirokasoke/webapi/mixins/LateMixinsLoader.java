package love.shirokasoke.webapi.mixins;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

// The annotation is required, it indicates to
// the mixins framework to instantiate this class
// and look for LateMixins to load.
@LateMixin
public class LateMixinsLoader implements ILateMixinLoader {

    private static final Logger LOG = LogManager.getLogger("WebAPI-LateMixins");

    @Override
    public String getMixinConfig() {
        return "mixins.webapi.late.json";
    }

    @Nonnull
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<>();

        if (MixinConfig.late.enableMTELapotronicSuperCapacitorGetInfoMap && loadedMods.contains("gregtech")) {
            mixins.add("MTELapotronicSuperCapacitorGetInfoMapMixin");
        }

        if (MixinConfig.late.enableMTEMultiBlockBaseAccess && loadedMods.contains("gregtech")) {
            mixins.add("MTEAccess");
            mixins.add("MTEMixin");
        }

        if (MixinConfig.nbt.enableNBT) {
            mixins.add("NBTMixin");
        }

        if (MixinConfig.late.enableAECPUAccessor && loadedMods.contains("appliedenergistics2")) {
            mixins.add("CraftingCPUClusterAccess");
            mixins.add("TaskProgressAccess");
            mixins.add("AECPUMixin");
        }

        if (loadedMods.contains("appliedenergistics2")) {
            // main
            mixins.add("AEStack.IAEStackMainSafeMixin");
            // all
            mixins.add("AEStack.IAEStackSafeMixin");
            mixins.add("AEStack.IAEStackItemListSafeMixin");
            // craft
            if (MixinConfig.late.enableAECraftJoboffThread) {
                mixins.add("AECrafting.MECraftingInventoryMixin");
            }
            if (MixinConfig.late.enableAECraftJoboffThread | MixinConfig.late.enableAEItemDirectAccess) {
                mixins.add("AECrafting.NetworkMonitorAccess");
            }
        }

        if (MixinConfig.late.enableVPWorldCacheAccess) {
            mixins.add("WorldCacheAccess");
            mixins.add("VisualProspectingMixin");
        }

        if (MixinConfig.late.enableServerThreadLongHashMapBypass) {
            mixins.add("ServerThreadLongHashMapBypass");
        }

        if (!mixins.isEmpty()) {
            LOG.info("Enabled late mixins: {}", mixins);
        }

        return mixins;
    }
}
