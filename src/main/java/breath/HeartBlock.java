package breath;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.LiteralText;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public class HeartBlock extends Block {
    private static final VoxelShape SHAPE = Block.createCuboidShape(2, 0, 2, 14, 16, 14);
    private static int phase = 0;

    public HeartBlock(Settings settings) {
        super(settings);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public void afterBreak(World world, PlayerEntity player, BlockPos pos, BlockState state,
                           BlockEntity blockEntity, ItemStack stack) {
        super.afterBreak(world, player, pos, state, blockEntity, stack);
        if (world.isClient) return;
        ServerWorld sw = (ServerWorld) world;
        ServerPlayerEntity sp = (ServerPlayerEntity) player;

        if (phase < 2) {
            phase++;
            int dx = phase == 1 ? 3 : -3;
            int dz = phase == 1 ? -2 : 2;
            BlockPos base = pos.down().add(dx, 0, dz);
            BlockPos nextHeart = base.up();

            sw.setBlockState(base, BreathMod.FLESH.getDefaultState(), 2);
            sw.setBlockState(nextHeart, BreathMod.HEART.getDefaultState(), 2);

            for (BlockPos near : BlockPos.iterateOutwards(pos, 8, 4, 8)) {
                if (sw.getBlockState(near).isOf(Blocks.TORCH) || sw.getBlockState(near).isOf(Blocks.WALL_TORCH)) {
                    sw.setBlockState(near, Blocks.AIR.getDefaultState(), 2);
                }
            }

            sp.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 55, 0, false, false));
            sw.playSound(null, nextHeart, SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 4.0f, 0.5f);
            ParasiteEntity.spawn(sw, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            ParasiteEntity.spawn(sw, nextHeart.getX() + 0.5, nextHeart.getY() + 0.5, nextHeart.getZ() + 0.5);
            sp.sendMessage(new LiteralText(phase == 1 ? "Оно дёрнулось и ушло в сторону." : "Ещё один удар."), true);
            return;
        }

        phase = 0;
        BreathMod.mine(sw).finish(sw, sp, true);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                              Hand hand, BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND || !player.getMainHandStack().isEmpty()) return ActionResult.PASS;
        if (!world.isClient) {
            phase = 0;
            BreathMod.mine((ServerWorld) world).finish((ServerWorld) world, (ServerPlayerEntity) player, false);
        }
        return ActionResult.SUCCESS;
    }
}
