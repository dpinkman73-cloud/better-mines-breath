package breath;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.FollowTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.SilverfishEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.world.World;

public class ParasiteEntity extends SilverfishEntity {
    static final String TAG = "breath_parasite";

    public ParasiteEntity(EntityType<? extends SilverfishEntity> type, World world) {
        super(type, world);
    }

    // Только погоня: ванильная чешуйница умеет прятаться в камень
    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.add(3, new WanderAroundFarGoal(this, 1.0));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new FollowTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit && target instanceof ServerPlayerEntity && !target.getScoreboardTags().contains(TAG)) {
            target.addScoreboardTag(TAG);
            ((ServerPlayerEntity) target).sendMessage(new LiteralText("Что-то забралось под кожу..."), true);
            this.remove();
        }
        return hit;
    }

    static void spawn(ServerWorld world, double x, double y, double z) {
        ParasiteEntity e = BreathMod.PARASITE.create(world);
        e.refreshPositionAndAngles(x, y, z, world.random.nextFloat() * 360f, 0f);
        world.spawnEntity(e);
    }

    static void tickInfected(ServerWorld world) {
        if (world.getTime() % 10 != 0) return;
        boolean symptoms = world.getTime() % 200 == 0;
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (!p.getScoreboardTags().contains(TAG) || p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
            // Золотое яблоко (регенерация) лечит
            if (p.hasStatusEffect(StatusEffects.REGENERATION)) {
                p.removeScoreboardTag(TAG);
                p.sendMessage(new LiteralText("Оно затихло. Навсегда?"), true);
            } else if (!symptoms) {
                continue;
            } else if (world.random.nextInt(12) == 0) {
                p.removeScoreboardTag(TAG);
                p.damage(DamageSource.MAGIC, 6f);
                spawn(world, p.getX(), p.getY(), p.getZ());
                spawn(world, p.getX(), p.getY(), p.getZ());
            } else {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.HUNGER, 100, 0));
                if (world.random.nextInt(3) == 0) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 120, 0));
                    p.sendMessage(new LiteralText("Внутри что-то шевелится"), true);
                }
            }
        }
    }
}
