package com.exiledradio.rlcraftdeathoverhaul;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.NonNullList;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Safety nets for a "phantom death": the player reaches 0 health, or 0 max health,
 * without {@code onDeath} ever running.
 *
 * <p>Seen in RLCraft Dregora with First Aid: max health briefly went to 0 while riding,
 * First Aid computed 0 health and logged "Got 0.0 health left, but isn't marked as dead!"
 * every tick, the client showed the death screen, and the server, which still had health
 * above 0, ignored every Respawn click. After a relog the respawn went through as a
 * death, but no {@code LivingDeathEvent} had fired, so {@link InventoryKeepHandler} had
 * saved nothing, and the inventory still on the old player was thrown away with it.
 *
 * <ul>
 *   <li><b>Watchdog.</b> A player stuck at 0 health or 0 max health for
 *   {@link #STUCK_TICKS} without dying is given a real death, so the normal keep rules
 *   run and Respawn works.</li>
 *   <li><b>Respawn rescue.</b> A death respawn whose original never had a real death
 *   still holds everything it was carrying; that is moved onto the new player rather
 *   than discarded.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = RLCraftDeathOverhaul.MODID)
public final class PhantomDeathGuard {

    /** On the dying player's own Forge data, not persisted: marks a death that really ran. */
    private static final String DIED_TAG = RLCraftDeathOverhaul.MODID + ":RealDeath";

    /** Three seconds: well past any legitimate moment at 0 health before death runs. */
    private static final int STUCK_TICKS = 60;

    private static final Map<EntityPlayer, Integer> STUCK = new WeakHashMap<EntityPlayer, Integer>();

    private PhantomDeathGuard() {
    }

    /**
     * LOWEST, and not receiving cancelled events: only a death nothing saved the player
     * from counts. Stored on the entity's data so it survives a logout on the death screen.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof EntityPlayer && !event.getEntity().world.isRemote) {
            event.getEntity().getEntityData().setBoolean(DIED_TAG, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayer player = event.player;
        boolean broken = !(player.getHealth() > 0.0F) || !(player.getMaxHealth() > 0.0F);
        if (!broken || player.isDead || player.getEntityData().getBoolean(DIED_TAG)) {
            STUCK.remove(player);
            return;
        }
        Integer ticks = STUCK.get(player);
        int stuck = ticks == null ? 1 : ticks + 1;
        if (stuck < STUCK_TICKS) {
            STUCK.put(player, stuck);
            return;
        }
        STUCK.remove(player);
        RLCraftDeathOverhaul.LOGGER.warn(
                "{} has been at {} health / {} max health for {} ticks without dying - giving them "
                        + "a real death so their items are kept and Respawn works",
                player.getName(), player.getHealth(), player.getMaxHealth(), STUCK_TICKS);
        // Respawn is refused while health is above 0, so it has to read 0 as well.
        player.setHealth(0.0F);
        player.onDeath(DamageSource.GENERIC);
    }

    /** LOWEST, so any mod restoring items at the clone has already done so. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            return;
        }
        EntityPlayer old = event.getOriginal();
        EntityPlayer now = event.getEntityPlayer();
        if (now.world.isRemote || old.getEntityData().getBoolean(DIED_TAG)
                || now.world.getGameRules().getBoolean("keepInventory")) {
            // A real death went through the normal rules, and keepInventory has vanilla
            // copying everything already.
            return;
        }
        NBTTagList overflow = new NBTTagList();
        int moved = carry(old.inventory.mainInventory, now.inventory.mainInventory, now, overflow)
                + carry(old.inventory.armorInventory, now.inventory.armorInventory, now, overflow)
                + carry(old.inventory.offHandInventory, now.inventory.offHandInventory, now, overflow);
        if (overflow.tagCount() > 0) {
            // Respawn restores these, at the player's feet if there is no room.
            NBTTagList kept = DeathPenaltyData.hasKeptItems(now)
                    ? DeathPenaltyData.getKeptItems(now) : new NBTTagList();
            for (int i = 0; i < overflow.tagCount(); i++) {
                kept.appendTag(overflow.getCompoundTagAt(i));
            }
            DeathPenaltyData.setKeptItems(now, kept);
        }
        if (now.experienceTotal == 0 && old.experienceTotal > 0) {
            now.experienceLevel = old.experienceLevel;
            now.experienceTotal = old.experienceTotal;
            now.experience = old.experience;
        }
        if (moved > 0) {
            RLCraftDeathOverhaul.LOGGER.warn(
                    "{} respawned without having died properly - carried {} stack(s) over that "
                            + "would otherwise have been lost", now.getName(), moved);
        }
    }

    private static int carry(NonNullList<ItemStack> from, NonNullList<ItemStack> to,
                             EntityPlayer now, NBTTagList overflow) {
        int moved = 0;
        for (int slot = 0; slot < from.size(); slot++) {
            ItemStack stack = from.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            from.set(slot, ItemStack.EMPTY);
            ++moved;
            if (slot < to.size() && to.get(slot).isEmpty()) {
                to.set(slot, stack);
            } else if (!now.inventory.addItemStackToInventory(stack) && !stack.isEmpty()) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setByte(InventoryKeepHandler.NBT_LIST, (byte) InventoryKeepHandler.LIST_MAIN);
                entry.setInteger(InventoryKeepHandler.NBT_SLOT, -1);
                entry.setTag(InventoryKeepHandler.NBT_ITEM, stack.writeToNBT(new NBTTagCompound()));
                overflow.appendTag(entry);
            }
        }
        return moved;
    }
}
