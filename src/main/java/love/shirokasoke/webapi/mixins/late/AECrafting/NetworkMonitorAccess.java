package love.shirokasoke.webapi.mixins.late.AECrafting;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.me.cache.NetworkMonitor;

/**
 * 暴露 {@link NetworkMonitor#cachedList}，供跨线程构造合成库存时直接读取缓存列表，
 * 避免调用 {@link NetworkMonitor#getStorageList()} 触发非线程安全的缓存重建
 */
@Mixin(NetworkMonitor.class)
public interface NetworkMonitorAccess<T extends IAEStack<?>> {

    /** 直接访问 {@link NetworkMonitor#cachedList} */
    @Accessor(value = "cachedList", remap = false)
    IItemList<IAEStack<T>> $getCachedList();
}
