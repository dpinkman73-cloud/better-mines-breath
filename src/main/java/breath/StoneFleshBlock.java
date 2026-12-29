package breath;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class StoneFleshBlock extends Block {
    public static final IntProperty STAGE = IntProperty.of("stage", 0, 2);

    public StoneFleshBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(STAGE, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    public static BlockState withStage(int stage) {
        int clamped = Math.max(0, Math.min(2, stage));
        return BreathMod.STONE_FLESH.getDefaultState().with(STAGE, clamped);
    }

    @Override
    public void afterBreak(World world, PlayerEntity player, BlockPos pos, BlockState state,
                           BlockEntity blockEntity, ItemStack stack) {
        super.afterBreak(world, player, pos, state, blockEntity, stack);
        if (!world.isClient) {
            world.setBlockState(pos, BreathMod.FLESH.getDefaultState());
            world.getBlockTickScheduler().schedule(pos, BreathMod.FLESH, 100);
            world.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 1.0f, 0.5f);
            if (world.random.nextInt(4) == 0) {
                ParasiteEntity.spawn((ServerWorld) world,
                        pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            }
        }
    }
}
