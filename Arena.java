package de.pvpcore;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;

/**
 * Vorlage einer Arena. Gekämpft wird immer in einer Kopie in der Void-Welt "pvp_arenas":
 * Das Original bleibt unberührt und beliebig viele Kämpfe laufen parallel.
 */
public final class Arena {
    public final String name;
    public int index;
    public Location pos1, pos2, spawn1, spawn2;
    private final Set<Integer> usedSlots = new HashSet<>();
    public Arena(String name, int index) { this.name = name; this.index = index; }

    public boolean ready() {
        if (pos1 == null || pos2 == null || spawn1 == null || spawn2 == null) return false;
        if (pos1.getWorld() == null || !pos1.getWorld().equals(pos2.getWorld())) return false;
        return inside(spawn1) && inside(spawn2);
    }
    private boolean inside(Location l) {
        return l.getWorld().equals(pos1.getWorld())
            && BoundingBox.of(pos1.getBlock(), pos2.getBlock()).contains(l.toVector());
    }
    public long volume() {
        BoundingBox b = BoundingBox.of(pos1.getBlock(), pos2.getBlock());
        return (long) (b.getWidthX() * b.getHeight() * b.getWidthZ());
    }

    public static World world() {
        World w = Bukkit.getWorld("pvp_arenas");
        if (w == null) w = new WorldCreator("pvp_arenas").generator(new ChunkGenerator() {}).createWorld();
        return w;
    }

    public Instance newInstance() {
        int slot = 0;
        while (usedSlots.contains(slot)) slot++;
        usedSlots.add(slot);
        return new Instance(slot);
    }

    public final class Instance {
        private final int slot, sx, sy, sz, ox, oz;
        private final BlockData[] blocks;
        public final BoundingBox bounds;

        private Instance(int slot) {
            this.slot = slot;
            World source = pos1.getWorld();
            BoundingBox b = BoundingBox.of(pos1.getBlock(), pos2.getBlock());
            int mx = (int) b.getMinX(), my = (int) b.getMinY(), mz = (int) b.getMinZ();
            sx = (int) b.getWidthX(); sy = (int) b.getHeight(); sz = (int) b.getWidthZ();
            checkHeight(my);
            ox = slot * 1024; oz = index * 1024;
            blocks = new BlockData[sx * sy * sz];
            for (int i = 0; i < blocks.length; i++)
                blocks[i] = source.getBlockAt(mx + i % sx, my + i / (sx * sz), mz + (i / sx) % sz).getBlockData();
            this.minY = my;
            bounds = new BoundingBox(ox, my, oz, ox + sx, my + sy, oz + sz);
        }
        private int minY;
        private void checkHeight(int y) {
            World w = world();
            if (y < w.getMinHeight() || y + sy > w.getMaxHeight())
                throw new IllegalStateException("Arena liegt außerhalb der Höhe der Arena-Welt");
        }

        /** Überschreibt die komplette Kopie verteilt über mehrere Ticks. */
        public void reset(PvPCore plugin, Runnable done) {
            World w = world();
            clearEntities();
            new BukkitRunnable() {
                int i = 0;
                @Override public void run() {
                    for (int n = 0; n < 20000 && i < blocks.length; n++, i++)
                        w.getBlockAt(ox + i % sx, minY + i / (sx * sz), oz + (i / sx) % sz).setBlockData(blocks[i], false);
                    if (i >= blocks.length) { cancel(); clearEntities(); done.run(); }
                }
            }.runTaskTimer(plugin, 1, 1);
        }
        private void clearEntities() {
            for (Entity e : world().getNearbyEntities(bounds.clone().expand(8))) if (!(e instanceof Player)) e.remove();
        }
        public Location spawn(int side) {
            Location s = side == 0 ? spawn1 : spawn2;
            Location l = s.clone();
            l.setWorld(world());
            l.setX(s.getX() - Math.min(pos1.getBlockX(), pos2.getBlockX()) + ox);
            l.setZ(s.getZ() - Math.min(pos1.getBlockZ(), pos2.getBlockZ()) + oz);
            return l;
        }
        public boolean contains(Location l) {
            return l.getWorld().equals(world()) && bounds.contains(l.toVector());
        }
        public void release() { clearEntities(); usedSlots.remove(slot); }
    }
}
