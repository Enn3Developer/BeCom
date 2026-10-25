package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.enn3developer.becom.logic.RateLimiter;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.me.MeEntry;
import com.enn3developer.becom.logic.me.MeWhat;
import com.enn3developer.becom.server.MeAccess;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.CraftingAllow;
import appeng.api.config.FuzzyMode;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.crafting.MECraftingInventory;
import appeng.me.cache.GridStorageCache;

/**
 * ME networks for phones' apps and for computers (docs/app-api.md §6.6), on AE2's own terms: whether a device is
 * online, its network's stock and status, read live, the crafting plans AE2 works out in its own time, and the jobs
 * started from them, followed through their crafting links until AE2 says they're done or cancelled.
 * <p>
 * Each owner, an app on a phone or a computer, has two reads a second, one plan in flight and {@code meWatches}
 * watches, checked every {@code meWatchSeconds}. A plan keeps {@link #PLAN_SECONDS} on the network it was made on,
 * and jobs are followed while the server runs: after a restart they still craft, unheard. Server thread only.
 */
final class MeService {

    /** How long a plan keeps. */
    static final int PLAN_SECONDS = 60;
    // Plans an owner keeps ready to start: an older one than these is gone.
    private static final int PLANS_KEPT = 4;
    private static final int READS_PER_SECOND = 2;
    // Names by key, which the same stock asks for again and again: a thing's name stays while the server runs.
    private static final int NAMES_KEPT = 4096;

    /**
     * What reads and crafts: its link and its network's name, as its Security Station gave them; where it is; and
     * whom it acts as for AE2 security: its holder, or a computer's claimed AE2 player, null while nobody claimed it.
     */
    record Device(String key, String network, World world, double x, double y, double z, EntityPlayer player,
        Integer playerId) {}

    /** Whose reads, plans and jobs: an app on phone {@code number}, or with no app, computer {@code number}. */
    record Owner(int number, String app) {}

    /** A plan AE2 worked out, as its owner gets it; or why there's none. */
    record Planned(Map<Object, Object> plan, String reason) {}

    /** A job that started; or why it didn't. */
    record Started(String job, String reason) {}

    /** A job that ended, {@code state} {@code "done"} or {@code "cancelled"}: {@code amount} of its target. */
    record Ended(String job, String state, Map<Object, Object> target, long amount) {}

    private record Pending(Future<ICraftingJob> future, IGrid grid, BaseActionSource src, Map<Object, Object> target,
        long amount, Consumer<Planned> done, long asked) {}

    private record Plan(ICraftingJob job, IGrid grid, BaseActionSource src, Map<Object, Object> target, long amount,
        long made) {}

    private static final class Job {

        final Owner owner;
        final ICraftingLink link;
        // Its plan's own: the CPU it runs on knows it by it.
        final BaseActionSource src;
        final Map<Object, Object> target;
        final long amount;
        final Consumer<Ended> ended;
        double progress;

        Job(Owner owner, ICraftingLink link, BaseActionSource src, Map<Object, Object> target, long amount,
            Consumer<Ended> ended) {
            this.owner = owner;
            this.link = link;
            this.src = src;
            this.target = target;
            this.amount = amount;
            this.ended = ended;
        }
    }

    private final Tunables t;
    private final AppClock clock;
    // Ids name plans and jobs of this run only: the time it began keeps them apart from an earlier run's.
    private final String run = Long.toString(System.currentTimeMillis(), 36);
    private long ids;
    private final RateLimiter<Owner> reads = new RateLimiter<>(READS_PER_SECOND, 1000);
    private final Map<Owner, Pending> pending = new LinkedHashMap<>();
    private final Map<Owner, LinkedHashMap<String, Plan>> plans = new HashMap<>();
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>(64, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > NAMES_KEPT;
        }
    };

    MeService(Tunables t, AppClock clock) {
        this.t = t;
        this.clock = clock;
    }

    /** Whether it's a second the watches are checked in: every {@code meWatchSeconds}. */
    boolean watchesDue() {
        return clock.ticks() / AppClock.TICKS_PER_SECOND % t.meWatchSeconds() == 0;
    }

    /** The most watches an owner may have: {@code meWatches}. */
    int mostWatches() {
        return t.meWatches();
    }

    MeAccess.Reach reach(Device d) {
        return MeAccess.reach(d.key(), d.world(), d.x(), d.y(), d.z());
    }

    /** Takes one of the owner's reads; false when it has had its two this second. */
    boolean read(Owner owner) {
        return reads.tryAcquire(owner, clock.ticks() * 1000 / AppClock.TICKS_PER_SECOND);
    }

    // region Reading

    /** The network's stock, items then fluids, the things it can craft and holds none of among them. */
    List<MeEntry> stock(IGrid grid) {
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        List<MeEntry> out = new ArrayList<>();
        for (IAEItemStack s : storage.getItemInventory()
            .getStorageList()) out.add(entry(s, s.getStackSize(), s.isCraftable()));
        for (IAEFluidStack s : storage.getFluidInventory()
            .getStorageList()) out.add(entry(s, s.getStackSize(), s.isCraftable()));
        return out;
    }

    /** Whether anything is called {@code what}: an item or a fluid the game has. */
    static boolean exists(MeWhat what) {
        return stackOf(what) != null;
    }

    /** The entry of {@code what}, its amount 0 when the network has none; null when nothing is called that. */
    MeEntry find(IGrid grid, MeWhat what) {
        IAEStack<?> plain = stackOf(what);
        if (plain == null) return null;
        IAEStack<?> held = held(grid.getCache(IStorageGrid.class), what, plain);
        if (held != null) return entry(held, held.getStackSize(), held.isCraftable());
        // None, of an item with NBT too: its key is the one asked for, and its name the item's.
        return new MeEntry(what.key(), what.kind(), what.id(), what.meta(), name(what, plain), 0, false);
    }

    /** The entry of a watch's {@code what}, a key: one the game no longer has is there none of. */
    MeEntry watched(IGrid grid, String key) {
        MeWhat what = MeWhat.parse(key);
        MeEntry entry = what == null ? null : find(grid, what);
        if (entry != null) return entry;
        return what == null ? new MeEntry(key, MeEntry.ITEM, key, 0, key, 0, false)
            : new MeEntry(key, what.kind(), what.id(), what.meta(), what.id(), 0, false);
    }

    /** The network's power, storage and crafting CPUs, as {@code me.status}' result carries them. */
    Map<String, Object> status(IGrid grid, String network) {
        IEnergyGrid energy = grid.getCache(IEnergyGrid.class);
        Map<Object, Object> power = new LinkedHashMap<>();
        power.put("stored", energy.getStoredPower());
        power.put("max", energy.getMaxStoredPower());
        power.put("usage", energy.getAvgPowerUsage());
        Map<Object, Object> storage = new LinkedHashMap<>();
        GridStorageCache cells = grid.getCache(IStorageGrid.class) instanceof GridStorageCache c ? c : null;
        storage.put(
            "items",
            cells(
                cells == null ? 0 : cells.getItemBytesUsed(),
                cells == null ? 0 : cells.getItemBytesTotal(),
                cells == null ? 0 : cells.getItemTypesUsed(),
                cells == null ? 0 : cells.getItemTypesTotal()));
        storage.put(
            "fluids",
            cells(
                cells == null ? 0 : cells.getFluidBytesUsed(),
                cells == null ? 0 : cells.getFluidBytesTotal(),
                cells == null ? 0 : cells.getFluidTypesUsed(),
                cells == null ? 0 : cells.getFluidTypesTotal()));
        List<Object> cpus = new ArrayList<>();
        for (ICraftingCPU cpu : grid.<ICraftingGrid>getCache(ICraftingGrid.class)
            .getCpus()) {
            Map<Object, Object> c = new LinkedHashMap<>();
            c.put("name", cpu.getName() == null ? "" : cpu.getName());
            c.put("busy", cpu.isBusy());
            c.put("bytes", cpu.getAvailableStorage());
            c.put("co_processors", (long) cpu.getCoProcessors());
            cpus.add(c);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("network", network);
        out.put("power", power);
        out.put("storage", storage);
        out.put("cpus", Values.sequence(cpus));
        return out;
    }

    private static Map<Object, Object> cells(double bytesUsed, double bytesTotal, long typesUsed, long typesTotal) {
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("bytes_used", (long) bytesUsed);
        out.put("bytes_total", (long) bytesTotal);
        out.put("types_used", typesUsed);
        out.put("types_total", typesTotal);
        return out;
    }

    // endregion

    // region Crafting

    /**
     * Asks AE2 for a plan to craft {@code amount} of {@code what}, which {@code done} is told once AE2 has worked it
     * out. Null when it went to AE2; else why it didn't.
     */
    String plan(Owner owner, Device d, IGrid grid, MeWhat what, long amount, Consumer<Planned> done) {
        if (pending.containsKey(owner)) return "busy";
        if (!mayCraft(grid, d)) return "denied";
        IAEStack<?> plain = stackOf(what);
        if (plain == null) return "invalid";
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        // An item with NBT is crafted as the network knows it, NBT and all: one it doesn't know isn't there to make.
        IAEStack<?> target = what.nbt() == null ? plain : held(storage, what, plain);
        if (target == null) return "missing";
        IAEStack<?> asked = target.copy();
        asked.setStackSize(amount);
        // Each plan its own: the CPU its job runs on knows it by it.
        BaseActionSource src = d.player() != null ? new PlayerSource(d.player(), null) : new BaseActionSource();
        Future<ICraftingJob> future = grid.<ICraftingGrid>getCache(ICraftingGrid.class)
            .beginCraftingJob(d.world(), grid, src, asked, null);
        pending.put(owner, new Pending(future, grid, src, find(grid, what).plain(), amount, done, clock.ticks()));
        return null;
    }

    /** Starts plan {@code id} of the owner's on a free CPU big enough for it. */
    Started craft(Owner owner, Device d, IGrid grid, String id, Consumer<Ended> ended) {
        LinkedHashMap<String, Plan> mine = plans.get(owner);
        Plan plan = mine == null ? null : mine.remove(id);
        if (plan == null || clock.ticks() - plan.made() > (long) PLAN_SECONDS * AppClock.TICKS_PER_SECOND
            || plan.grid() != grid) return new Started(null, "expired");
        if (!mayCraft(grid, d)) {
            mine.put(id, plan);
            return new Started(null, "denied");
        }
        ICraftingGrid crafting = grid.getCache(ICraftingGrid.class);
        String not = plan.job()
            .isSimulation() ? "missing" : !fits(crafting, plan) ? "no_cpu" : null;
        if (not != null) {
            mine.put(id, plan);
            return new Started(null, not);
        }
        // Null with a CPU to take it: the network no longer has what the plan takes.
        ICraftingLink link = crafting.submitJob(plan.job(), null, null, false, plan.src());
        if (link == null) return new Started(null, "expired");
        String job = id("j");
        jobs.put(job, new Job(owner, link, plan.src(), plan.target(), plan.amount(), ended));
        return new Started(job, null);
    }

    /** The owner's jobs that still run, as {@code me.jobs}' result carries them, by the CPUs of {@code grid}. */
    List<Object> jobs(Owner owner, IGrid grid) {
        List<Object> out = new ArrayList<>();
        ICraftingGrid crafting = grid.getCache(ICraftingGrid.class);
        for (Map.Entry<String, Job> entry : jobs.entrySet()) {
            Job job = entry.getValue();
            if (!job.owner.equals(owner)) continue;
            for (ICraftingCPU cpu : crafting.getCpus()) {
                if (cpu.getCurrentJobSource() != job.src || cpu.getStartItemCount() <= 0) continue;
                job.progress = Math
                    .max(0, Math.min(1, 1 - (double) cpu.getRemainingItemCount() / cpu.getStartItemCount()));
            }
            Map<Object, Object> j = new LinkedHashMap<>();
            j.put("job", entry.getKey());
            j.put("target", job.target);
            j.put("amount", job.amount);
            j.put("progress", job.progress);
            out.add(j);
        }
        return out;
    }

    /** Cancels job {@code id} of the owner's; null when it did, else why not. */
    String cancel(Owner owner, Device d, IGrid grid, String id) {
        Job job = jobs.get(id);
        if (job == null || !job.owner.equals(owner)) return "nothing";
        if (!mayCraft(grid, d)) return "denied";
        // AE2 sees it at its CPU's next tick, and the job ends cancelled.
        job.link.cancel();
        return null;
    }

    // endregion

    /**
     * Plans AE2 has worked out reach their owners, and one it hasn't in {@link #PLAN_SECONDS}, its world gone, times
     * out; once a second, jobs that ended do, and plans too old go.
     */
    void tick() {
        List<Map.Entry<Pending, Planned>> planned = new ArrayList<>();
        long late = clock.ticks() - (long) PLAN_SECONDS * AppClock.TICKS_PER_SECOND;
        for (Iterator<Map.Entry<Owner, Pending>> it = pending.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<Owner, Pending> entry = it.next();
            Pending p = entry.getValue();
            boolean done = p.future()
                .isDone();
            if (!done && p.asked() > late) continue;
            it.remove();
            planned.add(Map.entry(p, done ? planned(entry.getKey(), p) : new Planned(null, "timeout")));
        }
        for (Map.Entry<Pending, Planned> p : planned) p.getKey()
            .done()
            .accept(p.getValue());
        if (clock.ticks() % AppClock.TICKS_PER_SECOND != 0) return;
        List<Map.Entry<Job, Ended>> ended = new ArrayList<>();
        for (Iterator<Map.Entry<String, Job>> it = jobs.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<String, Job> entry = it.next();
            Job job = entry.getValue();
            String state = job.link.isDone() ? "done" : job.link.isCanceled() ? "cancelled" : null;
            if (state == null) continue;
            it.remove();
            ended.add(Map.entry(job, new Ended(entry.getKey(), state, job.target, job.amount)));
        }
        for (Map.Entry<Job, Ended> e : ended) e.getKey().ended.accept(e.getValue());
        long now = clock.ticks();
        for (Iterator<LinkedHashMap<String, Plan>> it = plans.values()
            .iterator(); it.hasNext();) {
            LinkedHashMap<String, Plan> mine = it.next();
            mine.values()
                .removeIf(plan -> now - plan.made() > (long) PLAN_SECONDS * AppClock.TICKS_PER_SECOND);
            if (mine.isEmpty()) it.remove();
        }
        reads.sweep(now * 1000 / AppClock.TICKS_PER_SECOND);
    }

    /** Forgets the reads, plans and jobs of the owners on number {@code number}: their jobs craft on unheard. */
    void forget(int number) {
        pending.keySet()
            .removeIf(owner -> owner.number() == number);
        plans.keySet()
            .removeIf(owner -> owner.number() == number);
        jobs.values()
            .removeIf(job -> job.owner.number() == number);
    }

    /** The same, of one owner. */
    void forget(Owner owner) {
        pending.remove(owner);
        plans.remove(owner);
        jobs.values()
            .removeIf(job -> job.owner.equals(owner));
    }

    /** A plan AE2 is done with: its plan as its owner gets it, kept to be started; or why there's none. */
    private Planned planned(Owner owner, Pending p) {
        ICraftingJob job;
        try {
            job = p.future()
                .get();
        } catch (InterruptedException | ExecutionException | CancellationException e) {
            job = null;
        }
        // AE2 couldn't work one out: there's no way to make it.
        if (job == null) return new Planned(null, "missing");
        IStorageGrid storage = p.grid()
            .getCache(IStorageGrid.class);
        IItemList<IAEStack<?>> list = AEApi.instance()
            .storage()
            .createAEStackList();
        job.populatePlan(list);
        MECraftingInventory before = job.getStorageAtBeginning();
        List<Object> missing = new ArrayList<>();
        List<Object> uses = new ArrayList<>();
        for (IAEStack<?> s : list) {
            if (!(s instanceof IAEItemStack) && !(s instanceof IAEFluidStack)) continue;
            Map<Object, Object> entry = entryIn(storage, s).plain();
            long taken = s.getStackSize();
            // A plan missing things takes what the network had as it began, and misses the rest, as AE2 shows it.
            if (job.isSimulation() && taken > 0) {
                IAEStack<?> ask = s.copy();
                ask.reset();
                ask.setStackSize(taken);
                IAEStack<?> got = before.extractItems(ask, Actionable.SIMULATE, p.src());
                long had = got == null ? 0 : got.getStackSize();
                if (taken > had) missing.add(amount(entry, taken - had));
                taken = had;
            }
            if (taken > 0) uses.add(amount(entry, taken));
        }
        String id = id("p");
        LinkedHashMap<String, Plan> mine = plans.computeIfAbsent(owner, o -> new LinkedHashMap<>());
        mine.put(id, new Plan(job, p.grid(), p.src(), p.target(), p.amount(), clock.ticks()));
        while (mine.size() > PLANS_KEPT) mine.remove(
            mine.keySet()
                .iterator()
                .next());
        Map<Object, Object> plan = new LinkedHashMap<>();
        plan.put("id", id);
        plan.put("target", p.target());
        plan.put("amount", p.amount());
        plan.put("bytes", job.getByteTotal());
        plan.put("missing", Values.sequence(missing));
        plan.put("uses", Values.sequence(uses));
        return new Planned(plan, null);
    }

    private static Map<Object, Object> amount(Map<Object, Object> entry, long amount) {
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("entry", entry);
        out.put("amount", amount);
        return out;
    }

    /**
     * Whether a CPU takes the plan's job as AE2 picks one: an idle one big enough, or one on the same output for a
     * player's request that has room for it too, either taking requests from the plan's kind of source.
     */
    private static boolean fits(ICraftingGrid crafting, Plan plan) {
        long bytes = plan.job()
            .getByteTotal();
        CraftingAllow refuses = plan.src()
            .isPlayer() ? CraftingAllow.ONLY_NONPLAYER : CraftingAllow.ONLY_PLAYER;
        for (ICraftingCPU cpu : crafting.getCpus()) {
            if (cpu.getCraftingAllowMode() == refuses) continue;
            if (!cpu.isBusy() && cpu.getAvailableStorage() >= bytes) return true;
            if (cpu.isBusy() && cpu.isCraftingLinkStandalone()
                && plan.job()
                    .getOutput()
                    .isSameType((Object) cpu.getFinalMultiOutput())
                && cpu.getAvailableStorage() >= cpu.getUsedStorage() + bytes) return true;
        }
        return false;
    }

    /** Whether the device may plan and craft on the network, by AE2's security: its CRAFT. */
    private static boolean mayCraft(IGrid grid, Device d) {
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (!security.isAvailable()) return true;
        if (d.player() != null) return security.hasPermission(d.player(), SecurityPermissions.CRAFT);
        return d.playerId() != null && security.hasPermission(d.playerId(), SecurityPermissions.CRAFT);
    }

    private String id(String kind) {
        return kind + run + "." + ++ids;
    }

    // region Things and their entries

    /** One of {@code what}, without its NBT; null when nothing is called that. */
    private static IAEStack<?> stackOf(MeWhat what) {
        if (what.fluid()) {
            Fluid fluid = FluidRegistry.getFluid(what.name());
            return fluid == null ? null
                : AEApi.instance()
                    .storage()
                    .createFluidStack(new FluidStack(fluid, 1));
        }
        return Item.itemRegistry.getObject(what.name()) instanceof Item item ? AEApi.instance()
            .storage()
            .createItemStack(new ItemStack(item, 1, what.meta())) : null;
    }

    /** What the network holds of {@code what}, of which {@code plain} is one without NBT; null for none. */
    private static IAEStack<?> held(IStorageGrid storage, MeWhat what, IAEStack<?> plain) {
        if (plain instanceof IAEFluidStack fluid) return storage.getFluidInventory()
            .getStorageList()
            .findPrecise(fluid);
        IAEItemStack item = (IAEItemStack) plain;
        IItemList<IAEItemStack> items = storage.getItemInventory()
            .getStorageList();
        if (what.nbt() == null) return items.findPrecise(item);
        for (IAEItemStack s : items.findFuzzy(item, FuzzyMode.IGNORE_ALL)) if (what.equals(whatOf(s))) return s;
        return null;
    }

    /** The entry of the thing {@code s} is, as the network holds it now. */
    private MeEntry entryIn(IStorageGrid storage, IAEStack<?> s) {
        IAEStack<?> held = s instanceof IAEFluidStack f ? storage.getFluidInventory()
            .getStorageList()
            .findPrecise(f)
            : storage.getItemInventory()
                .getStorageList()
                .findPrecise((IAEItemStack) s);
        return held == null ? entry(s, 0, false) : entry(held, held.getStackSize(), held.isCraftable());
    }

    private MeEntry entry(IAEStack<?> s, long amount, boolean craftable) {
        MeWhat what = whatOf(s);
        return new MeEntry(what.key(), what.kind(), what.id(), what.meta(), name(what, s), amount, craftable);
    }

    private static MeWhat whatOf(IAEStack<?> s) {
        if (s instanceof IAEFluidStack f) return MeWhat.fluid(
            f.getFluid()
                .getName());
        IAEItemStack i = (IAEItemStack) s;
        String nbt = i.hasTagCompound() ? Integer.toHexString(
            i.getItemStack()
                .getTagCompound()
                .hashCode())
            : null;
        return MeWhat.item(Item.itemRegistry.getNameForObject(i.getItem()), i.getItemDamage(), nbt);
    }

    private String name(MeWhat what, IAEStack<?> s) {
        return names.computeIfAbsent(what.key(), k -> s.getLocalizedName());
    }

    // endregion
}
