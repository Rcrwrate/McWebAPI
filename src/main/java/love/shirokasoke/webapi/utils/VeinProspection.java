package love.shirokasoke.webapi.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraftforge.common.UsernameCache;

import com.gtnewhorizon.gtnhlib.teams.ITeamData;
import com.gtnewhorizon.gtnhlib.teams.Team;
import com.gtnewhorizon.gtnhlib.teams.TeamManager;
import com.sinthoras.visualprospecting.database.DimensionCache;
import com.sinthoras.visualprospecting.database.OreVeinPosition;
import com.sinthoras.visualprospecting.database.ServerCache;
import com.sinthoras.visualprospecting.database.veintypes.VeinType;
import com.sinthoras.visualprospecting.teams.TeamProspectionData;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import love.shirokasoke.webapi.webserver.RouteHandler.ApiException;

/**
 * 直接读取 VisualProspecting 缓存
 *
 * <p>
 * 涉及相关数据类型
 * <p>
 * {@link ServerCache#dimensions} -> {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap}
 * <p>
 * {@link DimensionCache#oreChunks} -> {@link it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap}
 * <p>
 * 部分只读情况下安全
 */
public final class VeinProspection {

    private VeinProspection() {}

    /**
     * 读取矩形区块范围内的所有已知矿脉
     */
    public static List<OreVeinPosition> scan(int dimensionId, int minChunkX, int minChunkZ, int maxChunkX,
        int maxChunkZ) {
        return copy(ServerCache.instance.prospectOreChunks(dimensionId, minChunkX, minChunkZ, maxChunkX, maxChunkZ));
    }

    /**
     * 读取整个维度的所有已知矿脉
     */
    public static List<OreVeinPosition> scanAll(int dimensionId) {
        DimensionCache cache = dimensionCache(dimensionId);
        if (cache == null) return new ArrayList<>();
        return copy(cache.getAllOreVeins());
    }

    // region 团队视图

    /**
     * 团队成员视角下的矿脉发现/枯竭状态
     */
    public static final class TeamView {

        private static final TeamView EMPTY = new TeamView(LongSets.EMPTY_SET, LongSets.EMPTY_SET);

        private final LongSet discoveredVeins;
        private final LongSet depletedVeins;

        TeamView(LongSet discoveredVeins, LongSet depletedVeins) {
            this.discoveredVeins = discoveredVeins;
            this.depletedVeins = depletedVeins;
        }

        public boolean isDiscovered(OreVeinPosition position) {
            return discoveredVeins.contains(pack(position.chunkX, position.chunkZ));
        }

        public boolean isDepleted(OreVeinPosition position) {
            return depletedVeins.contains(pack(position.chunkX, position.chunkZ));
        }

        private static long pack(int chunkX, int chunkZ) {
            return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
        }
    }

    /**
     * 解析查询参数中的 {@code player} 或 {@code team}，返回对应团队的矿脉视图
     */
    public static TeamView resolveTeamView(Map<String, String> params, int dimensionId) throws ApiException {
        String playerQuery = params.get("player");
        String teamQuery = params.get("team");
        if (playerQuery == null && teamQuery == null) return null;

        UUID playerId = playerQuery == null ? null : resolvePlayerUuid(playerQuery);

        final Team team;
        if (teamQuery != null) {
            team = findTeam(teamQuery);
            if (team == null) throw new ApiException(404, "Unknown team: " + teamQuery);
            // 玩家请求其他团队的数据时不可见(后续说不定有用)
            if (playerId != null && !team.isMember(playerId)) return TeamView.EMPTY;
        } else {
            team = findTeamByPlayer(playerId);
            // 不在任何团队中的玩家
            if (team == null) return TeamView.EMPTY;
        }

        ITeamData rawData = team.getData(TeamProspectionData.DATA_KEY);
        if (!(rawData instanceof TeamProspectionData data)) return TeamView.EMPTY;

        LongSet discovered = data.getDiscoveredVeinKeys(dimensionId);
        LongSet depleted = data.getDepletedVeinKeys(dimensionId);
        if (discovered.isEmpty() && depleted.isEmpty()) return TeamView.EMPTY;
        return new TeamView(new LongOpenHashSet(discovered.toLongArray()), new LongOpenHashSet(depleted.toLongArray()));
    }

    private static UUID resolvePlayerUuid(String query) throws ApiException {
        try {
            return UUID.fromString(query);
        } catch (IllegalArgumentException ignored) {}

        for (Map.Entry<UUID, String> entry : UsernameCache.getMap()
            .entrySet()) {
            if (entry.getValue() != null && entry.getValue()
                .equalsIgnoreCase(query)) {
                return entry.getKey();
            }
        }

        // MinecraftServer server = MinecraftServer.getServer();
        // if (server != null && server.getConfigurationManager() != null) {
        // for (Object obj : server.getConfigurationManager().playerEntityList) {
        // if (obj instanceof EntityPlayerMP player && player.getCommandSenderName()
        // .equalsIgnoreCase(query)) {
        // return player.getUniqueID();
        // }
        // }
        // }
        throw new ApiException(404, "Unknown player: " + query);
    }

    private static Team findTeamByPlayer(UUID playerId) {
        for (Team team : TeamManager.getTeamMap()
            .values()) {
            if (team.isMember(playerId)) return team;
        }
        return null;
    }

    private static Team findTeam(String query) {
        try {
            Team byId = TeamManager.getTeamById(UUID.fromString(query));
            if (byId != null) return byId;
        } catch (IllegalArgumentException ignored) {}

        Team exact = TeamManager.getTeamByName(query);
        if (exact != null) return exact;
        for (Team team : TeamManager.getTeamMap()
            .values()) {
            if (team.getTeamName() != null && team.getTeamName()
                .equalsIgnoreCase(query)) {
                return team;
            }
        }
        return null;
    }

    // endregion

    // region tools

    /** 过滤NULL */
    private static List<OreVeinPosition> copy(Collection<OreVeinPosition> raw) {
        List<OreVeinPosition> positions = new ArrayList<>(raw.size());
        for (OreVeinPosition position : raw) {
            if (position == null) continue;
            VeinType type = position.veinType;
            if (type == null || type == VeinType.NO_VEIN) continue;
            positions.add(position);
        }
        return positions;
    }

    /** 维度缓存 */
    private static DimensionCache dimensionCache(int dimensionId) {
        Int2ObjectMap<DimensionCache> dimensions = Accessor.WorldCache_dimensions(ServerCache.instance);
        return dimensions == null ? null : dimensions.get(dimensionId);
    }
}
