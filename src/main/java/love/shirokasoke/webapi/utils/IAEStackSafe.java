package love.shirokasoke.webapi.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

import appeng.api.config.FuzzyMode;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IAEStackType;
import appeng.api.storage.data.IItemList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import love.shirokasoke.webapi.MyMod;

/**
 * AE2 {@link IAEStack} 列表的安全遍历
 *
 * <p>
 * AE2 {@link IItemList} 会在遍历时自清理，而底层是 {@code ObjectOpenHashSet}（非 fail-fast、非线程安全）
 * </p>
 */
public final class IAEStackSafe {

    private IAEStackSafe() {}

    /**
     * 遍历任意 {@link IItemList}，对每个 meaningful 元素回调。
     *
     * @return 实际读到的元素个数；返回 -1 表示无法安全读取（调用方需自行回退）
     */
    public static <T extends IAEStack<?>> int forEach(final IItemList<T> list, final Consumer<? super T> consumer) {
        if (list == null || consumer == null) {
            return 0;
        }

        if (list instanceof IAEStackSafeAccess safe) {
            return safe.$forEachSafe(consumer);
        }
        MyMod.LOG.warn("direct access may cause NPE on server thread: {}", list);
        // 只由 AE2 主线程访问的列表（例如局部 list），走原生迭代器即可
        return forEachNative(list, consumer);
    }

    /**
     * 是否存在任意 meaningful 元素。<b>只读</b>，不会像 {@link IItemList#isEmpty()} 那样删元素。
     */
    public static <T extends IAEStack<?>> boolean hasAny(final IItemList<T> list) {
        if (list == null) {
            return false;
        }
        final boolean[] found = { false };
        forEach(list, stack -> found[0] = true);
        return found[0];
    }

    /**
     * 收集为 {@link List}（元素为表内引用，不 copy，避免额外开销）
     */
    public static <T extends IAEStack<?>> List<T> collect(final IItemList<T> list) {
        if (list == null) {
            return Collections.emptyList();
        }
        final List<T> out = new ArrayList<>(list.size());
        forEach(list, out::add);
        return out;
    }

    /**
     * 收集为 {@link IItemList}（元素为表内引用，不 copy，避免额外开销）
     */
    public static <T extends IAEStack<?>> IItemList<T> snapshot(final IItemList<T> list) {
        if (list == null) {
            return new SnapshotList<>(Collections.emptyList(), null);
        }
        return new SnapshotList<>(collect(list), list.getStackType());
    }

    /**
     * 安全读取一个 fastutil {@link ObjectOpenHashSet}。
     *
     * @return 实际读到的元素个数；-1 表示 mixin 与反射都不可用（调用方需自行回退）
     */
    public static <T> int forEachSet(final ObjectOpenHashSet<T> set, final Consumer<? super T> consumer) {
        return FastUtilSafe.forEach(set, consumer);
    }

    /**
     * 最终回退
     * 
     * @apiNote 仅在调用方确认是主线程访问时才安全
     */
    private static <T extends IAEStack<?>> int forEachNative(final IItemList<T> list,
        final Consumer<? super T> consumer) {
        int count = 0;
        try {
            final Iterator<T> it = list.iterator();
            while (it.hasNext()) {
                final T stack = it.next();
                if (stack != null) {
                    count++;
                    consumer.accept(stack);
                }
            }
        } catch (Exception e) {
            Logs.e(e);
            return -1;
        }
        return count;
    }

    // region SnapshotList

    private static final class SnapshotList<T extends IAEStack<?>> implements IItemList<T> {

        private final List<T> items;
        /** 源列表的栈类型；混合类型列表（如 IAEStackList）为 null */
        private final IAEStackType<T> stackType;

        SnapshotList(final List<T> items, final IAEStackType<T> stackType) {
            this.items = Collections.unmodifiableList(items);
            this.stackType = stackType;
        }

        @Override
        public void add(final T option) {
            throw readOnly();
        }

        @Override
        public void addStorage(final T option) {
            throw readOnly();
        }

        @Override
        public void addCrafting(final T option) {
            throw readOnly();
        }

        @Override
        public void addRequestable(final T option) {
            throw readOnly();
        }

        @Override
        public void resetStatus() {
            throw readOnly();
        }

        @Override
        public boolean hasWriteAccess() {
            return false;
        }

        @Override
        public T findPrecise(final T i) {
            if (i == null) {
                return null;
            }
            for (final T stack : this.items) {
                if (i.equals(stack)) {
                    return stack;
                }
            }
            return null;
        }

        /**
         * 只做精确匹配（与 {@code FluidList} 一致）：AE2 的 fuzzy 依赖 {@code NavigableSet} 区间查询与矿典等价物，
         * 快照不重建排序结构。
         */
        @Override
        public Collection<T> findFuzzy(final T input, final FuzzyMode fuzzy) {
            final T found = this.findPrecise(input);
            return found == null ? Collections.emptyList() : Collections.singletonList(found);
        }

        @Override
        public boolean isEmpty() {
            return this.items.isEmpty();
        }

        @Override
        public T getFirstItem() {
            return this.items.isEmpty() ? null : this.items.get(0);
        }

        @Override
        public int size() {
            return this.items.size();
        }

        @Override
        public Iterator<T> iterator() {
            return this.items.iterator();
        }

        @Override
        public IAEStackType<T> getStackType() {
            return this.stackType;
        }

        private static UnsupportedOperationException readOnly() {
            return new UnsupportedOperationException("IAEStackSafe.snapshot() is read-only");
        }
    }
}
