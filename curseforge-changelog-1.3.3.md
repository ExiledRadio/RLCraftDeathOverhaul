## Fixed: a death that never finishes could wipe your inventory

Occasionally something leaves a player at 0 health without the game ever running the death itself. In RLCraft Dregora this was seen with First Aid, whose log fills with `Got 0.0 health left, but isn't marked as dead!`. When it happens:

- You get the death screen, but **Respawn does nothing**, however many times you click it.
- After relogging, Respawn works, but your **inventory and armour are gone**. Only your baubles are left.

Since the death never really happened, this mod was never told about it and saved nothing. Your gear was still on your old character, and respawning threw that character away.

Two safety nets now cover this:

| | What it does |
|---|---|
| **Stuck-death check** | If you sit at 0 health (or 0 max health) for 3 seconds without dying, you are given a real death. Your gear is kept by your normal settings, and Respawn works on the first click. |
| **Respawn rescue** | If you respawn without a proper death, everything you were still carrying (inventory, armour, off-hand and XP) is moved onto your new character. Items go back into their original slots where possible, and anything that does not fit drops at your feet. |

A death forced by the stuck-death check counts like any other death toward losing hearts.

Both write a warning to the log when they fire, so if this happens on your server it will be visible.

Nothing to change in your config.

## Install

Download `RLCraftDeathOverhaul-1.3.3.jar` below and drop it in your `mods` folder. **Delete the older jar first.** Two versions in the same folder will fail to load.

Existing configs and worlds carry over.
