package dev.lrxh.neptune.game.match;

import dev.lrxh.neptune.API;
import dev.lrxh.neptune.Neptune;
import dev.lrxh.neptune.configs.impl.SettingsLocale;
import dev.lrxh.neptune.game.match.impl.MatchState;
import dev.lrxh.neptune.game.match.impl.participant.Participant;
import dev.lrxh.neptune.game.match.impl.team.TeamFightMatch;
import dev.lrxh.neptune.profile.impl.Profile;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

public final class FireballService {
    private static final double KNOCKBACK_RADIUS = 4.5;

    private FireballService() {
    }

    private static NamespacedKey key() {
        return new NamespacedKey(Neptune.get(), "neptune_fireball");
    }

    public static void launch(Match match, Player player, EquipmentSlot hand) {
        Participant participant = match.getParticipant(player.getUniqueId());
        if (participant == null || participant.isDead() || match.getState() != MatchState.IN_ROUND) return;
        if (player.getGameMode() == GameMode.SPECTATOR || player.hasCooldown(Material.FIRE_CHARGE)) return;

        Vector direction = player.getEyeLocation().getDirection();
        LargeFireball fireball = player.launchProjectile(LargeFireball.class);
        fireball.setDirection(direction);
        fireball.setVelocity(direction.clone().multiply(SettingsLocale.FIREBALL_SPEED.getDouble()));
        fireball.setYield((float) SettingsLocale.FIREBALL_POWER.getDouble());
        fireball.setIsIncendiary(false);
        fireball.getPersistentDataContainer().set(key(), PersistentDataType.STRING, match.getUuid().toString());
        match.getEntities().add(fireball);

        player.setCooldown(Material.FIRE_CHARGE, Math.max(0, SettingsLocale.FIREBALL_COOLDOWN.getInt()));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GHAST_SHOOT, 1f, 1f);
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack item = player.getInventory().getItem(hand);
            item.setAmount(item.getAmount() - 1);
            player.getInventory().setItem(hand, item);
        }
    }

    public static boolean isFireball(Entity entity) {
        return entity instanceof LargeFireball && entity.getPersistentDataContainer().has(key(), PersistentDataType.STRING);
    }

    public static Match getMatch(Entity fireball) {
        String uuid = fireball.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
        for (Match match : MatchService.get().matches) {
            if (match.getUuid().toString().equals(uuid)) return match;
        }
        return null;
    }

    public static void knockback(Match match, Entity fireball, Location explosion) {
        double horizontal = SettingsLocale.FIREBALL_KNOCKBACK_HORIZONTAL.getDouble();
        double vertical = SettingsLocale.FIREBALL_KNOCKBACK_VERTICAL.getDouble();
        Player shooter = ((LargeFireball) fireball).getShooter() instanceof Player player ? player : null;

        for (Player player : explosion.getNearbyPlayers(KNOCKBACK_RADIUS)) {
            Profile profile = API.getProfile(player);
            Participant participant = match.getParticipant(player.getUniqueId());
            if (profile == null || profile.getMatch() != match || participant == null || participant.isDead()) continue;
            if (match instanceof TeamFightMatch teamMatch && shooter != null && !shooter.equals(player)
                    && !SettingsLocale.FRIENDLY_FIRE.getBoolean()
                    && match.getParticipant(shooter.getUniqueId()) != null
                    && teamMatch.onSameTeam(shooter.getUniqueId(), player.getUniqueId())) continue;

            Vector push = player.getLocation().toVector().subtract(explosion.toVector()).setY(0);
            double strength = 1 - player.getLocation().add(0, 0.9, 0).distance(explosion) / (KNOCKBACK_RADIUS * 2);
            if (push.lengthSquared() > 0.01) push.normalize().multiply(horizontal * strength);
            push.setY(vertical * strength);
            // one tick later, so it replaces the small push of the explosion itself
            Bukkit.getScheduler().runTask(Neptune.get(), () -> {
                if (player.isOnline() && !participant.isDead()) player.setVelocity(push);
            });
        }
    }
}
