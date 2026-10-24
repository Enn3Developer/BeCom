package com.enn3developer.becom.apps;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import com.enn3developer.becom.BeCom;

import li.cil.oc.api.Driver;
import li.cil.oc.api.FileSystem;
import li.cil.oc.api.Items;
import li.cil.oc.api.Machine;
import li.cil.oc.api.Network;
import li.cil.oc.api.detail.ItemInfo;
import li.cil.oc.api.driver.item.MutableProcessor;
import li.cil.oc.api.machine.Architecture;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.Connector;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;

/**
 * The OpenComputers machine inside a carried phone (how phone apps work), like OC's Tablet: a tier 1 CPU running Lua
 * 5.3, memory, an EEPROM that boots BeCom OS from a read-only system disk, the phone's own storage, and the
 * {@code becom} component. It stands where its holder stands. Its power comes from the phone's battery, which BeCom
 * draws as "Apps"; the machine's own buffer is kept full.
 * <p>
 * It sleeps instead of stopping: {@link #suspend} saves the running Lua through OpenComputers' persistence, as OC's
 * own computers survive a chunk unload, and the next machine for the phone resumes it. Every node has the same address
 * each time, worked out from the phone's number, so the Lua that wakes finds its disks and its {@code becom} where it
 * left them.
 */
final class PhoneMachine implements MachineHost {

    private static final double BUFFER = 1000;
    private static final String LUA_53 = "Lua 5.3";
    private static boolean warnedNoLua53;

    final int number;
    private EntityPlayerMP holder;
    private final li.cil.oc.api.machine.Machine machine;
    // Its parts by what they are, which names their nodes.
    private final Map<String, ItemStack> parts = new LinkedHashMap<>();
    private final List<ManagedEnvironment> environments = new ArrayList<>();
    private final PhoneComponent becom;
    private final PowerSource power;
    private final boolean resumed;
    private boolean ready;
    // While it saves: OpenComputers files the kernel image by where the host stands (MachineStates.ANCHOR).
    private boolean anchored;

    /**
     * Phone {@code number}'s machine, resumed from {@code saved} when that's a sleep on this BeCom OS and this machine
     * can resume one; otherwise it starts afresh.
     */
    PhoneMachine(int number, EntityPlayerMP holder, AppHost apps, long storageBytes, NBTTagCompound saved) {
        this.number = number;
        this.holder = holder;
        for (String name : new String[] { "cpu1", "ram2" }) {
            ItemInfo info = Items.get(name);
            if (info != null) parts.put(name, info.createItemStack(1));
        }
        ItemStack cpu = parts.get("cpu1");
        if (cpu != null) pinLua53(cpu);
        ItemStack eeprom = PhoneOs.eeprom();
        if (eeprom != null) parts.put("eeprom", eeprom);
        machine = Machine.create(this);
        // Reads the parts: the CPU's architecture and call budget, the component limit. Without it every direct call
        // is over budget and the kernel never gets to the BIOS.
        machine.onHostChanged();
        address(machine.node(), "machine");
        boolean loaded = false;
        // As OC's own computers do: the state loads before the machine joins its network.
        if (saved != null && saved.hasKey("machine")
            && resumable()
            && PhoneOs.version()
                .equals(saved.getString("os"))) {
            try {
                machine.load(saved.getCompoundTag("machine"));
                loaded = true;
            } catch (RuntimeException e) {
                BeCom.LOG.warn("Phone {}'s machine didn't wake: it starts afresh", number, e);
            }
        }
        Network.joinNewNetwork(machine.node());
        for (Map.Entry<String, ItemStack> part : parts.entrySet()) {
            li.cil.oc.api.driver.Item driver = Driver.driverFor(part.getValue(), getClass());
            if (driver == null) continue;
            ManagedEnvironment environment = driver.createEnvironment(part.getValue(), this);
            if (environment == null) continue;
            environment.load(driver.dataTag(part.getValue()));
            attach(environment, part.getKey());
        }
        attach(
            FileSystem
                .asManagedEnvironment(FileSystem.fromClass(BeCom.class, BeCom.MODID, "lua/os"), "BeCom OS", this, null),
            "os");
        attach(
            FileSystem.asManagedEnvironment(
                FileSystem.fromSaveDirectory(storageName(number), storageBytes, false),
                "Phone storage",
                this,
                null),
            "storage");
        becom = new PhoneComponent(this, apps);
        attach(becom, "becom");
        power = new PowerSource();
        attach(power, "power");
        resumed = loaded && machine.isRunning();
        ready = resumed && saved.getBoolean("ready");
    }

    private void attach(ManagedEnvironment environment, String role) {
        if (environment == null || environment.node() == null) return;
        address(environment.node(), role);
        environments.add(environment);
        machine.node()
            .connect(environment.node());
    }

    /** Gives a node not yet in a network its address on this phone, the same every time. */
    private void address(Node node, String role) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("address", address(number, role));
        node.load(tag);
    }

    private static String address(int number, String role) {
        return UUID.nameUUIDFromBytes(("becom-phone-" + number + "/" + role).getBytes(StandardCharsets.UTF_8))
            .toString();
    }

    /** The address of phone {@code number}'s machine, which names its kernel images. */
    static String machineAddress(int number) {
        return address(number, "machine");
    }

    /** Sets a CPU to Lua 5.3 when OpenComputers runs it here. */
    private static void pinLua53(ItemStack cpu) {
        if (!(Driver.driverFor(cpu, PhoneMachine.class) instanceof MutableProcessor processor)) return;
        for (Class<? extends Architecture> architecture : processor.allArchitectures()) {
            if (LUA_53.equals(li.cil.oc.api.Machine.getArchitectureName(architecture))) {
                processor.setArchitecture(cpu, architecture);
                return;
            }
        }
        if (!warnedNoLua53) {
            warnedNoLua53 = true;
            BeCom.LOG.warn("OpenComputers doesn't run Lua 5.3 here: phones' apps run on its default, and start afresh");
        }
    }

    /**
     * Whether this machine's Lua can sleep and wake: OpenComputers' native Lua does, LuaJ only reboots, and without
     * knowing which BeCom OS it runs it can't tell a sleep it may wake from.
     */
    private boolean resumable() {
        Architecture architecture = machine.architecture();
        if (architecture == null || PhoneOs.version()
            .isEmpty()) return false;
        String name = li.cil.oc.api.Machine.getArchitectureName(architecture.getClass());
        return name != null && name.startsWith("Lua 5.");
    }

    /** What it's built from, for the log when it won't start. */
    String describe() {
        StringBuilder out = new StringBuilder();
        for (ItemStack part : parts.values()) out.append(part.getDisplayName())
            .append(' ');
        out.append("components ")
            .append(machine.componentCount());
        return out.toString();
    }

    /**
     * Deletes an uninstalled app's files from a phone's storage, so installing it again starts clean. OC keeps the
     * storage in the world's save, under the name the machine gives it.
     */
    static void forgetFiles(int number, String id) {
        if (!id.matches("[a-z0-9_]+")) return;
        java.io.File root = DimensionManager.getCurrentSaveRootDirectory();
        if (root == null) return;
        java.io.File dir = new java.io.File(root, "opencomputers/" + storageName(number) + "/data/" + id);
        try {
            if (dir.isDirectory()) org.apache.commons.io.FileUtils.deleteDirectory(dir);
        } catch (java.io.IOException e) {
            BeCom.LOG.warn("Couldn't delete the files of phone {}'s app {}", number, id, e);
        }
    }

    /**
     * The folder phone {@code number}'s apps keep their files in, one folder each, which Java apps reach directly;
     * null with no world saved.
     */
    static java.io.File dataFolder(int number) {
        java.io.File root = DimensionManager.getCurrentSaveRootDirectory();
        return root == null ? null : new java.io.File(root, "opencomputers/" + storageName(number) + "/data");
    }

    /** The bytes phone {@code number}'s app {@code id} keeps in its own folder. */
    static long filesSize(int number, String id) {
        return id.matches("[a-z0-9_]+") ? sizeOf(storageName(number) + "/data/" + id) : 0;
    }

    /** The bytes all of phone {@code number}'s apps keep in their folders. */
    static long storageSize(int number) {
        return sizeOf(storageName(number) + "/data");
    }

    /** The bytes in a folder of OpenComputers' part of the world's save; 0 for none. */
    private static long sizeOf(String path) {
        java.io.File root = DimensionManager.getCurrentSaveRootDirectory();
        if (root == null) return 0;
        java.io.File dir = new java.io.File(root, "opencomputers/" + path);
        try {
            return dir.isDirectory() ? org.apache.commons.io.FileUtils.sizeOfDirectory(dir) : 0;
        } catch (IllegalArgumentException e) {
            // It went while being read.
            return 0;
        }
    }

    /** Deletes all of a phone's app files and its sleeping machine: its number is gone. */
    static void forgetStorage(int number) {
        MachineStates.forget(number, machineAddress(number));
        java.io.File root = DimensionManager.getCurrentSaveRootDirectory();
        if (root == null) return;
        java.io.File dir = new java.io.File(root, "opencomputers/" + storageName(number));
        try {
            if (dir.isDirectory()) org.apache.commons.io.FileUtils.deleteDirectory(dir);
        } catch (java.io.IOException e) {
            BeCom.LOG.warn("Couldn't delete phone {}'s app files", number, e);
        }
    }

    private static String storageName(int number) {
        return "becom-phone-" + number;
    }

    /** Starts a machine that didn't wake from a sleep; one that did is running already. */
    boolean start() {
        power.refill();
        return resumed || machine.start();
    }

    /** Whether it woke from a sleep, with its Lua as it was, rather than starting afresh. */
    boolean resumed() {
        return resumed;
    }

    /**
     * Saves the machine to go to sleep: its state, for {@link MachineStates}, or null while it runs Lua this very
     * moment and can't be saved, so it's tried again. Once it's saved, {@link #stop} frees it. A state without its Lua,
     * which this machine can't keep or OpenComputers couldn't save, starts the phone afresh next time.
     */
    NBTTagCompound suspend() {
        NBTTagCompound saved = new NBTTagCompound();
        saved.setString("os", PhoneOs.version());
        saved.setBoolean("ready", ready);
        if (!resumable()) return saved;
        NBTTagCompound state = new NBTTagCompound();
        anchored = true;
        try {
            machine.save(state);
        } catch (RuntimeException e) {
            BeCom.LOG.warn("Phone {}'s machine couldn't be kept as it went to sleep: it starts afresh", number, e);
            return saved;
        } finally {
            anchored = false;
        }
        // OC saves nothing at all while the machine executes.
        if (state.hasNoTags()) return null;
        // Without a state stack the kernel wasn't persisted.
        if (state.hasKey("state")) saved.setTag("machine", state);
        return saved;
    }

    /** One tick: the machine runs, and anything that ticks with it. */
    void update(EntityPlayerMP holder) {
        this.holder = holder;
        power.refill();
        machine.update();
        for (ManagedEnvironment environment : environments) {
            if (environment.canUpdate()) environment.update();
        }
    }

    boolean running() {
        return machine.isRunning();
    }

    String lastError() {
        return machine.lastError();
    }

    /** Sends the OS a signal; false while the machine can't take one. */
    boolean signal(String name, Object... args) {
        return machine.signal(name, args);
    }

    boolean ready() {
        return ready;
    }

    void setReady() {
        ready = true;
    }

    EntityPlayerMP holder() {
        return holder;
    }

    /** Stops the machine and frees it. A sleeping one was saved first; anything else starts afresh next time. */
    void stop() {
        machine.stop();
        // Closing its network lets OC free the machine's state and its disks' handles.
        for (ManagedEnvironment environment : environments) {
            Node node = environment.node();
            if (node != null) node.remove();
        }
        machine.node()
            .remove();
    }

    // region MachineHost

    @Override
    public li.cil.oc.api.machine.Machine machine() {
        return machine;
    }

    @Override
    public Iterable<ItemStack> internalComponents() {
        return parts.values();
    }

    @Override
    public int componentSlot(String address) {
        return -1;
    }

    @Override
    public void onMachineConnect(Node node) {}

    @Override
    public void onMachineDisconnect(Node node) {}

    @Override
    public World world() {
        return anchored ? DimensionManager.getWorld(0) : holder.worldObj;
    }

    @Override
    public double xPosition() {
        return anchored ? MachineStates.ANCHOR : holder.posX;
    }

    @Override
    public double yPosition() {
        return anchored ? 0 : holder.posY + holder.getEyeHeight();
    }

    @Override
    public double zPosition() {
        return anchored ? MachineStates.ANCHOR : holder.posZ;
    }

    @Override
    public void markChanged() {}

    // endregion

    /** Keeps the machine's energy buffer full; BeCom bills the phone's battery for apps itself. */
    private static final class PowerSource extends li.cil.oc.api.prefab.ManagedEnvironment {

        PowerSource() {
            setNode(
                Network.newNode(this, Visibility.None)
                    .withConnector(BUFFER)
                    .create());
        }

        void refill() {
            if (node() instanceof Connector connector) {
                connector.changeBuffer(connector.localBufferSize() - connector.localBuffer());
            }
        }
    }
}
