package com.enn3developer.becom.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.gui.PhoneScreen;
import com.enn3developer.becom.logic.phone.BatteryUse;
import com.enn3developer.becom.logic.phone.PhoneKind;
import com.enn3developer.becom.server.BeComServer;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneScreenActions;

import baubles.api.BaubleType;
import baubles.api.expanded.BaubleExpandedSlots;
import baubles.api.expanded.IBaubleExpanded;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.modularui2.GTGuiThemes;

/**
 * A phone players carry: the Mobile Phone and the ME Phone. It works from the inventory or a bauble
 * slot while switched on and charged, and drains its charge on standby and more in a call. Its number,
 * given on first use, and whether it's on live in the stack; its owner and settings in the world's phone registry,
 * and whether it's rooted there too, which the stack shows.
 */
public abstract class ItemCarriedPhone extends Item implements IBaubleExpanded, IGuiHolder<PlayerInventoryGuiData> {

    private static final String NUMBER = "becomNumber";
    private static final String ON = "becomOn";
    private static final String USE_DAY = "becomUseDay";
    private static final String USE = "becomUse";
    private static final String SAVER = "becomSaver";
    private static final String WARN = "becomWarn";
    private static final String ROOTED = "becomRooted";

    protected ItemCarriedPhone(String name) {
        setUnlocalizedName(BeCom.MODID + "." + name);
        setTextureName(BeCom.MODID + ":" + name);
        setMaxStackSize(1);
        setNoRepair();
    }

    /** Which kind of phone it is in the registry. */
    public abstract PhoneKind kind();

    /** What its battery holds now, in EU or what its own energy is worth in EU. */
    public abstract double charge(ItemStack stack);

    public abstract double maxCharge(ItemStack stack);

    /** Takes up to {@code eu} worth from its battery, and returns what it took. */
    public abstract double drain(ItemStack stack, double eu);

    // region State

    public static boolean is(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemCarriedPhone;
    }

    /** Its number, or -1 before its first use. */
    public static int number(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || !tag.hasKey(NUMBER) ? -1 : tag.getInteger(NUMBER);
    }

    public static void setNumber(ItemStack stack, int number) {
        tag(stack).setInteger(NUMBER, number);
    }

    /** Switched on; a new phone is, and a flat battery switches it off. */
    public static boolean on(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || !tag.hasKey(ON) || tag.getBoolean(ON);
    }

    public static void setOn(ItemStack stack, boolean on) {
        tag(stack).setBoolean(ON, on);
    }

    /** Where its charge went today (the Battery settings page). */
    public static BatteryUse use(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(USE)) return BatteryUse.empty(tag == null ? 0 : tag.getLong(USE_DAY));
        int[] saved = tag.getIntArray(USE);
        long[] eu = new long[saved.length];
        for (int i = 0; i < saved.length; i++) eu[i] = saved[i] & 0xFFFFFFFFL;
        return new BatteryUse(tag.getLong(USE_DAY), eu);
    }

    public static void setUse(ItemStack stack, BatteryUse use) {
        long[] eu = use.eu();
        int[] saved = new int[eu.length];
        // A day's drain stays far below 2^32 EU; past it, it stops counting rather than wrap.
        for (int i = 0; i < eu.length; i++) saved[i] = (int) Math.min(eu[i], 0xFFFFFFFFL);
        NBTTagCompound tag = tag(stack);
        tag.setLong(USE_DAY, use.day());
        tag.setIntArray(USE, saved);
    }

    /** The battery saver switched on by hand; it also comes on by itself when the charge runs low. */
    public static boolean saver(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.getBoolean(SAVER);
    }

    public static void setSaver(ItemStack stack, boolean on) {
        tag(stack).setBoolean(SAVER, on);
    }

    /** Warns its holder as the charge drops past 20% and 5%; a new phone does. */
    public static boolean warns(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || !tag.hasKey(WARN) || tag.getBoolean(WARN);
    }

    public static void setWarns(ItemStack stack, boolean on) {
        tag(stack).setBoolean(WARN, on);
    }

    /** Its settings back as a new phone's: the battery saver off, its warnings on (docs/app-api.md §7.1). */
    public static void wipe(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) return;
        tag.removeTag(SAVER);
        tag.removeTag(WARN);
    }

    /** Rooted, as the registry has it: the server keeps the stack showing it (docs/app-api.md §7.1). */
    public static boolean rooted(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.getBoolean(ROOTED);
    }

    public static void setRooted(ItemStack stack, boolean rooted) {
        if (rooted) tag(stack).setBoolean(ROOTED, true);
        else if (stack.getTagCompound() != null) stack.getTagCompound()
            .removeTag(ROOTED);
    }

    /** Switched on and charged: it has service where its holder is, can be called, and drains its charge. */
    public static boolean working(ItemStack stack) {
        return is(stack) && on(stack) && ((ItemCarriedPhone) stack.getItem()).charge(stack) > 0;
    }

    /** Its tag, made on first use. */
    protected static NBTTagCompound tag(ItemStack stack) {
        if (stack.getTagCompound() == null) stack.setTagCompound(new NBTTagCompound());
        return stack.getTagCompound();
    }

    // endregion

    // region Baubles

    @Override
    public String[] getBaubleTypes(ItemStack stack) {
        return new String[] { BaubleExpandedSlots.universalType };
    }

    @Override
    public BaubleType getBaubleType(ItemStack stack) {
        return BaubleType.UNIVERSAL;
    }

    @Override
    public void onWornTick(ItemStack stack, EntityLivingBase player) {}

    @Override
    public void onEquipped(ItemStack stack, EntityLivingBase player) {}

    @Override
    public void onUnequipped(ItemStack stack, EntityLivingBase player) {}

    @Override
    public boolean canEquip(ItemStack stack, EntityLivingBase player) {
        return true;
    }

    @Override
    public boolean canUnequip(ItemStack stack, EntityLivingBase player) {
        return true;
    }

    // endregion

    // region Screen

    /** Right-click opens its phone screen; so does the Phone key, for the first phone carried. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && PhoneScreenActions.mayOpenScreen(player)) GuiFactories.playerInventory()
            .openFromMainHand(player);
        return stack;
    }

    @Override
    public ModularPanel buildUI(PlayerInventoryGuiData data, PanelSyncManager sync, UISettings settings) {
        EntityPlayer player = data.getPlayer();
        // A phone used for the first time gets its number now, and a copy its own, so the screen shows its phone.
        BeComServer becom = player.worldObj.isRemote ? null : BeComServer.get();
        ItemStack stack = data.getUsedItemStack();
        int number;
        if (becom != null && player instanceof EntityPlayerMP mp) {
            number = becom.carried.numberFor(mp, stack);
            // An open screen costs charge; during a call it opens on the call app.
            sync.addOpenListener(p -> {
                becom.carried.screenOpen(number, true);
                becom.apps.host.screenOpened(number);
            });
            sync.addCloseListener(p -> {
                becom.carried.screenOpen(number, false);
                // Its app leaves the screen too: the machine stops unless something runs in the background.
                becom.apps.host.close(number);
            });
        } else number = stack == null || !is(stack) ? -1 : number(stack);
        return PhoneScreen.build(new PhoneHandle.CarriedPhone(number), player, sync);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModularScreen createScreen(PlayerInventoryGuiData data, ModularPanel mainPanel) {
        return new ModularScreen(BeCom.MODID, mainPanel).useTheme(GTGuiThemes.STANDARD.getId());
    }

    // endregion

    // region Looks

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        int number = number(stack);
        if (number >= 0) lines.add(Tips.row("becom.tip.number", number));
        lines.add(Tips.state(on(stack), batteryLine(stack)));
        if (rooted(stack)) lines.add("\u00a76" + StatCollector.translateToLocal("becom.tip.rooted"));
        moreInformation(stack, lines);
    }

    /** Its battery, for the tooltip, as a percent of what its battery holds. */
    protected String batteryLine(ItemStack stack) {
        return Tips.battery(charge(stack), maxCharge(stack));
    }

    /** Lines a kind of phone adds to the tooltip. */
    protected void moreInformation(ItemStack stack, List<String> lines) {}

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1 - charge(stack) / Math.max(1, maxCharge(stack));
    }

    // endregion
}
