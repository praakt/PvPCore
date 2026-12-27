package de.pvpcore;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.UUID;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

public final class Events implements Listener {
    private final PvPCore plugin;
    public Events(PvPCore plugin) { this.plugin = plugin; }

    private Match match(Entity e) { return plugin.matches.get(e.getUniqueId()); }
    /** Lobby-Schutz: gilt für alle außerhalb eines Kampfes, außer OPs im Kreativmodus. */
    private boolean locked(Player p) { return match(p) == null && !(p.isOp() && p.getGameMode() == GameMode.CREATIVE); }

    @EventHandler public void preLogin(AsyncPlayerPreLoginEvent e) {
        Profile p = plugin.profiles.get(e.getUniqueId());
        if (p != null && p.banned())
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, Util.mm("<red>Du bist gebannt."));
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.profile(p.getUniqueId()).name = p.getName();
        e.joinMessage(Util.mm("<dark_gray>[<green>+<dark_gray>] <gray>" + p.getName()));
        Bukkit.getScheduler().runTask(plugin, () -> plugin.lobby.send(p));
    }
    @EventHandler public void respawn(PlayerRespawnEvent e) {
        Bukkit.getScheduler().runTask(plugin, () -> plugin.leave(e.getPlayer()));
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.quitMessage(Util.mm("<dark_gray>[<red>-<dark_gray>] <gray>" + p.getName()));
        plugin.leave(p);
        plugin.play.leaveParty(p);
        plugin.save();
    }
    @EventHandler public void chat(AsyncChatEvent e) {
        Profile p = plugin.profile(e.getPlayer().getUniqueId());
        String head = p.rank.prefix() + p.rank.gradient(e.getPlayer().getName()) + " <dark_gray>[" + p.tierText() + "<dark_gray>] <gray>» <white>";
        e.renderer((source, displayName, message, viewer) -> Util.mm(head).append(message));
    }

    @EventHandler public void interact(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!locked(p) || e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) {
            return;
        }
        if (plugin.spectating.containsKey(p.getUniqueId())) return;
        Material type = p.getInventory().getItemInMainHand().getType();
        Profile profile = plugin.profile(p.getUniqueId());
        if (type == Material.WIND_CHARGE && profile.elytra) return;
        e.setCancelled(true);
        switch (type) {
            case IRON_SWORD -> plugin.menus.kits(p, "<aqua>Unranked-Queue", k -> plugin.play.queueUnranked(p, k));
            case DIAMOND_SWORD -> plugin.play.queueRanked(p);
            case BLAZE_ROD -> plugin.menus.duelTargets(p);
            case BOOK -> plugin.menus.kits(p, "<green>Kit-Editor", k -> p.openInventory(new KitEditor(k, profile).getInventory()));
            case CAKE -> plugin.menus.party(p);
            case PLAYER_HEAD -> plugin.menus.friends(p);
            case RED_DYE -> { plugin.play.dequeue(p.getUniqueId()); plugin.lobby.items(p); }
            case FEATHER -> {
                if (profile.rank.vip()) { profile.elytra = !profile.elytra; plugin.lobby.items(p); }
            }
            default -> {}
        }
    }
    @EventHandler public void sneak(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        if (e.isSneaking() && match(p) == null && !p.isGliding() && !plugin.spectating.containsKey(p.getUniqueId())) {
            Profile profile = plugin.profile(p.getUniqueId());
            profile.friendsOnly = !profile.friendsOnly;
        }
    }

    @EventHandler public void invClick(InventoryClickEvent e) {
        var holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof Menu menu) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getView().getTopInventory()) menu.click(e.getRawSlot(), e.getClick());
        } else if (holder instanceof KitEditor editor) editor.click(e);
        else if (e.getWhoClicked() instanceof Player p && locked(p)) e.setCancelled(true);
    }
    @EventHandler public void invDrag(InventoryDragEvent e) {
        var holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof Menu || holder instanceof KitEditor
                || (e.getWhoClicked() instanceof Player p && locked(p))) e.setCancelled(true);
    }
    @EventHandler public void invClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof KitEditor editor && e.getPlayer() instanceof Player p) editor.close(p);
    }
    @EventHandler public void drop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (locked(p) || p.getOpenInventory().getTopInventory().getHolder() instanceof KitEditor) e.setCancelled(true);
    }
    @EventHandler public void swap(PlayerSwapHandItemsEvent e) { if (locked(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void food(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && match(p) == null) e.setCancelled(true);
    }

    // ---------- Kampf ----------
    private static Entity source(Entity damager) {
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity s) return s;
        if (damager instanceof TNTPrimed t && t.getSource() != null) return t.getSource();
        return damager;
    }
    @EventHandler(ignoreCancelled = true) public void friendlyFire(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Match m = match(victim);
        Entity attacker = source(e.getDamager());
        if (m == null || !(attacker instanceof Player a) || a.equals(victim)) return;
        if (m != match(a) || m.team(a.getUniqueId()) == m.team(victim.getUniqueId())) e.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void damage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Match m = match(p);
        if (m == null || !m.fighting || !m.alive(p.getUniqueId())) {
            e.setCancelled(true);
            if (m == null && e.getCause() == EntityDamageEvent.DamageCause.VOID && !plugin.spectating.containsKey(p.getUniqueId()))
                Bukkit.getScheduler().runTask(plugin, () -> plugin.lobby.send(p));
            return;
        }
        if (e.getFinalDamage() < p.getHealth()) return;
        boolean totem = p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
            || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if (totem && e.getCause() != EntityDamageEvent.DamageCause.VOID && e.getCause() != EntityDamageEvent.DamageCause.KILL) return;
        e.setCancelled(true);
        m.eliminate(p);
    }

    // ---------- Arena-Grenzen ----------
    @EventHandler public void move(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Match m = plugin.matches.getOrDefault(p.getUniqueId(), plugin.spectating.get(p.getUniqueId()));
        if (m == null) return;
        Location to = e.getTo();
        if (m.arena().contains(to) || !to.getWorld().equals(Arena.world())) {
            // Während des Countdowns nicht bewegen
            if (!m.fighting && m.alive(p.getUniqueId()) && e.hasChangedBlock() && e.getFrom().getY() <= to.getY())
                e.setCancelled(true);
            return;
        }
        if (to.getY() < m.arena().bounds.getMinY() && m.fighting && m.alive(p.getUniqueId())) m.eliminate(p);
        else if (m.arena().contains(e.getFrom())) e.setCancelled(true);
        else p.teleport(m.arena().spawn(0));
    }
    @EventHandler(ignoreCancelled = true) public void teleport(PlayerTeleportEvent e) {
        Match m = match(e.getPlayer());
        var cause = e.getCause();
        if (m != null && (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT) && !m.arena().contains(e.getTo()))
            e.setCancelled(true);
    }

    private boolean mayBuild(Player p, Block b) {
        Match m = match(p);
        if (m == null) return !locked(p);
        return m.fighting && m.kit().destructible && m.arena().contains(b.getLocation());
    }
    @EventHandler public void breakBlock(BlockBreakEvent e) { if (!mayBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void placeBlock(BlockPlaceEvent e) { if (!mayBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void bucketEmpty(PlayerBucketEmptyEvent e) { if (!mayBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void bucketFill(PlayerBucketFillEvent e) { if (!mayBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    private void explosion(Location at, java.util.List<Block> blocks) {
        if (!at.getWorld().equals(Arena.world())) return;
        for (var entry : plugin.matches.entrySet()) {
            Match m = entry.getValue();
            if (m.arena().contains(at) && m.kit().destructible) {
                blocks.removeIf(b -> !m.arena().contains(b.getLocation()));
                return;
            }
        }
        blocks.clear();
    }
    @EventHandler public void entityExplode(EntityExplodeEvent e) { explosion(e.getLocation(), e.blockList()); }
    @EventHandler public void blockExplode(BlockExplodeEvent e) { explosion(e.getBlock().getLocation(), e.blockList()); }
    @EventHandler public void spawn(CreatureSpawnEvent e) {
        if (e.getLocation().getWorld().equals(Arena.world())
                && e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) e.setCancelled(true);
    }
}
