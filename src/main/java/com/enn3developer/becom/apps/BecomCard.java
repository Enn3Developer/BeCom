package com.enn3developer.becom.apps;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.enn3developer.becom.config.BeComConfig;
import com.enn3developer.becom.item.ItemBecomCard;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.app.AppPackage;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.net.BlockPos;
import com.enn3developer.becom.server.BeComServer;

import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.ManagedEnvironment;

/**
 * A BeCom Card in a computer (docs/app-api.md §11): its number, kept on the card, and the {@code becom} component. A
 * message for it rings {@code becom_message} (from_number, from_app, type), and waits for {@code receive()}, which is
 * its sender's ok; a send's verdict comes as {@code becom_sent} (request, ok, reason), and an install, publish, root or
 * unroot it asked for ends with {@code becom_install} (request, number, result, detail), {@code becom_publish}
 * (request, result, detail) or {@code becom_root} (request, number, result). The ME card reads and crafts on its
 * network as an ME Phone's apps do (CardMe).
 */
public final class BecomCard extends ManagedEnvironment {

    public static final String NUMBER = "becomNumber";
    private static final int TICKS_PER_SECOND = 20;
    // Messages a computer holds until its program takes them; one past it is dropped, and its sender times out.
    private static final int MAX_WAITING = 64;

    /** A message waiting for {@code receive()}: from {@code from}, a phone or a computer. */
    private record Received(int from, String kind, DataNet.Message message) {}

    private final EnvironmentHost host;
    // Which card it is, ItemBecomCard's RADIO, WIRED or ME, and the ME card's link to its ME network.
    private final int kind;
    private final String meKey;
    private final String meName;
    private final Integer mePlayer;
    private final CardMe me = new CardMe(this);
    private int number = -1;
    private int ticks;
    private final Deque<Received> inbox = new ArrayDeque<>();

    BecomCard(EnvironmentHost host, int kind, String meKey, String meName, Integer mePlayer) {
        this.host = host;
        this.kind = kind;
        this.meKey = meKey == null ? "" : meKey;
        this.meName = meName == null ? "" : meName;
        this.mePlayer = mePlayer;
        setNode(
            Network.newNode(this, Visibility.Neighbors)
                .withComponent("becom")
                .create());
    }

    public boolean wired() {
        return kind == ItemBecomCard.WIRED;
    }

    /** The ME card, which joins the ME network it's linked to while the computer is in that network's range. */
    public boolean me() {
        return kind == ItemBecomCard.ME;
    }

    /** The ME card's link, as its Security Station set it; empty for none. */
    public String meKey() {
        return meKey;
    }

    /** The name of the ME card's network, as its Security Station gave it. */
    String meName() {
        return meName;
    }

    /** The AE2 player the ME card acts as, the first to hold it after its link; null while nobody has. */
    Integer mePlayer() {
        return mePlayer;
    }

    public int number() {
        return number;
    }

    void setNumber(int number) {
        this.number = number;
    }

    public World world() {
        return host.world();
    }

    /** The block the computer stands in. */
    public long pos() {
        return BlockPos.pack(
            MathHelper.floor_double(host.xPosition()),
            MathHelper.floor_double(host.yPosition()),
            MathHelper.floor_double(host.zPosition()));
    }

    public double x() {
        return host.xPosition();
    }

    public double y() {
        return host.yPosition();
    }

    public double z() {
        return host.zPosition();
    }

    /** A message arrived: it waits for the program, which hears of it. */
    void received(int from, String kind, DataNet.Message message) {
        if (inbox.size() >= MAX_WAITING) return;
        inbox.addLast(new Received(from, kind, message));
        signal("becom_message", from, message.app(), message.name());
    }

    /** Hands the computer a signal. */
    void signal(String name, Object... args) {
        Node node = node();
        if (node == null) return;
        Object[] all = new Object[args.length + 1];
        all[0] = name;
        System.arraycopy(args, 0, all, 1, args.length);
        node.sendToReachable("computer.signal", all);
    }

    private static Apps apps() {
        BeComServer becom = BeComServer.get();
        return becom == null ? null : becom.apps;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void update() {
        if (ticks++ % TICKS_PER_SECOND != 0) return;
        Apps apps = apps();
        if (apps == null) return;
        apps.computers.here(this);
        if (number > 0) me.everySecond(apps.me);
    }

    @Override
    public void onDisconnect(Node node) {
        super.onDisconnect(node);
        if (node == node()) {
            Apps apps = apps();
            if (apps == null) return;
            apps.computers.gone(this);
            me.gone(apps.me);
        }
    }

    @Override
    public void load(NBTTagCompound nbt) {
        super.load(nbt);
        if (nbt.hasKey(NUMBER)) number = nbt.getInteger(NUMBER);
    }

    @Override
    public void save(NBTTagCompound nbt) {
        super.save(nbt);
        if (number > 0) nbt.setInteger(NUMBER, number);
    }

    // region Callbacks

    @Callback(
        doc = "function():number|nil, string -- This computer's number, or nil, \"no_number\" until BeCom gives it one.")
    public Object[] number(Context context, Arguments args) {
        return number < 0 ? new Object[] { null, "no_number" } : new Object[] { number };
    }

    @Callback(doc = "function():number, string -- The signal: its level, 0 to 4, and its name, none to max.")
    public Object[] signal(Context context, Arguments args) {
        Apps apps = apps();
        SignalLevel level = apps == null || number < 0 ? SignalLevel.NONE : apps.net.levelOf(number);
        return new Object[] { level.ordinal(), apps == null ? "none" : apps.net.signal(number) };
    }

    @Callback(doc = "function():boolean -- Whether this is the wired card.")
    public Object[] wired(Context context, Arguments args) {
        return new Object[] { wired() };
    }

    @Callback(
        doc = "function(to:number, name:string[, data:any]):number|nil, string -- Sends a message to an app, named "
            + "\"<app id>.<path>\", or to a computer. Returns the request id its becom_sent verdict names, or nil and "
            + "why not.")
    public Object[] send(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        String name = args.checkString(1);
        if (AppTree.badMessage(name) != null) return new Object[] { null, "invalid", AppTree.badMessage(name) };
        byte[] data;
        try {
            data = Values.encode(OcValues.from(args.count() > 2 ? args.checkAny(2) : null));
        } catch (Values.Malformed e) {
            return new Object[] { null, "invalid", e.getMessage() };
        }
        Object sent = apps.host.sendFrom(number, args.checkInteger(0), name, data);
        return sent instanceof Long id ? new Object[] { id } : new Object[] { null, sent };
    }

    @Callback(
        doc = "function():table|nil -- The next message, {type, from = {number, kind, app}, data}; taking it is "
            + "its sender's ok.")
    public Object[] receive(Context context, Arguments args) {
        Apps apps = apps();
        Received next = inbox.pollFirst();
        if (next == null || apps == null) return new Object[] { null };
        apps.host.taken(
            number,
            next.from(),
            next.message()
                .ack());
        Map<Object, Object> from = new HashMap<>();
        from.put("number", next.from());
        from.put("kind", next.kind());
        if (next.message()
            .app() != null)
            from.put(
                "app",
                next.message()
                    .app());
        Map<Object, Object> message = new HashMap<>();
        message.put(
            "type",
            next.message()
                .name());
        message.put("from", from);
        Object data = OcValues.to(
            Values.decode(
                next.message()
                    .data()));
        if (data != null) message.put("data", data);
        return new Object[] { message };
    }

    @Callback(
        doc = "function(to:number):number, number|nil, string -- The KB/s and level a send to `to` would get now.")
    public Object[] speed(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        DataNet.Speed speed = apps.net.speed(number, args.checkInteger(0));
        return speed.reason() != null ? new Object[] { null, speed.reason() }
            : new Object[] { speed.kbps(), speed.level()
                .ordinal() };
    }

    @Callback(
        doc = "function():number, number, number|nil, string -- The KB/s and level a download from the App Store "
            + "would get now, and the mirror it comes from.")
    public Object[] storeSpeed(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        StoreService.Reach reach = apps.store.reach(number);
        if (reach == null) return new Object[] { null, "no_mirror" };
        return new Object[] { reach.rate(), reach.level()
            .ordinal(), reach.mirror() };
    }

    @Callback(
        doc = "function(to:number, app:table|string):number|nil, string[, string] -- Offers a Lua app to a phone: its "
            + "files by path, or one source for a one-file app. Returns the request id its becom_install answer names, "
            + "or nil, why not, and for invalid what's wrong.")
    public Object[] install(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        Object files = files(args.checkAny(1));
        if (files instanceof String why) return new Object[] { null, "invalid", why };
        return asked(apps.offers.offer(this, args.checkInteger(0), (AppPackage) files));
    }

    @Callback(
        doc = "function(app:table|string):number|nil, string[, string] -- Asks the nearest player, on their phone, to "
            + "publish a Lua app to the App Store under their name. Returns the request id its becom_publish answer "
            + "names, or nil, why not, and for invalid what's wrong.")
    public Object[] publish(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        Object files = files(args.checkAny(0));
        if (files instanceof String why) return new Object[] { null, "invalid", why };
        return asked(apps.offers.publish(this, (AppPackage) files));
    }

    @Callback(
        doc = "function(to:number):number|nil, string[, string] -- Asks phone `to`'s owner, on it, to root it, which "
            + "wipes it. Returns the request id its becom_root answer names, or nil and why not.")
    public Object[] root(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        return asked(apps.offers.root(this, args.checkInteger(0), true));
    }

    @Callback(
        doc = "function(to:number):number|nil, string[, string] -- Asks phone `to`'s owner, on it, to unroot it, which "
            + "wipes it. Returns the request id its becom_root answer names, or nil and why not.")
    public Object[] unroot(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        return asked(apps.offers.root(this, args.checkInteger(0), false));
    }

    @Callback(
        doc = "function(to:number, app:string):number|nil, string[, string] -- Asks rooted phone `to`'s owner, on "
            + "it, to install a mod's app, BeCom's own included. Returns the request id its becom_install answer "
            + "names, or nil and why not.")
    public Object[] rootInstall(Context context, Arguments args) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        return asked(apps.offers.rootInstall(this, args.checkInteger(0), args.checkString(1)));
    }

    @Callback(
        direct = true,
        doc = "function([page:string]):string|nil, string -- A page of BeCom's manual, or with none the list of them; "
            + "nil, \"nothing\" for a page there isn't.")
    public Object[] man(Context context, Arguments args) {
        String page = args.optString(0, null);
        if (page == null) return new Object[] { Manual.index() };
        String text = Manual.page(page, BeComConfig.get());
        return text == null ? new Object[] { null, "nothing" } : new Object[] { text };
    }

    // region me: the ME card's network

    /** The ME access a callback runs with: none, and nil and why not, without a server or a number. */
    private Object[] withMe(Function<MeService, Object[]> call) {
        Apps apps = apps();
        if (apps == null || number < 0) return new Object[] { null, "no_number" };
        return call.apply(apps.me);
    }

    @Callback(
        doc = "function():boolean, string -- Whether the ME card's network is in range: true and its name, or false "
            + "and why not.")
    public Object[] meOnline(Context context, Arguments args) {
        return withMe(me::online);
    }

    @Callback(
        doc = "function([query:table]):table|nil, string -- A page of the network's stock: {items, page, pages, "
            + "total}. The query has kind, search, craftable, sort, page and per_page, each left out for its default.")
    public Object[] meItems(Context context, Arguments args) {
        return withMe(m -> me.items(m, args.count() > 0 ? args.checkAny(0) : null));
    }

    @Callback(
        doc = "function(what:string):table|nil, string -- The entry of an entry's key or an id: amount 0 for none.")
    public Object[] meFind(Context context, Arguments args) {
        return withMe(m -> me.find(m, args.checkString(0)));
    }

    @Callback(doc = "function():table|nil, string -- The network's power, storage and crafting CPUs.")
    public Object[] meStatus(Context context, Arguments args) {
        return withMe(me::status);
    }

    @Callback(
        doc = "function(what:string, amount:number):number|nil, string -- Asks for a plan to craft amount of what. "
            + "Returns the request id its becom_me_plan names, or nil and why not.")
    public Object[] mePlan(Context context, Arguments args) {
        return withMe(m -> me.plan(m, args.checkString(0), args.checkLong(1)));
    }

    @Callback(doc = "function(request:number):table|nil, string -- The plan a mePlan asked for, once it's ready.")
    public Object[] mePlanResult(Context context, Arguments args) {
        return withMe(m -> me.planResult(args.checkLong(0)));
    }

    @Callback(
        doc = "function(plan:string):string|nil, string -- Starts a plan on a free CPU: its job, or nil and why not.")
    public Object[] meCraft(Context context, Arguments args) {
        return withMe(m -> me.craft(m, args.checkString(0)));
    }

    @Callback(doc = "function():table|nil, string -- The jobs this computer started that still run.")
    public Object[] meJobs(Context context, Arguments args) {
        return withMe(me::jobs);
    }

    @Callback(doc = "function(job:string):boolean|nil, string -- Cancels a job this computer started.")
    public Object[] meCancel(Context context, Arguments args) {
        return withMe(m -> me.cancel(m, args.checkString(0)));
    }

    @Callback(
        doc = "function(what:string, limit:table, key:string):boolean|nil, string -- Fires becom_me_watch(key, amount) "
            + "once the amount of what is past limit, {below = n} or {above = n}, and again after it was back.")
    public Object[] meWatch(Context context, Arguments args) {
        return withMe(m -> me.watch(m, args.checkString(0), args.checkTable(1), args.checkString(2)));
    }

    @Callback(doc = "function(key:string):boolean -- Takes away the watch with this key: whether there was one.")
    public Object[] meUnwatch(Context context, Arguments args) {
        return withMe(m -> me.unwatch(args.checkString(0)));
    }

    // endregion

    private static Object[] asked(Offers.Asked asked) {
        if (asked.reason() == null) return new Object[] { asked.id() };
        return asked.detail() == null ? new Object[] { null, asked.reason() }
            : new Object[] { null, asked.reason(), asked.detail() };
    }

    /**
     * The package a computer hands over: a table of sources by path, or one source as its main.lua. A string when it
     * isn't one, saying why.
     */
    private static Object files(Object arg) {
        if (arg instanceof byte[]source) return AppPackage.single(new String(source, StandardCharsets.UTF_8));
        if (arg instanceof String source) return AppPackage.single(source);
        if (!(arg instanceof Map<?, ?>table)) return "not an app: give its files by path, or one source";
        Map<String, String> files = new HashMap<>();
        for (Map.Entry<?, ?> file : table.entrySet()) {
            String path = text(file.getKey());
            String source = text(file.getValue());
            if (path == null || source == null) return "not an app: every file is a path and its source";
            files.put(path, source);
        }
        return new AppPackage(files);
    }

    private static String text(Object o) {
        if (o instanceof byte[]bytes) return new String(bytes, StandardCharsets.UTF_8);
        return o instanceof String s ? s : null;
    }

    // endregion
}
