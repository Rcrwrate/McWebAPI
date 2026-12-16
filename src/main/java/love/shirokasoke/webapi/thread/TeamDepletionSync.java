package love.shirokasoke.webapi.thread;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

import com.gtnewhorizon.gtnhlib.teams.ITeamData;
import com.gtnewhorizon.gtnhlib.teams.Team;
import com.gtnewhorizon.gtnhlib.teams.TeamManager;
import com.sinthoras.visualprospecting.database.DimensionCache;
import com.sinthoras.visualprospecting.database.OreVeinPosition;
import com.sinthoras.visualprospecting.database.ServerCache;
import com.sinthoras.visualprospecting.database.veintypes.VeinType;
import com.sinthoras.visualprospecting.teams.TeamProspectionData;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import love.shirokasoke.webapi.MyMod;
import love.shirokasoke.webapi.config.OtherConfig;
import love.shirokasoke.webapi.server.ServerThreadDispatcher;
import love.shirokasoke.webapi.utils.Accessor;
import love.shirokasoke.webapi.utils.Logs;

/**
 * 将所有团队的矿脉枯竭标记同步到全局 VisualProspecting 缓存
 */
public class TeamDepletionSync implements Runnable {

    private static volatile Future<?> future;

    private final long intervalMs;

    private TeamDepletionSync() {
        this.intervalMs = OtherConfig.TeamDepletionSync * 60_000L;
    }

    public static void _start_() {
        if (OtherConfig.TeamDepletionSync < 1) return;
        if (future != null && !future.isDone()) return;
        future = BackgroundScheduler.submit("Team-Depletion-Sync", new TeamDepletionSync());
    }

    public static void _stop_() {
        Future<?> f = future;
        future = null;
        BackgroundScheduler.cancel(f);
    }

    @Override
    public void run() {
        MyMod.LOG.info("[TeamDepletionSync] 已启动，同步间隔 {} 分钟", intervalMs / 60_000L);
        try {
            while (!Thread.currentThread()
                .isInterrupted()) {
                try {
                    syncOnce();
                } catch (InterruptedException ie) {
                    Thread.currentThread()
                        .interrupt();
                    break;
                } catch (Throwable e) {
                    MyMod.LOG.error("[TeamDepletionSync] 同步失败");
                    Logs.e(e);
                }

                try {
                    Thread.sleep(intervalMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread()
                        .interrupt();
                    break;
                }
            }
        } finally {
            MyMod.LOG.info("[TeamDepletionSync] 已停止");
        }
    }

    private void syncOnce() throws InterruptedException {
        int changed;
        try {
            changed = ServerThreadDispatcher.callOnServerThread(TeamDepletionSync::sync);
        } catch (InterruptedException e) {
            MyMod.LOG.error("[TeamDepletionSync] 同步失败");
            throw e;
        } catch (Exception e) {
            MyMod.LOG.error("[TeamDepletionSync] 同步失败");
            Logs.e(e);
            return;
        }
        if (changed > 0) {
            MyMod.LOG.debug("[TeamDepletionSync] 已更新 {} 条矿脉的全局枯竭状态", changed);
        }
    }

    public static int sync() {
        Int2ObjectMap<DimensionCache> dimensions = Accessor.WorldCache_dimensions(ServerCache.instance);
        if (dimensions == null || dimensions.isEmpty()) return 0;

        List<TeamProspectionData> teamDatas = new ArrayList<>();
        for (Team team : TeamManager.getTeamMap()
            .values()) {
            ITeamData raw = team.getData(TeamProspectionData.DATA_KEY);
            if (raw instanceof TeamProspectionData) {
                teamDatas.add((TeamProspectionData) raw);
            }
        }
        if (teamDatas.isEmpty()) return 0;

        // 遍历团队数据中出现过的维度（含未加载维度的缓存），跳过无团队数据的维度
        IntSet dimensionIds = new IntOpenHashSet();
        for (TeamProspectionData data : teamDatas) {
            dimensionIds.addAll(data.knownDimensions());
        }

        int changed = 0;
        IntIterator dimIt = dimensionIds.iterator();
        while (dimIt.hasNext()) {
            int dim = dimIt.nextInt();
            DimensionCache cache = dimensions.get(dim);
            if (cache == null) continue;

            // 候选矿脉 = 各团队发现 ∪ 各团队标记枯竭；任一团队标记枯竭即全局枯竭
            LongOpenHashSet candidateKeys = new LongOpenHashSet();
            LongOpenHashSet anyTeamDepleted = new LongOpenHashSet();
            for (TeamProspectionData data : teamDatas) {
                LongSet discovered = data.getDiscoveredVeinKeys(dim);
                LongSet depleted = data.getDepletedVeinKeys(dim);
                candidateKeys.addAll(discovered);
                candidateKeys.addAll(depleted);
                anyTeamDepleted.addAll(depleted);
            }
            if (candidateKeys.isEmpty()) continue;

            LongIterator it = candidateKeys.iterator();
            while (it.hasNext()) {
                long key = it.nextLong();
                int chunkX = (int) (key >>> 32);
                int chunkZ = (int) key;
                OreVeinPosition position = cache.getOreVein(chunkX, chunkZ);
                if (position == null || position.veinType == null || position.veinType == VeinType.NO_VEIN) continue;

                boolean targetDepleted = anyTeamDepleted.contains(key);
                if (position.isDepleted() != targetDepleted) {
                    position.toggleDepleted();
                    cache.markDirty();
                    changed++;
                }
            }
        }
        return changed;
    }

    /**
     * 将所有维度的全局矿脉枯竭标记重置为 false
     *
     * @return 被重置的标记数量
     */
    public static int reset() {
        Int2ObjectMap<DimensionCache> dimensions = Accessor.WorldCache_dimensions(ServerCache.instance);
        if (dimensions == null || dimensions.isEmpty()) return 0;

        int changed = 0;
        for (DimensionCache cache : dimensions.values()) {
            if (cache == null) continue;
            boolean dirty = false;
            for (OreVeinPosition position : cache.getAllOreVeins()) {
                if (position == null || !position.isDepleted()) continue;
                position.toggleDepleted();
                dirty = true;
                changed++;
            }
            if (dirty) {
                cache.markDirty();
            }
        }
        return changed;
    }
}
